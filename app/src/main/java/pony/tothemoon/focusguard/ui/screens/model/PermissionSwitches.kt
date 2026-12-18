package pony.tothemoon.focusguard.ui.screens.model

import pony.tothemoon.feature.timer.service.ShizukuConnectionStatus

/** One 필요한 권한 row: its switch shows [granted], the phone's real state. */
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

/**
 * 설정 › 필요한 권한 (v18): every row is a switch that shows the real state. A tap never flips it; it
 * opens the phone screen where the user turns the permission on or off, and the row follows on resume.
 */
object PermissionSwitches {
    const val HELPER = "켜거나 끄면 휴대폰 설정 화면이 열려요"

    fun shizukuOn(status: ShizukuConnectionStatus): Boolean =
        status == ShizukuConnectionStatus.SHIZUKU_READY || status == ShizukuConnectionStatus.PERMANENT_READY

    fun rows(status: PermissionStatus): List<PermissionRow> = listOf(
        PermissionRow("accessibility", "접근성 서비스", "숏폼과 앱을 알아보고 막아요", status.accessibility),
        PermissionRow("overlay", "다른 앱 위에 표시", "잠금 화면을 띄워요", status.overlay),
        PermissionRow("usage", "사용 기록 접근", "오늘 쓴 시간을 이 휴대폰 안에서 계산해요", status.usage),
        PermissionRow("alarm", "정확한 알람", "예약 잠금과 친구 알람을 제때 울려요", status.exactAlarm),
        PermissionRow("phone", "전화 권한", "통화 중에는 잠금 화면을 잠시 비켜요", status.phone),
        PermissionRow("battery", "배터리 최적화 예외", "잠금이 꺼지지 않게 해요", status.battery),
        PermissionRow("shizuku", "Shizuku", "선택 · 더 단단하게 막아요", shizukuOn(status.shizuku)),
    )

    /**
     * The screen a tap opens. A granted battery exception opens the optimization list (the request
     * dialog can only grant); exact alarms have no screen before Android 12, so the app's details open.
     */
    fun screen(key: String, granted: Boolean, sdkInt: Int, shizuku: ShizukuConnectionStatus): PermissionScreen? = when (key) {
        "accessibility" -> PermissionScreen.ACCESSIBILITY
        "overlay" -> PermissionScreen.OVERLAY
        "usage" -> PermissionScreen.USAGE_ACCESS
        "alarm" -> if (sdkInt >= 31) PermissionScreen.EXACT_ALARM else PermissionScreen.APP_DETAILS
        "phone" -> PermissionScreen.APP_DETAILS
        "battery" -> if (granted) PermissionScreen.BATTERY_LIST else PermissionScreen.BATTERY_REQUEST
        "shizuku" -> if (shizuku == ShizukuConnectionStatus.NEED_PERMISSION) PermissionScreen.SHIZUKU_PERMISSION else PermissionScreen.SHIZUKU_APP
        else -> null
    }
}
