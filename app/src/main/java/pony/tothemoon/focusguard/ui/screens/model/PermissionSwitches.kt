package pony.tothemoon.focusguard.ui.screens.model

import pony.tothemoon.feature.timer.service.ShizukuConnectionStatus

/** One 필요한 권한 row: its switch shows [granted]. */
data class PermissionRow(val key: String, val title: String, val sub: String, val granted: Boolean)

/** What the phone says right now (re-read on every resume). */
data class PermissionStatus(
    val accessibility: Boolean,
    val overlay: Boolean,
    val usage: Boolean,
    val exactAlarm: Boolean,
    val phone: Boolean,
    val battery: Boolean,
    val shizuku: ShizukuConnectionStatus,
)

/** The phone screen a permission switch opens. */
enum class PermissionScreen { ACCESSIBILITY, OVERLAY, USAGE_ACCESS, EXACT_ALARM, APP_DETAILS, BATTERY_REQUEST, BATTERY_LIST, SHIZUKU_PERMISSION, SHIZUKU_APP }

object PermissionSwitches {
    val HELPER: String get() = TODO("v18")

    fun shizukuOn(status: ShizukuConnectionStatus): Boolean = TODO("v18")

    fun rows(status: PermissionStatus): List<PermissionRow> = TODO("v18")

    fun screen(key: String, granted: Boolean, sdkInt: Int, shizuku: ShizukuConnectionStatus): PermissionScreen? = TODO("v18")
}
