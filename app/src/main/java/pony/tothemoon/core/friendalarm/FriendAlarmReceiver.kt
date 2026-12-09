package pony.tothemoon.core.friendalarm

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/** Receives the AlarmManager entry of a friend alarm, and re-arms entries after a package update or a clock change. */
class FriendAlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        when (intent?.action) {
            FriendAlarmScheduler.ACTION_FIRE -> {
                val id = intent.getStringExtra(FriendAlarmScheduler.EXTRA_ALARM_ID) ?: return
                FriendAlarmRinger.start(context.applicationContext, id)
            }
            Intent.ACTION_MY_PACKAGE_REPLACED, Intent.ACTION_TIME_CHANGED, Intent.ACTION_TIMEZONE_CHANGED -> {
                val pending = goAsync()
                scope.launch {
                    try {
                        FriendAlarmCoordinator.restoreFromLocal(context.applicationContext)
                    } finally {
                        pending.finish()
                    }
                }
            }
        }
    }

    private companion object {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    }
}
