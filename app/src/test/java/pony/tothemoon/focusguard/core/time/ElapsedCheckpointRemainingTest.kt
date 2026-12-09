package pony.tothemoon.focusguard.core.time

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ElapsedCheckpointRemainingTest {

    private companion object {
        const val MINUTE = 60_000L
        const val HOUR = 60 * MINUTE
        const val DAY = 24 * HOUR
        const val START_WALL = 1_750_000_000_000L
        const val CP_ELAPSED = 5 * HOUR
        const val CP_WALL = START_WALL + 30 * MINUTE
    }

    private fun remaining(
        checkpoint: ElapsedCheckpoint?,
        nowWall: Long,
        nowElapsed: Long,
        currentBoot: Int,
        duration: Long = 7 * DAY,
        startBoot: Int = 5,
        trusted: Boolean = true,
    ): Long = BootSession.computeRemainingMillis(
        nowWallMs = nowWall,
        nowElapsedMs = nowElapsed,
        currentBootCount = currentBoot,
        startWallMs = START_WALL,
        startElapsedMs = 4 * HOUR,
        startBootCount = startBoot,
        endWallMs = START_WALL + duration,
        durationMs = duration,
        checkpoint = checkpoint,
        wallClockTrusted = trusted,
    )

    private fun checkpoint(remainingMs: Long, boot: Int = 5) =
        ElapsedCheckpoint(remainingMs, CP_ELAPSED, CP_WALL, boot)

    @Test
    fun sameBootCheckpointCountdownIgnoresForwardAndBackwardWallClock() {
        val cp = checkpoint(HOUR)
        val nowElapsed = CP_ELAPSED + 10 * MINUTE
        assertEquals(50 * MINUTE, remaining(cp, CP_WALL + DAY, nowElapsed, currentBoot = 5))
        assertEquals(50 * MINUTE, remaining(cp, CP_WALL - DAY, nowElapsed, currentBoot = 5))
    }

    @Test
    fun rebootWithForwardClockJumpDoesNotUnlockInstantly() {
        val cp = checkpoint(2 * HOUR)
        val uptime = 2 * MINUTE
        val result = remaining(cp, CP_WALL + 3 * DAY, uptime, currentBoot = 6)
        assertTrue("lock must not vanish instantly", result > 0L)
        assertEquals(BootSession.REBOOT_FLOOR_MS - uptime, result)
    }

    @Test
    fun rebootWithBackwardClockNeverExtendsTheLock() {
        val cp = checkpoint(2 * HOUR)
        val uptime = 10 * MINUTE
        val result = remaining(cp, CP_WALL - HOUR, uptime, currentBoot = 6)
        assertEquals(2 * HOUR - uptime, result)
    }

    @Test
    fun rebootWithPlausibleDowntimeSubtractsRealElapsedTime() {
        val cp = checkpoint(5 * HOUR)
        val result = remaining(cp, CP_WALL + 3 * HOUR, 20 * MINUTE, currentBoot = 6)
        assertEquals(2 * HOUR, result)
    }

    @Test
    fun rebootDowntimeIsCappedSoItCannotDrainALongLock() {
        val cp = checkpoint(7 * DAY)
        val uptime = MINUTE
        val result = remaining(cp, CP_WALL + 5 * DAY, uptime, currentBoot = 6)
        assertEquals(7 * DAY - BootSession.MAX_PLAUSIBLE_DOWNTIME_MS - uptime, result)
    }

    @Test
    fun rebootWithUntrustedWallClockCountsOnlyUptime() {
        val cp = checkpoint(2 * HOUR)
        val uptime = 10 * MINUTE
        val result = remaining(cp, CP_WALL + 3 * HOUR, uptime, currentBoot = 6, trusted = false)
        assertEquals(2 * HOUR - uptime, result)
    }

    @Test
    fun rebootWithoutCheckpointFallsBackToWallClock() {
        val nowWall = START_WALL + 6 * DAY
        val result = remaining(null, nowWall, 25 * MINUTE, currentBoot = 6)
        assertEquals(1 * DAY, result)
    }

    @Test
    fun checkpointNeverMakesLockPermanent() {
        val cp = checkpoint(HOUR)
        assertEquals(0L, remaining(cp, CP_WALL, CP_ELAPSED + HOUR, currentBoot = 5))
        assertEquals(0L, remaining(cp, CP_WALL - DAY, 2 * HOUR, currentBoot = 6))
        assertEquals(0L, remaining(cp, CP_WALL - DAY, HOUR, currentBoot = 6))
    }
}
