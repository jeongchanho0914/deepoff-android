package pony.tothemoon.core.friendalarm

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.PowerManager
import com.google.firebase.firestore.ListenerRegistration

/**
 * The realtime listener for "now" alarms. Without push the only way to ring right away is a Firestore listener, so it
 * is attached only while the screen is on and DeepOff's UI or lock overlay is showing (see [FriendAlarmLivePolicy]).
 * In the background or with the screen off it is detached; the alarm then rings on the next wake (scheduled check).
 */
object FriendAlarmLive {
    private val repo by lazy { FriendAlarmRepository() }
    private var registration: ListenerRegistration? = null
    private var screenReceiver: BroadcastReceiver? = null
    private var appUiVisible = false
    private var lockOverlayShowing = false

    @Synchronized
    fun setAppUiVisible(context: Context, visible: Boolean) {
        appUiVisible = visible
        refresh(context.applicationContext)
    }

    @Synchronized
    fun setLockOverlayShowing(context: Context, showing: Boolean) {
        lockOverlayShowing = showing
        refresh(context.applicationContext)
    }

    private fun refresh(context: Context) {
        val interactive = context.getSystemService(PowerManager::class.java)?.isInteractive == true
        val uid = repo.currentVerifiedUid()
        val listen = FriendAlarmLivePolicy.shouldListen(uid != null, interactive, appUiVisible, lockOverlayShowing)
        if (listen && uid != null) {
            if (registration == null) {
                registration = repo.listenActiveForMe(uid) { alarms -> FriendAlarmCoordinator.onLiveSnapshot(context, alarms) }
            }
        } else {
            registration?.remove()
            registration = null
        }
        // Follow the screen only while something is showing; otherwise there is nothing to watch.
        if (appUiVisible || lockOverlayShowing) {
            if (screenReceiver == null) {
                val receiver = object : BroadcastReceiver() {
                    override fun onReceive(c: Context, i: Intent?) = synchronized(this@FriendAlarmLive) { refresh(context) }
                }
                context.registerReceiver(receiver, IntentFilter().apply {
                    addAction(Intent.ACTION_SCREEN_OFF)
                    addAction(Intent.ACTION_SCREEN_ON)
                })
                screenReceiver = receiver
            }
        } else {
            screenReceiver?.let { runCatching { context.unregisterReceiver(it) } }
            screenReceiver = null
        }
    }
}
