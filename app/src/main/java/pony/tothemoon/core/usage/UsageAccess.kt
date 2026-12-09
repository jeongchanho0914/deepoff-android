package pony.tothemoon.core.usage

import android.app.AppOpsManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Process
import android.provider.Settings

/** The PACKAGE_USAGE_STATS special access: check it and send the user to its settings page. */
object UsageAccess {
    @Suppress("DEPRECATION")
    fun isGranted(context: Context): Boolean {
        val appOps = context.getSystemService(Context.APP_OPS_SERVICE) as? AppOpsManager ?: return false
        val mode = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.Q) {
            appOps.unsafeCheckOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), context.packageName)
        } else {
            appOps.checkOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), context.packageName)
        }
        return mode == AppOpsManager.MODE_ALLOWED
    }

    /** Deep link to this app's row on the usage-access page (Android 10+), else the list. */
    fun settingsIntent(context: Context, deepLink: Boolean = true): Intent =
        Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS).apply {
            if (deepLink) data = Uri.parse("package:${context.packageName}")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }

    /** Opens the settings page; falls back to the plain list when a device rejects the deep link. */
    fun openSettings(context: Context): Boolean =
        runCatching { context.startActivity(settingsIntent(context)) }.isSuccess ||
            runCatching { context.startActivity(settingsIntent(context, deepLink = false)) }.isSuccess
}
