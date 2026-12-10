package pony.tothemoon.core.usage

import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.pm.PackageManager
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.ZoneId
import javax.inject.Inject
import javax.inject.Singleton

/** Reads `UsageStatsManager` events and app labels. Nothing read here is stored or sent anywhere. */
internal class AndroidUsageSource(private val context: Context) : UsageSource {
    private val packageManager: PackageManager = context.packageManager

    override fun hasAccess(): Boolean = UsageAccess.isGranted(context)

    @Suppress("DEPRECATION")
    override fun events(startMs: Long, endMs: Long): List<UsageEventRecord> {
        val usm = context.getSystemService(Context.USAGE_STATS_SERVICE) as? UsageStatsManager ?: return emptyList()
        val events = runCatching { usm.queryEvents(startMs, endMs) }.getOrNull() ?: return emptyList()
        val out = ArrayList<UsageEventRecord>()
        val event = UsageEvents.Event()
        while (events.hasNextEvent()) {
            events.getNextEvent(event)
            val kind = when (event.eventType) {
                UsageEvents.Event.ACTIVITY_RESUMED, UsageEvents.Event.MOVE_TO_FOREGROUND -> UsageEventKind.FOREGROUND
                UsageEvents.Event.ACTIVITY_PAUSED,
                UsageEvents.Event.MOVE_TO_BACKGROUND,
                UsageEvents.Event.ACTIVITY_STOPPED -> UsageEventKind.BACKGROUND
                UsageEvents.Event.SCREEN_NON_INTERACTIVE,
                UsageEvents.Event.KEYGUARD_SHOWN,
                UsageEvents.Event.DEVICE_SHUTDOWN -> UsageEventKind.SCREEN_OFF
                else -> continue
            }
            out += UsageEventRecord(event.packageName, kind, event.timeStamp, event.className)
        }
        return out
    }

    override fun systemCategoryOf(packageName: String): Int? =
        runCatching { packageManager.getApplicationInfo(packageName, 0).category }.getOrNull()
            ?.takeIf { it >= 0 }

    override fun labelOf(packageName: String): String =
        runCatching {
            packageManager.getApplicationLabel(packageManager.getApplicationInfo(packageName, 0)).toString()
        }.getOrDefault(packageName)
}

/**
 * Today's usage for the UI. [snapshot] is recomputed at most once a minute and only while the app is
 * visible ([setVisible]); nothing polls in the background, and the numbers never leave the device.
 */
@Singleton
class UsageRepository @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    private val cache = UsageSnapshotCache(
        source = AndroidUsageSource(context),
        clock = System::currentTimeMillis,
        zone = { ZoneId.systemDefault() },
        ownPackage = context.packageName,
    )
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val _snapshot = MutableStateFlow(UsageSnapshot.empty(accessGranted = false))
    val snapshot: StateFlow<UsageSnapshot> = _snapshot.asStateFlow()
    private var loop: Job? = null

    /** Recomputes now if the cached value is older than a minute (or [force]). */
    suspend fun refresh(force: Boolean = false): UsageSnapshot = withContext(Dispatchers.Default) {
        cache.get(force).also { _snapshot.value = it }
    }

    /** Call with true when the app comes to the foreground and false when it leaves. */
    @Synchronized
    fun setVisible(visible: Boolean) {
        loop?.cancel()
        loop = if (visible) {
            scope.launch {
                while (isActive) {
                    refresh()
                    delay(UsageSnapshotCache.DEFAULT_MIN_REFRESH_MS)
                }
            }
        } else null
    }
}
