package pony.tothemoon.core.safety

import pony.tothemoon.core.model.LockType

data class SystemPackageSnapshot(
    val defaultDialerPackage: String? = null,
    val homeLauncherPackage: String? = null,
    val currentImePackage: String? = null,
    val alarmPackages: Set<String> = emptySet(),
)

data class DisplayGeometry(
    val rotation: Int,
    val width: Int,
    val height: Int,
)

data class DaltonizerState(
    val enabled: Boolean,
    val mode: Int,
)

enum class ReminderDelivery { NOTIFICATION }
enum class OverlayPresentation { FULL_LOCK, BREAK_BANNER }

/** Pure decisions shared by the lock services and JVM regression tests. */
object LockSafetyDecisions {
    const val FORCE_STOP_COOLDOWN_MS = 2_000L

    /** Screens that only exist while a call rings or is connected (a dialer also opens without one). */
    private val IN_CALL_ONLY_PACKAGES = setOf(
        "com.samsung.android.incallui",
        "com.android.incallui",
        "com.android.server.telecom",
    )

    private val CALL_UI_PACKAGES = IN_CALL_ONLY_PACKAGES + setOf(
        "com.android.phone",
        "com.samsung.android.dialer",
        "com.android.dialer",
        "com.google.android.dialer",
    )

    private val ALARM_PACKAGES = setOf(
        "com.sec.android.app.clockpackage",
        "com.google.android.deskclock",
    )

    private val KEYGUARD_SURFACE_PACKAGES = setOf(
        "com.samsung.android.app.aodservice",
        "com.samsung.android.dynamiclock",
    )

    private val POWER_MENU_PACKAGES = setOf(
        "android",
        "com.samsung.android.globalactions",
        "com.samsung.android.sidekey",
    )

    private val POWER_MENU_CLASS_PARTS = listOf(
        "GlobalActions", "Shutdown", "PowerOff", "PowerDialog",
    )

    private val POWER_MENU_TEXT = listOf(
        "전원 끄기", "다시 시작", "안전 모드", "Power off", "Restart", "Safe mode",
    )

    private val KEYGUARD_CLASS_PARTS = listOf(
        "Bouncer", "Biometric", "PinView", "PatternView", "PasswordView",
        "AuthContainer", "KeyguardSecurity", "KeyguardHost", "KeyguardInput",
        "KeyguardPin", "KeyguardPattern", "KeyguardPassword",
        "KeyguardSimPin", "KeyguardSimPuk", "KeyguardAbsKeyInput", "KeyguardBiometric",
    )

    private val NON_AUTH_KEYGUARD_CLASS_PARTS = listOf(
        "KeyguardStatusBar", "KeyguardClock", "KeyguardSlice",
        "KeyguardIndication", "KeyguardBottomArea",
    )

    private val QUICK_SETTINGS_CLASS_PARTS = listOf(
        "QuickSettings", "QSPanel", "QSTile", "BrightnessMirror",
    )

    private val QUICK_SETTINGS_VIEW_ID_PARTS = listOf(
        "quick_settings", "qs_panel", "qs_container", "qs_tile", "brightness_mirror", "qs_pager",
    )

    private val QUICK_SETTINGS_TEXT_PARTS = listOf(
        "빠른 설정", "Quick settings", "비행기 탑승 모드", "Airplane mode", "모바일 데이터", "Mobile data",
    )

    private val FORCE_STOP_EXACT_EXEMPTIONS = CALL_UI_PACKAGES + ALARM_PACKAGES + POWER_MENU_PACKAGES + setOf(
        "com.android.systemui",
        "com.samsung.android.app.aodservice",
        "com.samsung.android.dynamiclock",
        "com.google.android.gms",
    )

    fun shouldProcessAccessibilityEvent(isInteractive: Boolean): Boolean = isInteractive

    fun shouldBringAppToFront(isInteractive: Boolean): Boolean = isInteractive

    fun isCallUiPackage(packageName: String, packages: SystemPackageSnapshot): Boolean =
        packageName in CALL_UI_PACKAGES || packageName == packages.defaultDialerPackage

    fun isInCallOnlyPackage(packageName: String?): Boolean = packageName in IN_CALL_ONLY_PACKAGES

    fun isAlarmPackage(packageName: String, packages: SystemPackageSnapshot): Boolean =
        packageName in ALARM_PACKAGES || packageName in packages.alarmPackages

    fun isInputMethodPackage(packageName: String, packages: SystemPackageSnapshot): Boolean =
        packageName == packages.currentImePackage

    fun isHomeLauncherPackage(packageName: String, packages: SystemPackageSnapshot): Boolean =
        packageName == packages.homeLauncherPackage

    fun isAlwaysAllowedPackage(packageName: String, packages: SystemPackageSnapshot): Boolean =
        isCallUiPackage(packageName, packages) ||
            isAlarmPackage(packageName, packages) ||
            isPowerMenuPackage(packageName) ||
            isKeyguardSurfacePackage(packageName)

    fun shouldForceStopPackage(
        packageName: String,
        packages: SystemPackageSnapshot,
        ownPackage: String? = null,
    ): Boolean {
        if (packageName.isBlank()) return false
        // DeepOff itself hosts the lock overlay and the friend-alarm ring screen: never stop it.
        if (ownPackage != null && FriendAlarmLockPolicy.isOwnPackage(packageName, ownPackage)) return false
        if (packageName in FORCE_STOP_EXACT_EXEMPTIONS) return false
        if (packageName in packages.alarmPackages ||
            packageName == packages.defaultDialerPackage ||
            packageName == packages.homeLauncherPackage ||
            packageName == packages.currentImePackage
        ) return false
        return !packageName.startsWith("com.android.dreams.")
    }

