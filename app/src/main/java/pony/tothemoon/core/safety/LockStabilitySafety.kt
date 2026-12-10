package pony.tothemoon.core.safety

import kotlinx.coroutines.CancellationException
import kotlin.math.roundToInt

/** Window layout parameters derived before WindowManager.addView is called. */
data class OverlayWindowSpec(
    val isBreakBanner: Boolean,
    val widthMatchParent: Boolean,
    val heightMatchParent: Boolean,
    val topCenterGravity: Boolean,
    val yOffsetPx: Int,
    val focusable: Boolean,
    val touchModal: Boolean,
)

/** Pure safety helpers closing power-menu fall-through, call/alarm overlay, and crash gaps. */
object LockStabilitySafety {
    private val DEDICATED_POWER_MENU_PACKAGES = setOf(
        "com.samsung.android.globalactions",
        "com.samsung.android.sidekey",
    )

    fun shouldDismissSystemUiShade(
        packageName: String,
        systemUiPackages: Set<String>,
        isPowerMenuActive: Boolean,
    ): Boolean = packageName in systemUiPackages && !isPowerMenuActive

    fun shouldPassThroughProtectionForPowerMenu(
        packageName: String,
        isPowerMenuActive: Boolean,
    ): Boolean {
        if (packageName in DEDICATED_POWER_MENU_PACKAGES) return true
        return packageName == "android" && isPowerMenuActive
    }

    fun isCallStateActive(callState: Int?): Boolean = callState != null && callState != 0

    /** AudioManager modes (no permission needed) that mean a phone call rings or is connected. */
    private val CALL_AUDIO_MODES = setOf(
        1, // MODE_RINGTONE
        2, // MODE_IN_CALL
        4, // MODE_CALL_SCREENING
        5, // MODE_CALL_REDIRECT
    )

    private fun isCallAudioMode(audioMode: Int?): Boolean = audioMode in CALL_AUDIO_MODES

    /**
     * A visible dialer is not a call: the system EmergencyDialer opens with none, and marking it as one kept
     * the launcher usable after HOME. When telephony can be read (READ_PHONE_STATE) only it decides, so no
     * app can fake a call through the audio mode. Without it, a ringing or in-call audio mode or an
     * in-call-only screen (a silent ring leaves the audio mode normal) counts; with no audio mode either,
     * any explicit call screen does, so an incoming call is never covered.
     */
    fun shouldMarkPhoneCallActive(callState: Int?, explicitCallPackage: String?, audioMode: Int? = null): Boolean = when {
        callState != null -> isCallStateActive(callState)
        isCallAudioMode(audioMode) || LockSafetyDecisions.isInCallOnlyPackage(explicitCallPackage) -> true
        else -> audioMode == null && !explicitCallPackage.isNullOrBlank()
    }

    /**
     * While a dialer, the phone shortcut or an alarm app is temporarily allowed, the lock comes back as
     * soon as the launcher or any package that is not allowed is in front. An active call is never covered,
     * and an unknown foreground changes nothing.
     */
    fun shouldRestoreAfterTemporaryAllow(
        foregroundPackage: String?,
        isHomeLauncher: Boolean,
        isForegroundAllowed: Boolean,
        callInProgress: Boolean,
    ): Boolean = when {
        callInProgress || foregroundPackage == null -> false
        isHomeLauncher -> true
        else -> !isForegroundAllowed
    }

    /**
     * A call-UI or alarm event is the foreground only when its window just came up or is the active window.
     * A late content change from a dialer already sent behind the launcher (or arriving mid-transition, when
     * the active window is unknown) must not count, or it would re-hide a lock that just came back.
     * New call and alarm screens arrive as window-state changes, so they always pass.
     */
    fun isSystemSurfaceEventInForeground(
        isWindowStateChange: Boolean,
        eventPackage: String,
        activeRootPackage: String?,
    ): Boolean = isWindowStateChange || activeRootPackage == eventPackage

    fun shouldRequestTemporaryOverlayAllow(
        isOverlayCurrentlyVisible: Boolean,
        currentAllowedPackages: Set<String>,
        targetPackage: String,
    ): Boolean = isOverlayCurrentlyVisible || targetPackage !in currentAllowedPackages

    fun isTransitionFramePackage(
        packageName: String,
        dynamicHomePackage: String?,
        launchingTargetPkg: String?,
        staticTransitionPackages: Set<String>,
    ): Boolean =
        packageName == launchingTargetPkg ||
            packageName == dynamicHomePackage ||
            packageName in staticTransitionPackages

    fun overlayWindowSpec(isPomodoroBreak: Boolean, density: Float): OverlayWindowSpec {
        val presentation = LockSafetyDecisions.overlayPresentation(isPomodoroBreak)
        return if (presentation == OverlayPresentation.BREAK_BANNER) {
            OverlayWindowSpec(
                isBreakBanner = true,
                widthMatchParent = false,
                heightMatchParent = false,
                topCenterGravity = true,
                yOffsetPx = (40f * density).roundToInt(),
                focusable = false,
                touchModal = false,
            )
        } else {
            OverlayWindowSpec(
                isBreakBanner = false,
                widthMatchParent = true,
                heightMatchParent = true,
                topCenterGravity = false,
                yOffsetPx = 0,
                focusable = true,
                touchModal = true,
            )
        }
    }

    /**
     * The package a 전화/긴급전화 launch gets its launch grace for. With no default dialer the intent resolves
     * to the system chooser ("android", or "com.android.intentresolver" from Android 14), which is no dialer:
     * then the default dialer, or none.
     */
    fun dialerLaunchPackage(resolvedPackage: String?, defaultDialerPackage: String?): String? =
        resolvedPackage?.takeIf { it !in CHOOSER_PACKAGES } ?: defaultDialerPackage

    private val CHOOSER_PACKAGES = setOf("android", "com.android.intentresolver")

    fun shouldHideOverlayAfterEmergencyDialerLaunch(startActivitySucceeded: Boolean): Boolean =
        LockSafetyDecisions.shouldPublishForegroundPackage(startActivitySucceeded)
}

/** Tracks system daltonizer state only when DeepOff successfully applies grayscale. */
class DaltonizerSessionTracker {
    private var originalState: DaltonizerState? = null
    private var appliedState: DaltonizerState? = null

    fun beginGrayscaleSession(
        currentState: DaltonizerState,
        appliedState: DaltonizerState,
        applySucceeded: Boolean,
    ): Boolean {
        if (!applySucceeded) return false
        if (originalState == null) {
            originalState = currentState
            this.appliedState = appliedState
        }
        return true
    }

    fun resolveRestoreState(currentState: DaltonizerState): DaltonizerState? {
        val original = originalState ?: return null
        val applied = appliedState ?: return null
        return if (LockSafetyDecisions.shouldRestoreDaltonizer(original, currentState, applied)) {
            original
        } else {
            null
        }
    }

    fun clear() {
        originalState = null
        appliedState = null
    }
}

/** Ensures async BroadcastReceiver handlers never leak non-cancellation exceptions. */
object ReceiverExecutionSafety {
    suspend fun runSafely(
        onError: (Exception) -> Unit,
        block: suspend () -> Unit,
    ) {
        try {
            block()
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            onError(error)
        }
    }
}
