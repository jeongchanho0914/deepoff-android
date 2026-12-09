package pony.tothemoon.core.friendalarm

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import pony.tothemoon.focusguard.R

/** Starts a ring: marks it ringing (dedupe), posts the full-screen notification and opens the ring screen. */
object FriendAlarmRinger {
    private const val CHANNEL_ID = "friend_alarm"
    fun notificationId(id: String): Int = 7_000_000 + (id.hashCode() and 0xFFFFF)

    fun ringIntent(context: Context, id: String): Intent =
        Intent(context, FriendAlarmRingActivity::class.java)
            .putExtra(FriendAlarmScheduler.EXTRA_ALARM_ID, id)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_NO_USER_ACTION)

    /** @return false when the same alarm is already ringing or was already handled (no double ring). */
    fun start(context: Context, id: String): Boolean {
        val store = FriendAlarmLocalStore(context)
        if (!FriendAlarmPolicy.shouldStartRing(id, store.state())) return false
        store.markRinging(id, System.currentTimeMillis())
        store.clearScheduled(id)
        val intent = ringIntent(context, id)
        postNotification(context, id, intent, store.alarm(id))
        // A DeepOff user has already granted the overlay permission for the lock; that also lets this start from the background.
        runCatching { context.startActivity(intent) }
        return true
    }

    fun cancelNotification(context: Context, id: String) {
        context.getSystemService(NotificationManager::class.java)?.cancel(notificationId(id))
    }

    private fun postNotification(context: Context, id: String, intent: Intent, stored: StoredAlarm?) {
        val nm = context.getSystemService(NotificationManager::class.java) ?: return
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL_ID, "친구 알람", NotificationManager.IMPORTANCE_HIGH).apply {
                description = "친구가 보낸 알람이 울릴 때 전체 화면으로 알려요"
                setSound(null, null) // the ring screen plays the alarm sound itself
                enableVibration(false)
            },
        )
        val pi = PendingIntent.getActivity(
            context, notificationId(id), intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_tile_lock)
            .setContentTitle("${stored?.senderName ?: "친구"}의 알람")
            .setContentText(stored?.alarm?.content?.displayText() ?: "알람이 울려요")
            .setCategory(Notification.CATEGORY_ALARM)
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setAutoCancel(true)
            .setContentIntent(pi)
            .setFullScreenIntent(pi, true)
            .build()
        runCatching { nm.notify(notificationId(id), notification) }
    }

}
