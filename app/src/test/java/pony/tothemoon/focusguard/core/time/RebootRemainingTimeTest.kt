package pony.tothemoon.focusguard.core.time

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import pony.tothemoon.core.datastore.AppSettingsSnapshot
import pony.tothemoon.core.model.TimerInfo

class RebootRemainingTimeTest {

    private companion object {
        const val ONE_MINUTE_MS = 60_000L
        const val ONE_HOUR_MS = 60 * ONE_MINUTE_MS
        const val ONE_DAY_MS = 24 * ONE_HOUR_MS
        const val SEVEN_DAYS_MS = 7 * ONE_DAY_MS
    }

    @Test
    fun sameBoot_monotonicCountdownResistsForwardAndBackwardWallClockTampering() {
        val startWall = 1_750_000_000_000L
        val startElapsed = 2_000_000L
        val duration = SEVEN_DAYS_MS
        val endWall = startWall + duration
        val bootCount = 10

        // 15 minutes have actually elapsed on monotonic clock
        val nowElapsed = startElapsed + 15 * ONE_MINUTE_MS

        // Forward tamper (+30 days)
        val forwardRemaining = BootSession.computeRemainingMillis(
            nowWallMs = startWall + 30 * ONE_DAY_MS,
            nowElapsedMs = nowElapsed,
            currentBootCount = bootCount,
            startWallMs = startWall,
            startElapsedMs = startElapsed,
            startBootCount = bootCount,
            endWallMs = endWall,
            durationMs = duration,
        )
        assertEquals(duration - 15 * ONE_MINUTE_MS, forwardRemaining)

        // Backward tamper (-30 days)
        val backwardRemaining = BootSession.computeRemainingMillis(
            nowWallMs = startWall - 30 * ONE_DAY_MS,
            nowElapsedMs = nowElapsed,
            currentBootCount = bootCount,
            startWallMs = startWall,
            startElapsedMs = startElapsed,
            startBootCount = bootCount,
            endWallMs = endWall,
            durationMs = duration,
        )
        assertEquals(duration - 15 * ONE_MINUTE_MS, backwardRemaining)
    }

    @Test
    fun afterReboot_whenPostRebootUptimeExceedsStartElapsed_doesNotResetSevenDayLock() {
        val startWall = 1_750_000_000_000L
        val startElapsed = 30 * ONE_MINUTE_MS // Started 30 minutes after boot #10
        val duration = SEVEN_DAYS_MS
        val endWall = startWall + duration

        // 2 real days have passed and device rebooted to boot #11.
        // Post-reboot uptime is now 35 minutes (>= startElapsed = 30 minutes!).
        // Old bug: nowElapsed - startElapsed = 5 min -> reset remaining to ~6d 23h 55m (almost 7 days!).
        val nowWallAfter2Days = startWall + 2 * ONE_DAY_MS
        val nowElapsedAfterReboot = 35 * ONE_MINUTE_MS

        val remaining = BootSession.computeRemainingMillis(
            nowWallMs = nowWallAfter2Days,
            nowElapsedMs = nowElapsedAfterReboot,
            currentBootCount = 11,
            startWallMs = startWall,
            startElapsedMs = startElapsed,
            startBootCount = 10,
            endWallMs = endWall,
            durationMs = duration,
        )
        assertEquals(5 * ONE_DAY_MS, remaining)

        // Verify AppSettingsSnapshot.blockSettingsLockRemainingMillis & dumbPhoneRemainingMillis
        val snap = AppSettingsSnapshot(
            dumbPhoneModeEnabled = true,
            dumbPhoneEndAtMillis = endWall,
            dumbPhoneStartWallMs = startWall,
            dumbPhoneStartElapsedMs = startElapsed,
            dumbPhoneDurationMs = duration,
            dumbPhoneBootCount = 10,
            blockSettingsLockedUntilMillis = endWall,
            blockLockStartWallMs = startWall,
            blockLockStartElapsedMs = startElapsed,
            blockLockDurationMs = duration,
            blockLockBootCount = 10,
        )
        assertEquals(
            5 * ONE_DAY_MS,
            snap.blockSettingsLockRemainingMillis(
                nowWallMs = nowWallAfter2Days,
                nowElapsedMs = nowElapsedAfterReboot,
                currentBootCount = 11,
            ),
        )
        assertEquals(
            5 * ONE_DAY_MS,
            snap.dumbPhoneRemainingMillis(
                nowWallMs = nowWallAfter2Days,
                nowElapsedMs = nowElapsedAfterReboot,
                currentBootCount = 11,
            ),
        )

        // Verify TimerInfo.remainingMillis
        val timer = TimerInfo(
            hours = 7 * 24,
            startWallTimeMs = startWall,
            startElapsedRealtimeMs = startElapsed,
            durationMs = duration,
            startBootCount = 10,
        )
        assertEquals(
            5 * ONE_DAY_MS,
            timer.remainingMillis(
                nowWallMs = nowWallAfter2Days,
                nowElapsedMs = nowElapsedAfterReboot,
                currentBootCount = 11,
            ),
        )
    }

