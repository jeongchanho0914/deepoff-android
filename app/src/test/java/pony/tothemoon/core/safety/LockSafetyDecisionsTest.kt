package pony.tothemoon.core.safety

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import pony.tothemoon.core.alarm.ReservationAlarmSafety
import pony.tothemoon.core.model.LockType

class LockSafetyDecisionsTest {

    @Test
    fun screenOffSkipsAccessibilityEventsAndAppBringingToFront() {
        assertFalse(LockSafetyDecisions.shouldProcessAccessibilityEvent(isInteractive = false))
        assertTrue(LockSafetyDecisions.shouldProcessAccessibilityEvent(isInteractive = true))
        assertFalse(LockSafetyDecisions.shouldBringAppToFront(isInteractive = false))
        assertTrue(LockSafetyDecisions.shouldBringAppToFront(isInteractive = true))
    }

    @Test
    fun powerMenuEventsPassThroughInsteadOfBeingDismissed() {
        val isPowerMenu = LockSafetyDecisions.isPowerMenuEvent(
            packageName = "com.samsung.android.globalactions",
            className = "GlobalActionsDialog",
            visibleText = emptyList(),
        )
        assertTrue(isPowerMenu)
        assertTrue(LockSafetyDecisions.shouldPassThroughPowerMenu(isPowerMenu))
    }

    @Test
    fun keyguardRequiresVisibleAuthenticationNodes() {
        assertFalse(
            LockSafetyDecisions.hasVisibleKeyguardAuthentication(
                visibleNodeClassNames = emptyList(),
            ),
        )
        assertTrue(
            LockSafetyDecisions.hasVisibleKeyguardAuthentication(
                visibleNodeClassNames = listOf("com.android.systemui.KeyguardPasswordView"),
            ),
        )
        assertFalse(
            LockSafetyDecisions.shouldExemptKeyguardEvent(
                packageName = "com.android.systemui",
                visibleNodeClassNames = emptyList(),
            ),
        )
        assertTrue(
            LockSafetyDecisions.shouldExemptKeyguardEvent(
                packageName = "com.android.systemui",
                visibleNodeClassNames = listOf("com.android.systemui.KeyguardPasswordView"),
            ),
        )
    }

    @Test
    fun visibleQuickSettingsAreNotMistakenForKeyguard() {
        val visibleClasses = listOf("com.android.systemui.qs.QuickSettingsPanel")
        assertTrue(LockSafetyDecisions.hasVisibleQuickSettings(visibleClasses))
        assertFalse(LockSafetyDecisions.hasVisibleKeyguardAuthentication(visibleClasses))
        assertFalse(
            LockSafetyDecisions.shouldExemptKeyguardEvent(
                packageName = "com.android.systemui",
                visibleNodeClassNames = visibleClasses,
            ),
        )
    }

    @Test
    fun keyguardAndAodPackagesAreNeverForceStopped() {
        val packages = SystemPackageSnapshot()
        listOf(
            "com.samsung.android.app.aodservice",
            "com.samsung.android.dynamiclock",
            "com.android.dreams.basic",
            "com.samsung.android.globalactions",
            "com.samsung.android.sidekey",
            "android",
        ).forEach { packageName ->
            assertFalse(
                packageName,
                LockSafetyDecisions.shouldForceStopPackage(packageName, packages),
            )
        }
    }

    @Test
    fun callAndAlarmPackagesAreAlwaysAllowedWithoutCallState() {
        val packages = SystemPackageSnapshot()
        listOf(
            "com.android.server.telecom",
            "com.samsung.android.incallui",
            "com.google.android.dialer",
            "com.sec.android.app.clockpackage",
            "com.google.android.deskclock",
        ).forEach { packageName ->
            assertTrue(
                packageName,
                LockSafetyDecisions.isAlwaysAllowedPackage(packageName, packages),
            )
        }
    }

