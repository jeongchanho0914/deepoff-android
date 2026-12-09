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

    fun shouldMarkPhoneCallActive(callState: Int?, explicitCallPackage: String?): Boolean =
        isCallStateActive(callState) || !explicitCallPackage.isNullOrBlank()

    fun shouldRequestTemporaryOverlayAllow(
        isOverlayCurrentlyVisible: Boolean,
        currentAllowedPackages: Set<String>,
        targetPackage: String,
    ): Boolean = isOverlayCurrentlyVisible || targetPackage !in currentAllowedPackages

    fun shouldSkipTopPackageCheck(
        topPackage: String?,
        selfPackage: String,
        isOverlayCurrentlyVisible: Boolean,
        withinAllowGrace: Boolean,
    ): Boolean {
        if (topPackage == null) return true
        return topPackage == selfPackage && !isOverlayCurrentlyVisible && withinAllowGrace
    }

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
