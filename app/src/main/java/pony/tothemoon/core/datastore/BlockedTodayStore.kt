package pony.tothemoon.core.datastore

import android.content.Context
import android.content.SharedPreferences
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import pony.tothemoon.focusguard.ui.screens.model.BlockedItem
import pony.tothemoon.focusguard.ui.screens.model.BlockedKind
import pony.tothemoon.focusguard.ui.screens.model.BlockedToday
import java.time.ZoneId
import javax.inject.Inject
import javax.inject.Singleton

/**
 * 홈 › 이번 주 › 막은 것: today's blocks, kept in local preferences on this phone only (never synced).
 * Written by the accessibility engine when it blocks something, read by the home screen.
 */
@Singleton
class BlockedTodayStore @Inject constructor(@ApplicationContext context: Context) {
    private val prefs: SharedPreferences = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun record(packageName: String, kind: BlockedKind, nowMs: Long = System.currentTimeMillis()) {
        synchronized(this) {
            val raw = prefs.getString(KEY, null)
            prefs.edit().putString(KEY, BlockedToday.add(raw, BlockedItem(nowMs, packageName, kind), nowMs, ZoneId.systemDefault())).apply()
        }
    }

    fun today(nowMs: Long = System.currentTimeMillis()): List<BlockedItem> =
        BlockedToday.read(prefs.getString(KEY, null), nowMs, ZoneId.systemDefault())

    val todayFlow: Flow<List<BlockedItem>> = callbackFlow {
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, key -> if (key == KEY) trySend(today()) }
        trySend(today())
        prefs.registerOnSharedPreferenceChangeListener(listener)
        awaitClose { prefs.unregisterOnSharedPreferenceChangeListener(listener) }
    }

    private companion object {
        const val PREFS = "blocked_today"
        const val KEY = "items"
    }
}
