package pony.tothemoon.core.safety

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.provider.AlarmClock
import android.provider.Settings
import android.telecom.TelecomManager

object LockSystemPackageResolver {
    fun resolve(context: Context): SystemPackageSnapshot {
        val packageManager = context.packageManager
        val homeIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
        val resolvedHome = runCatching {
            packageManager.resolveActivity(homeIntent, PackageManager.MATCH_DEFAULT_ONLY)
                ?.activityInfo?.packageName
        }.getOrNull()
        val homePackage = resolvedHome?.takeIf {
            it != "android" && it != context.packageName
        } ?: runCatching {
            packageManager.queryIntentActivities(homeIntent, PackageManager.MATCH_DEFAULT_ONLY)
                .mapNotNull { it.activityInfo?.packageName }
                .firstOrNull { it != "android" && it != context.packageName }
        }.getOrNull()
        val defaultDialer = runCatching {
            context.getSystemService(TelecomManager::class.java)?.defaultDialerPackage
        }.getOrNull()
        val currentIme = runCatching {
            ComponentName.unflattenFromString(
                Settings.Secure.getString(context.contentResolver, Settings.Secure.DEFAULT_INPUT_METHOD),
            )?.packageName
        }.getOrNull()
        val alarmPackages = mutableSetOf<String>()
        val alarmActions = listOf(
            AlarmClock.ACTION_SHOW_ALARMS,
            AlarmClock.ACTION_SET_ALARM,
            AlarmClock.ACTION_DISMISS_ALARM,
            AlarmClock.ACTION_SNOOZE_ALARM,
        )
        for (action in alarmActions) {
            val intent = Intent(action)
            runCatching {
                packageManager.queryIntentActivities(intent, PackageManager.MATCH_ALL)
                    .mapNotNullTo(alarmPackages) { it.activityInfo?.packageName }
            }
        }
        return SystemPackageSnapshot(
            defaultDialerPackage = defaultDialer,
            homeLauncherPackage = homePackage,
            currentImePackage = currentIme,
            alarmPackages = alarmPackages,
        )
    }
}
