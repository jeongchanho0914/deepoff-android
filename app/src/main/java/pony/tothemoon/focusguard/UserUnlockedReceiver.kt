package pony.tothemoon.focusguard

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/** Starts the Application after user unlock if a direct-boot component started it earlier. */
class UserUnlockedReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) = Unit
}
