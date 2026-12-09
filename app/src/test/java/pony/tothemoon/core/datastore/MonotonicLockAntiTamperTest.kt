package pony.tothemoon.core.datastore

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MonotonicLockAntiTamperTest {

    @Test
    fun dumbPhoneSurvivesForwardWallClockTamper() {
        val startWall = 1_700_000_000_000L
        val startElapsed = 100_000L
        val duration = 3_600_000L // 1 hour
        val snap = AppSettingsSnapshot(
            dumbPhoneModeEnabled = true,
            dumbPhoneEndAtMillis = startWall + duration,
            dumbPhoneStartWallMs = startWall,
            dumbPhoneStartElapsedMs = startElapsed,
            dumbPhoneDurationMs = duration,
        )

        // User turns on airplane mode and jumps wall clock +7 days forward, while only 5 minutes actually passed
        val tamperedWall = startWall + 7L * 24 * 3_600_000L
        val realElapsed = startElapsed + 5 * 60_000L

        assertTrue(snap.isDumbPhoneActive(nowWallMs = tamperedWall, nowElapsedMs = realElapsed))
        assertEquals(55 * 60_000L, snap.dumbPhoneRemainingMillis(nowWallMs = tamperedWall, nowElapsedMs = realElapsed))
    }

    @Test
    fun blockSettingsLockSurvivesForwardWallClockTamperAndExpiresNormally() {
        val startWall = 1_700_000_000_000L
        val startElapsed = 500_000L
        val duration = 1_800_000L // 30 minutes
        val snap = AppSettingsSnapshot(
            blockSettingsLockedUntilMillis = startWall + duration,
            blockLockStartWallMs = startWall,
            blockLockStartElapsedMs = startElapsed,
            blockLockDurationMs = duration,
        )

        // Wall clock jumped +1 year forward after 10 minutes
        val tamperedWall = startWall + 365L * 24 * 3_600_000L
        val realElapsed = startElapsed + 10 * 60_000L
        assertTrue(snap.isBlockSettingsLocked(nowWallMs = tamperedWall, nowElapsedMs = realElapsed))
        assertEquals(20 * 60_000L, snap.blockSettingsLockRemainingMillis(nowWallMs = tamperedWall, nowElapsedMs = realElapsed))

        // After 31 real minutes, lock expires
        val afterExpiryWall = startWall + 31 * 60_000L
        val afterExpiryElapsed = startElapsed + 31 * 60_000L
        assertFalse(snap.isBlockSettingsLocked(nowWallMs = afterExpiryWall, nowElapsedMs = afterExpiryElapsed))
        assertEquals(0L, snap.blockSettingsLockRemainingMillis(nowWallMs = afterExpiryWall, nowElapsedMs = afterExpiryElapsed))
    }

    @Test
    fun rebootFallsBackToWallClock() {
        val startWall = 1_700_000_000_000L
        val startElapsed = 900_000L
        val duration = 3_600_000L
        val snap = AppSettingsSnapshot(
            blockSettingsLockedUntilMillis = startWall + duration,
            blockLockStartWallMs = startWall,
            blockLockStartElapsedMs = startElapsed,
            blockLockDurationMs = duration,
        )

        // Rebooted: elapsedRealtime reset to 15_000 (< startElapsed), wall clock is 20 minutes after start
        val wallAfterReboot = startWall + 20 * 60_000L
        val elapsedAfterReboot = 15_000L
        assertTrue(snap.isBlockSettingsLocked(nowWallMs = wallAfterReboot, nowElapsedMs = elapsedAfterReboot))
        assertEquals(40 * 60_000L, snap.blockSettingsLockRemainingMillis(nowWallMs = wallAfterReboot, nowElapsedMs = elapsedAfterReboot))
    }
}
