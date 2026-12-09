package pony.tothemoon.feature.timer.service

import android.Manifest
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import pony.tothemoon.core.datastore.TimerPreference
import pony.tothemoon.core.datastore.UsageGoalsStore
import pony.tothemoon.core.usage.EmotionRepository
import pony.tothemoon.core.usage.GoalNotificationCopy
import pony.tothemoon.core.usage.GoalNotificationPolicy
import pony.tothemoon.core.usage.UsageAccess
import pony.tothemoon.focusguard.MainActivity
import pony.tothemoon.focusguard.R
import pony.tothemoon.focusguard.initializer.NUDGE_NOTIFICATION_CHANNEL_ID
import java.time.ZoneId
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Tells the user when the character's stage rises (눈치 → 언짢음 → 화남 → 폭발), on the existing nudge
 * channel. The rules live in [GoalNotificationPolicy]; this class reads the state, posts, and saves.
 * It runs from the minute tick the app already receives while the screen is on, and while the app is open.
 */
@Singleton
class GoalStageNotifier @Inject constructor(
    @ApplicationContext private val context: Context,
    private val emotion: EmotionRepository,
    private val goalsStore: UsageGoalsStore,
    private val timerPreference: TimerPreference,
) {
    private val mutex = Mutex()

    /** Returns true when a notification was posted. */
    suspend fun evaluateAndNotify(nowMs: Long = System.currentTimeMillis()): Boolean = mutex.withLock {
        if (!UsageAccess.isGranted(context)) return false
        if (!goalsStore.notificationsEnabledFlow.first()) return false
        if (!canPost()) return false

        val state = emotion.current()
        val lockActive = timerPreference.activeTimerFlow.first()?.isActive() == true
        val decision = GoalNotificationPolicy.decide(
            state = goalsStore.notifyState(),
            stage = state.stage,
            nowMs = nowMs,
            zone = ZoneId.systemDefault(),
            lockActive = lockActive,
        )
        if (!decision.notify) return false
        val copy = GoalNotificationCopy.forStage(state.stage, state.line) ?: return false
        if (!post(copy)) return false
        goalsStore.saveNotifyState(decision.state)
        true
    }

    private fun canPost(): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) return false
        return context.getSystemService(NotificationManager::class.java) != null
    }

    private fun post(copy: GoalNotificationCopy.Copy): Boolean {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return false
        val open = PendingIntent.getActivity(
            context,
            NOTIFICATION_ID,
            Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val lockNow = PendingIntent.getActivity(
            context,
            NOTIFICATION_ID + 1,
            Intent(context, MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                .putExtra(EXTRA_LOCK_NOW, true),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val notification = NotificationCompat.Builder(context, NUDGE_NOTIFICATION_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_tile_lock)
            .setContentTitle(copy.title)
            .setContentText(copy.body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(copy.body))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(open)
            .addAction(0, GoalNotificationCopy.LOCK_NOW_ACTION, lockNow)
            .build()
        return runCatching { manager.notify(NOTIFICATION_ID, notification) }.isSuccess
    }

    companion object {
        const val NOTIFICATION_ID = 4410
        /** Set on the "지금 잠그기" action so the home screen can open its lock picker. */
        const val EXTRA_LOCK_NOW = "extra_goal_lock_now"
    }
}