    @Test
    fun dynamicDefaultDialerAlarmLauncherAndImeAreProtected() {
        val packages = SystemPackageSnapshot(
            defaultDialerPackage = "org.example.dialer",
            homeLauncherPackage = "org.example.home",
            currentImePackage = "org.example.keyboard",
            alarmPackages = setOf("org.example.clock"),
        )
        listOf(
            "org.example.dialer",
            "org.example.home",
            "org.example.keyboard",
            "org.example.clock",
            "com.google.android.gms",
        ).forEach { packageName ->
            assertFalse(
                packageName,
                LockSafetyDecisions.shouldForceStopPackage(packageName, packages),
            )
        }
        assertTrue(LockSafetyDecisions.isAlwaysAllowedPackage("org.example.dialer", packages))
        assertTrue(LockSafetyDecisions.isAlwaysAllowedPackage("org.example.clock", packages))
    }

    @Test
    fun forceStopCooldownIsAtLeastTwoSeconds() {
        assertFalse(LockSafetyDecisions.forceStopCooldownElapsed(lastStopAtMs = 10_000L, nowMs = 11_999L))
        assertTrue(LockSafetyDecisions.forceStopCooldownElapsed(lastStopAtMs = 10_000L, nowMs = 12_000L))
    }

    @Test
    fun appLockPollingPausesWhenScreenOffAndBacksOffWithoutShizuku() {
        assertEquals(
            1_000L,
            LockSafetyDecisions.appLockPollingIntervalMs(
                isInteractive = false,
                shizukuReady = true,
                accessibilityRunning = false,
            ),
        )
        assertTrue(
            LockSafetyDecisions.appLockPollingIntervalMs(
                isInteractive = true,
                shizukuReady = false,
                accessibilityRunning = false,
            ) >= 5_000L,
        )
    }

    @Test
    fun overlayPollingPausesWhenScreenOff() {
        assertEquals(1_000L, LockSafetyDecisions.overlayPollingIntervalMs(isInteractive = false))
        assertEquals(1_000L, LockSafetyDecisions.overlayPollingIntervalMs(isInteractive = true))
        assertFalse(LockSafetyDecisions.shouldUpdateOverlay(isInteractive = false))
        assertTrue(LockSafetyDecisions.shouldUpdateOverlay(isInteractive = true))
    }

    @Test
    fun displayRelayoutRequiresDefaultOnDisplayAndChangedGeometry() {
        val original = DisplayGeometry(rotation = 0, width = 1080, height = 2400)
        assertFalse(
            LockSafetyDecisions.shouldRelayoutDisplay(
                isDefaultDisplay = false,
                isDisplayOn = true,
                previous = original,
                current = original.copy(rotation = 1),
            ),
        )
        assertFalse(
            LockSafetyDecisions.shouldRelayoutDisplay(
                isDefaultDisplay = true,
                isDisplayOn = false,
                previous = original,
                current = original.copy(rotation = 1),
            ),
        )
        assertFalse(
            LockSafetyDecisions.shouldRelayoutDisplay(
                isDefaultDisplay = true,
                isDisplayOn = true,
                previous = original,
                current = original,
            ),
        )
        assertTrue(
            LockSafetyDecisions.shouldRelayoutDisplay(
                isDefaultDisplay = true,
                isDisplayOn = true,
                previous = original,
                current = original.copy(rotation = 1),
            ),
        )
    }

    @Test
    fun phoneLockIsNotPersistedWithoutOverlayPermission() {
        assertFalse(LockSafetyDecisions.shouldPersistPhoneLock(hasOverlayPermission = false))
        assertTrue(LockSafetyDecisions.shouldPersistPhoneLock(hasOverlayPermission = true))
    }

    @Test
    fun restartedAppLockOnlyCompletesAppLockTimers() {
        assertFalse(LockSafetyDecisions.shouldHandleAppLockTimer(LockType.PHONE_LOCK))
        assertFalse(LockSafetyDecisions.shouldHandleAppLockTimer(null))
        assertTrue(LockSafetyDecisions.shouldHandleAppLockTimer(LockType.APP_LOCK))
    }