    @Test
    fun afterReboot_expiredLockReturnsZeroEvenWhenUptimeMatchesStartElapsed() {
        val startWall = 1_750_000_000_000L
        val startElapsed = 10 * ONE_MINUTE_MS
        val duration = SEVEN_DAYS_MS
        val endWall = startWall + duration

        // 8 days later, rebooted to boot #15, uptime is 12 minutes (>= startElapsed)
        val nowWallExpired = startWall + 8 * ONE_DAY_MS
        val nowElapsedAfterReboot = 12 * ONE_MINUTE_MS

        val remaining = BootSession.computeRemainingMillis(
            nowWallMs = nowWallExpired,
            nowElapsedMs = nowElapsedAfterReboot,
            currentBootCount = 15,
            startWallMs = startWall,
            startElapsedMs = startElapsed,
            startBootCount = 14,
            endWallMs = endWall,
            durationMs = duration,
        )
        assertEquals(0L, remaining)

        val snap = AppSettingsSnapshot(
            dumbPhoneModeEnabled = true,
            dumbPhoneEndAtMillis = endWall,
            dumbPhoneStartWallMs = startWall,
            dumbPhoneStartElapsedMs = startElapsed,
            dumbPhoneDurationMs = duration,
            dumbPhoneBootCount = 14,
            blockSettingsLockedUntilMillis = endWall,
            blockLockStartWallMs = startWall,
            blockLockStartElapsedMs = startElapsed,
            blockLockDurationMs = duration,
            blockLockBootCount = 14,
        )
        assertFalse(snap.isBlockSettingsLocked(nowWallExpired, nowElapsedAfterReboot, currentBootCount = 15))
        assertFalse(snap.isDumbPhoneActive(nowWallExpired, nowElapsedAfterReboot, currentBootCount = 15))

        val timer = TimerInfo(
            hours = 7 * 24,
            startWallTimeMs = startWall,
            startElapsedRealtimeMs = startElapsed,
            durationMs = duration,
            startBootCount = 14,
        )
        assertFalse(timer.isActive(nowWallExpired, nowElapsedAfterReboot, currentBootCount = 15))
        assertEquals(0L, timer.remainingMillis(nowWallExpired, nowElapsedAfterReboot, currentBootCount = 15))
    }

    @Test
    fun legacyRecordWithoutBootCount_onBootCountAwareDevice_usesWallClockSafely() {
        val startWall = 1_750_000_000_000L
        val startElapsed = 20 * ONE_MINUTE_MS
        val duration = SEVEN_DAYS_MS
        val endWall = startWall + duration

        // Legacy record (startBootCount = -1) on device with currentBootCount = 42,
        // 6 days elapsed, uptime is 25 minutes (>= startElapsed)
        val remaining = BootSession.computeRemainingMillis(
            nowWallMs = startWall + 6 * ONE_DAY_MS,
            nowElapsedMs = 25 * ONE_MINUTE_MS,
            currentBootCount = 42,
            startWallMs = startWall,
            startElapsedMs = startElapsed,
            startBootCount = -1,
            endWallMs = endWall,
            durationMs = duration,
        )
        assertEquals(1 * ONE_DAY_MS, remaining)
        assertTrue(remaining > 0L)
    }
}
