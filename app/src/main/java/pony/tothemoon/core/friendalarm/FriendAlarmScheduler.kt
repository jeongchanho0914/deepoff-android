package pony.tothemoon.core.friendalarm

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri

/**
 * Sets the recipient's own alarm with [AlarmManager.setAlarmClock]: exact, shown by the system (status-bar alarm
 * icon, next-alarm), allowed in Doze, and it needs no exact-alarm permission. Nothing is polled between alarms.
 */
object FriendAlarmScheduler {
    const val ACTION_FIRE = "pony.tothemoon.focusguard.FRIEND_ALARM_FIRE"
    const val EXTRA_ALARM_ID = "extra_friend_alarm_id"

    fun schedule(context: Context, id: String, atMs: Long) {
        val am = context.getSystemService(AlarmManager::class.java) ?: return
        val showIntent = PendingIntent.getActivity(
            context, 0,
            context.packageManager.getLaunchIntentForPackage(context.packageName) ?: Intent(),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        runCatching { am.setAlarmClock(AlarmManager.AlarmClockInfo(atMs, showIntent), firePendingIntent(context, id)) }
    }

    fun cancel(context: Context, id: String) {
        val am = context.getSystemService(AlarmManager::class.java) ?: return
        runCatching { am.cancel(firePendingIntent(context, id)) }
    }

    private fun firePendingIntent(context: Context, id: String): PendingIntent {
        val intent = Intent(context, FriendAlarmReceiver::class.java)
            .setAction(ACTION_FIRE)
            .setData(Uri.parse("deepoff-friend-alarm://$id"))
            .putExtra(EXTRA_ALARM_ID, id)
        return PendingIntent.getBroadcast(context, 0, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
    }
}
