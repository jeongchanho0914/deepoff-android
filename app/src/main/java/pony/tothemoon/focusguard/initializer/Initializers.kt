package pony.tothemoon.focusguard.initializer

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import androidx.core.content.ContextCompat
import androidx.startup.Initializer
import pony.tothemoon.core.alarm.TimeTickReceiver
import pony.tothemoon.focusguard.R

const val LOCK_NOTIFICATION_CHANNEL_ID = "lock_status_silent_channel"
const val REMINDER_NOTIFICATION_CHANNEL_ID = "reminder_notification_channel"
const val NUDGE_NOTIFICATION_CHANNEL_ID = "nudge_notification_channel"

class NotificationInitializer : Initializer<Unit> {
    override fun create(context: Context) {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        val lockChannel = NotificationChannel(
            LOCK_NOTIFICATION_CHANNEL_ID,
            context.getString(R.string.lock_notification_channel_name),
            NotificationManager.IMPORTANCE_LOW,
        ).apply {
            setSound(null, null)
            enableVibration(false)
            setShowBadge(false)
        }
        val reminderChannel = NotificationChannel(
            REMINDER_NOTIFICATION_CHANNEL_ID,
            context.getString(R.string.reminder_notification_channel_name),
            NotificationManager.IMPORTANCE_DEFAULT,
        )
        val nudgeChannel = NotificationChannel(
            NUDGE_NOTIFICATION_CHANNEL_ID,
            "집중 코칭 · 딴짓 경고 알림",
            NotificationManager.IMPORTANCE_HIGH,
        )
        manager.createNotificationChannel(lockChannel)
        manager.createNotificationChannel(reminderChannel)
        manager.createNotificationChannel(nudgeChannel)
    }

    override fun dependencies(): List<Class<out Initializer<*>>> = emptyList()
}

class AlarmInitializer : Initializer<Unit> {
    override fun create(context: Context) {
        ContextCompat.registerReceiver(
            context.applicationContext,
            TimeTickReceiver(),
            IntentFilter(Intent.ACTION_TIME_TICK),
            ContextCompat.RECEIVER_EXPORTED,
        )
    }

    override fun dependencies(): List<Class<out Initializer<*>>> = listOf(NotificationInitializer::class.java)
}
