package pony.tothemoon.core.safety

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LockSafetyGapRegressionTest {

    @Test
    fun keyguardExcludesNonAuthenticationSystemUiViewsAndDetectsVisibleQuickSettingsIds() {
        assertFalse(
            LockSafetyDecisions.hasVisibleKeyguardAuthentication(
                visibleNodeClassNames = listOf(
                    "com.android.systemui.statusbar.phone.KeyguardStatusBarView",
                    "com.android.keyguard.KeyguardClockSwitch",
                    "com.android.systemui.statusbar.KeyguardIndicationArea",
                ),
            ),
        )
        assertFalse(
            LockSafetyDecisions.shouldExemptKeyguardEvent(
                packageName = "com.android.systemui",
                visibleNodeClassNames = listOf(
                    "com.android.systemui.statusbar.phone.KeyguardStatusBarView",
                ),
            ),
        )
        assertTrue(
            LockSafetyDecisions.hasVisibleQuickSettings(
                visibleNodeClassNames = listOf("android.widget.FrameLayout"),
                visibleViewIds = listOf("com.android.systemui:id/quick_settings_panel"),
                visibleTexts = emptyList(),
            ),
        )
        assertFalse(
            LockSafetyDecisions.shouldExemptKeyguardEvent(
                packageName = "com.android.systemui",
                visibleNodeClassNames = listOf("com.android.systemui.KeyguardPasswordView"),
                visibleViewIds = listOf("com.android.systemui:id/quick_settings_panel"),
                visibleTexts = emptyList(),
            ),
        )
        assertFalse(
            LockSafetyDecisions.shouldExemptKeyguardEvent(
                packageName = "com.android.systemui",
                visibleNodeClassNames = listOf("com.android.systemui.KeyguardPasswordView"),
                visibleViewIds = emptyList(),
                visibleTexts = listOf("Quick settings"),
            ),
        )
    }

    @Test
    fun powerMenuFollowUpAndDialogEventsBypassShadeAndLockSections() {
        assertFalse(
            LockStabilitySafety.shouldDismissSystemUiShade(
                packageName = "com.android.systemui",
                systemUiPackages = setOf("com.android.systemui", "miui.systemui.plugin"),
                isPowerMenuActive = true,
            ),
        )
        assertTrue(
            LockStabilitySafety.shouldDismissSystemUiShade(
                packageName = "com.android.systemui",
                systemUiPackages = setOf("com.android.systemui", "miui.systemui.plugin"),
                isPowerMenuActive = false,
            ),
        )
        assertTrue(
            LockStabilitySafety.shouldPassThroughProtectionForPowerMenu(
                packageName = "com.samsung.android.globalactions",
                isPowerMenuActive = false,
            ),
        )
        assertTrue(
            LockStabilitySafety.shouldPassThroughProtectionForPowerMenu(
                packageName = "com.samsung.android.sidekey",
                isPowerMenuActive = false,
            ),
        )
        assertTrue(
            LockStabilitySafety.shouldPassThroughProtectionForPowerMenu(
                packageName = "android",
                isPowerMenuActive = true,
            ),
        )
        assertFalse(
            LockStabilitySafety.shouldPassThroughProtectionForPowerMenu(
                packageName = "android",
                isPowerMenuActive = false,
            ),
        )
    }

    @Test
    fun nullCallStateAloneDoesNotMarkPhoneCallActiveAndRepeatedOverlayAllowIsDeduped() {
        assertFalse(LockStabilitySafety.isCallStateActive(callState = null))
        assertFalse(LockStabilitySafety.isCallStateActive(callState = 0))
        assertTrue(LockStabilitySafety.isCallStateActive(callState = 1))
        assertTrue(LockStabilitySafety.isCallStateActive(callState = 2))

        assertFalse(
            LockStabilitySafety.shouldMarkPhoneCallActive(
                callState = null,
                explicitCallPackage = null,
            ),
        )
        assertTrue(
            LockStabilitySafety.shouldMarkPhoneCallActive(
                callState = null,
                explicitCallPackage = "com.google.android.dialer",
            ),
        )

        assertTrue(
            LockStabilitySafety.shouldRequestTemporaryOverlayAllow(
                isOverlayCurrentlyVisible = true,
                currentAllowedPackages = setOf("com.google.android.dialer"),
                targetPackage = "com.google.android.dialer",
            ),
        )
        assertFalse(
            LockStabilitySafety.shouldRequestTemporaryOverlayAllow(
                isOverlayCurrentlyVisible = false,
                currentAllowedPackages = setOf("com.google.android.dialer"),
                targetPackage = "com.google.android.dialer",
            ),
        )
        assertTrue(
            LockStabilitySafety.shouldRequestTemporaryOverlayAllow(
                isOverlayCurrentlyVisible = false,
                currentAllowedPackages = setOf("com.google.android.dialer"),
                targetPackage = "com.google.android.deskclock",
            ),
        )

        assertTrue(
            LockStabilitySafety.shouldSkipTopPackageCheck(
                topPackage = "pony.tothemoon.focusguard",
                selfPackage = "pony.tothemoon.focusguard",
                isOverlayCurrentlyVisible = false,
                withinAllowGrace = true,
            ),
        )
        assertFalse(
            LockStabilitySafety.shouldSkipTopPackageCheck(
                topPackage = "pony.tothemoon.focusguard",
                selfPackage = "pony.tothemoon.focusguard",
                isOverlayCurrentlyVisible = false,
                withinAllowGrace = false,
            ),
        )
    }

    @Test
    fun pomodoroBreakRestartCreatesNonBlockingBannerParamsBeforeAttach() {
        val breakSpec = LockStabilitySafety.overlayWindowSpec(
            isPomodoroBreak = true,
            density = 3.0f,
        )
        assertTrue(breakSpec.isBreakBanner)
        assertFalse(breakSpec.widthMatchParent)
        assertFalse(breakSpec.heightMatchParent)
        assertTrue(breakSpec.topCenterGravity)
        assertEquals(120, breakSpec.yOffsetPx)
        assertFalse(breakSpec.focusable)
        assertFalse(breakSpec.touchModal)

        val lockSpec = LockStabilitySafety.overlayWindowSpec(
            isPomodoroBreak = false,
            density = 3.0f,
        )
        assertFalse(lockSpec.isBreakBanner)
        assertTrue(lockSpec.widthMatchParent)
        assertTrue(lockSpec.heightMatchParent)
        assertTrue(lockSpec.focusable)
        assertTrue(lockSpec.touchModal)
    }

    @Test
    fun alarmReceiverOuterSafetyCatchesUnexpectedActionExceptions() = runBlocking {
        var caught: Exception? = null
        ReceiverExecutionSafety.runSafely(
            onError = { caught = it },
        ) {
            throw IllegalStateException("room or datastore read failed")
        }
        assertEquals("room or datastore read failed", caught?.message)

        var cancellationPropagated = false
        try {
            ReceiverExecutionSafety.runSafely(
                onError = { error("CancellationException must not be swallowed") },
            ) {
                throw CancellationException("cancelled")
            }
        } catch (_: CancellationException) {
            cancellationPropagated = true
        }
        assertTrue(cancellationPropagated)
    }

    @Test
    fun failedDaltonizerApplyDoesNotRecordOriginalState() {
        val tracker = DaltonizerSessionTracker()
        val userColor = DaltonizerState(enabled = true, mode = 12)
        val deepOffGray = DaltonizerState(enabled = true, mode = 0)

        assertFalse(
            tracker.beginGrayscaleSession(
                currentState = userColor,
                appliedState = deepOffGray,
                applySucceeded = false,
            ),
        )
        // Even if the user later enables monochromacy manually, a failed DeepOff apply must not overwrite it.
        assertNull(tracker.resolveRestoreState(currentState = deepOffGray))

        assertTrue(
            tracker.beginGrayscaleSession(
                currentState = userColor,
                appliedState = deepOffGray,
                applySucceeded = true,
            ),
        )
        assertEquals(userColor, tracker.resolveRestoreState(currentState = deepOffGray))
        tracker.clear()
        assertNull(tracker.resolveRestoreState(currentState = deepOffGray))
    }

    @Test
    fun emergencyDialerLaunchFailuresDoNotHideOverlay() {
        assertFalse(LockStabilitySafety.shouldHideOverlayAfterEmergencyDialerLaunch(startActivitySucceeded = false))
        assertTrue(LockStabilitySafety.shouldHideOverlayAfterEmergencyDialerLaunch(startActivitySucceeded = true))
    }
}