    fun isKeyguardSurfacePackage(packageName: String): Boolean =
        packageName in KEYGUARD_SURFACE_PACKAGES || packageName.startsWith("com.android.dreams.")

    fun isPowerMenuPackage(packageName: String): Boolean =
        packageName in POWER_MENU_PACKAGES || packageName == "com.android.systemui"

    fun isPowerMenuEvent(packageName: String, className: String, visibleText: Iterable<String>): Boolean {
        if (packageName !in POWER_MENU_PACKAGES && packageName != "com.android.systemui") return false
        if (POWER_MENU_CLASS_PARTS.any { className.contains(it, ignoreCase = true) }) return true
        return visibleText.any { text -> POWER_MENU_TEXT.any { text.contains(it, ignoreCase = true) } }
    }

    fun shouldPassThroughPowerMenu(isPowerMenuEvent: Boolean): Boolean = isPowerMenuEvent

    fun hasVisibleQuickSettings(
        visibleNodeClassNames: Iterable<String>,
        visibleViewIds: Iterable<String> = emptyList(),
        visibleTexts: Iterable<String> = emptyList(),
    ): Boolean =
        visibleNodeClassNames.any { className ->
            QUICK_SETTINGS_CLASS_PARTS.any { className.contains(it, ignoreCase = true) }
        } ||
            visibleViewIds.any { viewId ->
                QUICK_SETTINGS_VIEW_ID_PARTS.any { viewId.contains(it, ignoreCase = true) }
            } ||
            visibleTexts.any { text ->
                QUICK_SETTINGS_TEXT_PARTS.any { text.contains(it, ignoreCase = true) }
            }

    fun hasVisibleKeyguardAuthentication(visibleNodeClassNames: Iterable<String>): Boolean =
        visibleNodeClassNames.any { className ->
            NON_AUTH_KEYGUARD_CLASS_PARTS.none { className.contains(it, ignoreCase = true) } &&
                KEYGUARD_CLASS_PARTS.any { className.contains(it, ignoreCase = true) }
        }

    fun shouldExemptKeyguardEvent(
        packageName: String,
        visibleNodeClassNames: Iterable<String>,
        visibleViewIds: Iterable<String> = emptyList(),
        visibleTexts: Iterable<String> = emptyList(),
    ): Boolean {
        if (isKeyguardSurfacePackage(packageName)) return true
        if (packageName == "com.samsung.android.biometrics.app.setting" ||
            packageName == "com.android.systemui.biometrics"
        ) return visibleNodeClassNames.any()
        if (packageName != "com.android.systemui" && packageName != "miui.systemui.plugin") return false
        return !hasVisibleQuickSettings(visibleNodeClassNames, visibleViewIds, visibleTexts) &&
            hasVisibleKeyguardAuthentication(visibleNodeClassNames)
    }

    fun forceStopCooldownElapsed(lastStopAtMs: Long, nowMs: Long): Boolean =
        nowMs - lastStopAtMs >= FORCE_STOP_COOLDOWN_MS

    fun appLockPollingIntervalMs(
        isInteractive: Boolean,
        shizukuReady: Boolean,
        accessibilityRunning: Boolean,
    ): Long = when {
        !isInteractive -> 1_000L
        !shizukuReady -> 5_000L
        accessibilityRunning -> 500L
        else -> 150L
    }

    fun overlayPollingIntervalMs(@Suppress("UNUSED_PARAMETER") isInteractive: Boolean): Long = 1_000L

    fun shouldUpdateOverlay(isInteractive: Boolean): Boolean = isInteractive

    fun shouldRelayoutDisplay(
        isDefaultDisplay: Boolean,
        isDisplayOn: Boolean,
        previous: DisplayGeometry,
        current: DisplayGeometry,
    ): Boolean = isDefaultDisplay && isDisplayOn && previous != current

    fun shouldPersistPhoneLock(hasOverlayPermission: Boolean): Boolean = hasOverlayPermission

    fun shouldHandleAppLockTimer(lockType: LockType?): Boolean = lockType == LockType.APP_LOCK

    fun shouldRequestReadPhoneState(isPermissionGranted: Boolean): Boolean = !isPermissionGranted

    fun shouldRunCredentialStorageWork(isUserUnlocked: Boolean): Boolean = isUserUnlocked

    fun reminderDelivery(): ReminderDelivery = ReminderDelivery.NOTIFICATION

    fun overlayPresentation(isPomodoroBreak: Boolean): OverlayPresentation =
        if (isPomodoroBreak) OverlayPresentation.BREAK_BANNER else OverlayPresentation.FULL_LOCK

    fun shouldPublishOverlayView(addViewSucceeded: Boolean): Boolean = addViewSucceeded

    fun shouldRetryOverlay(addViewSucceeded: Boolean): Boolean = !addViewSucceeded

    fun shouldPublishForegroundPackage(startActivitySucceeded: Boolean): Boolean = startActivitySucceeded

    fun shouldRestoreDaltonizer(
        original: DaltonizerState,
        current: DaltonizerState,
        appliedByDeepOff: DaltonizerState,
    ): Boolean = original != appliedByDeepOff && current == appliedByDeepOff
}