    @Test
    fun foregroundServiceStartFailureIsHandled() {
        assertFalse(ForegroundServiceStartSafety.startSafely { throw IllegalStateException("background start denied") })
        assertTrue(ForegroundServiceStartSafety.startSafely { Unit })
    }

    @Test
    fun repeatingReservationIsRescheduledWhenLockStartFails() = runBlocking {
        var rescheduled = 0
        var failed = 0
        ReservationAlarmSafety.runWithReschedule(
            isOneTime = false,
            action = { throw IllegalStateException("foreground service start denied") },
            disableOneTime = { error("repeating reservations are not disabled") },
            reschedule = { rescheduled++ },
            onFailure = { failed++ },
        )
        assertEquals(1, failed)
        assertEquals(1, rescheduled)
    }

    @Test
    fun directBootDefersCredentialStorageUntilUserUnlocks() {
        assertFalse(LockSafetyDecisions.shouldRunCredentialStorageWork(isUserUnlocked = false))
        assertTrue(LockSafetyDecisions.shouldRunCredentialStorageWork(isUserUnlocked = true))
    }

    @Test
    fun phoneStatePermissionIsRequestedOnlyWhenMissing() {
        assertTrue(LockSafetyDecisions.shouldRequestReadPhoneState(isPermissionGranted = false))
        assertFalse(LockSafetyDecisions.shouldRequestReadPhoneState(isPermissionGranted = true))
    }

    @Test
    fun reservationReminderUsesNotificationWithoutStartingActivity() {
        assertEquals(ReminderDelivery.NOTIFICATION, LockSafetyDecisions.reminderDelivery())
    }

    @Test
    fun pomodoroBreakRestartUsesNonBlockingBanner() {
        assertEquals(
            OverlayPresentation.BREAK_BANNER,
            LockSafetyDecisions.overlayPresentation(isPomodoroBreak = true),
        )
        assertEquals(
            OverlayPresentation.FULL_LOCK,
            LockSafetyDecisions.overlayPresentation(isPomodoroBreak = false),
        )
    }

    @Test
    fun overlayViewIsPublishedOnlyAfterAddSucceeds() {
        assertFalse(LockSafetyDecisions.shouldPublishOverlayView(addViewSucceeded = false))
        assertTrue(LockSafetyDecisions.shouldRetryOverlay(addViewSucceeded = false))
        assertTrue(LockSafetyDecisions.shouldPublishOverlayView(addViewSucceeded = true))
        assertFalse(LockSafetyDecisions.shouldRetryOverlay(addViewSucceeded = true))
    }

    @Test
    fun failedAppLaunchDoesNotPublishForegroundPackage() {
        assertFalse(LockSafetyDecisions.shouldPublishForegroundPackage(startActivitySucceeded = false))
        assertTrue(LockSafetyDecisions.shouldPublishForegroundPackage(startActivitySucceeded = true))
    }

    @Test
    fun userColorCorrectionIsRestoredOnlyAfterDeepOffChangesIt() {
        val userColor = DaltonizerState(enabled = true, mode = 12)
        val deepOffColor = DaltonizerState(enabled = true, mode = 0)
        assertTrue(
            LockSafetyDecisions.shouldRestoreDaltonizer(
                original = userColor,
                current = deepOffColor,
                appliedByDeepOff = deepOffColor,
            ),
        )
        assertFalse(
            LockSafetyDecisions.shouldRestoreDaltonizer(
                original = deepOffColor,
                current = deepOffColor,
                appliedByDeepOff = deepOffColor,
            ),
        )
        assertFalse(
            LockSafetyDecisions.shouldRestoreDaltonizer(
                original = userColor,
                current = DaltonizerState(enabled = false, mode = 12),
                appliedByDeepOff = deepOffColor,
            ),
        )
    }
}
