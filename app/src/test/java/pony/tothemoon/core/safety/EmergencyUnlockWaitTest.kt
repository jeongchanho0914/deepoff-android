package pony.tothemoon.core.safety

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import pony.tothemoon.core.database.LockUsageEntity
import pony.tothemoon.core.database.SessionHistory

class EmergencyUnlockWaitTest {

    private companion object {
        const val SECOND = 1_000L
        const val MINUTE = 60_000L
        const val WALL = 1_750_000_000_000L
        const val ELAPSED = 3_600_000L
        const val BOOT = 7
    }

    // These tests check the wait mechanics with a 30-minute wait; the default length (3 minutes since
    // v18) is checked in EmergencyUnlockGateTest and SettingsV18Test.
    private fun begin(existing: EmergencyWait? = null) =
        EmergencyUnlockPolicy.begin(existing, WALL, ELAPSED, BOOT, durationMs = 30 * MINUTE)

    private fun state(wait: EmergencyWait?, afterMs: Long, wallShiftMs: Long = afterMs, boot: Int = BOOT, elapsedBase: Long = ELAPSED + afterMs) =
        EmergencyUnlockPolicy.stateOf(wait, WALL + wallShiftMs, elapsedBase, boot)

    @Test
    fun holdShorterThanThresholdDoesNotStartWait() {
        assertFalse(EmergencyUnlockPolicy.isHoldComplete(1_199L))
    }

    @Test
    fun holdForThresholdStartsThirtyMinuteWait() {
        assertTrue(EmergencyUnlockPolicy.isHoldComplete(1_200L))
        val wait = begin()
        assertEquals(30 * MINUTE, wait.durationMs)
        assertEquals(EmergencyUnlockState.Waiting(30 * MINUTE), state(wait, 0L))
    }

    @Test
    fun waitCountsDownAndUnlocksOnlyAfterThirtyMinutes() {
        val wait = begin()
        assertEquals(EmergencyUnlockState.Waiting(SECOND), state(wait, 30 * MINUTE - SECOND))
        assertEquals(EmergencyUnlockState.Ready, state(wait, 30 * MINUTE))
    }

    @Test
    fun startingWaitAgainWhileWaitingKeepsOriginalDeadline() {
        val first = begin()
        val again = EmergencyUnlockPolicy.begin(first, WALL + 10 * MINUTE, ELAPSED + 10 * MINUTE, BOOT)
        assertSame(first, again)
        assertEquals(EmergencyUnlockState.Waiting(20 * MINUTE), state(again, 10 * MINUTE))
    }

    @Test
    fun cancelClearsTheWait() {
        assertEquals(EmergencyUnlockState.Idle, EmergencyUnlockPolicy.stateOf(null, WALL, ELAPSED, BOOT))
        assertNull(EmergencyUnlockPolicy.cancel())
    }

    @Test
    fun waitSurvivesRebootWithoutResettingOrSkipping() {
        val wait = begin().withCheckpoint(WALL + 20 * MINUTE, ELAPSED + 20 * MINUTE, BOOT)
        // rebooted: boot 8, 2 minutes of uptime, wall clock jumped 3 days ahead: not an instant unlock.
        val afterReboot = EmergencyUnlockPolicy.stateOf(wait, WALL + 3 * 24 * 60 * MINUTE, 2 * MINUTE, BOOT + 1, wallClockTrusted = true)
        assertTrue(afterReboot is EmergencyUnlockState.Waiting)
        // honest reboot: 5 minutes of uptime, wall clock moved 6 minutes (1 minute downtime)
        val honest = EmergencyUnlockPolicy.stateOf(wait, WALL + 26 * MINUTE, 5 * MINUTE, BOOT + 1, wallClockTrusted = true)
        assertEquals(EmergencyUnlockState.Waiting(4 * MINUTE), honest)
    }

    @Test
    fun waitIsNotAffectedByWallClockChangeInSameBoot() {
        val wait = begin()
        assertEquals(
            EmergencyUnlockState.Waiting(25 * MINUTE),
            state(wait, afterMs = 5 * MINUTE, wallShiftMs = 24 * 60 * MINUTE),
        )
        assertEquals(
            EmergencyUnlockState.Waiting(25 * MINUTE),
            state(wait, afterMs = 5 * MINUTE, wallShiftMs = -24 * 60 * MINUTE),
        )
    }

    @Test
    fun emergencyUnlockIsRecordedAsEndedEarly() {
        val early = LockUsageEntity(startAt = 1L, endAt = 2L, lockTrigger = "IMMEDIATE", endedEarly = true)
        val done = LockUsageEntity(startAt = 3L, endAt = 4L, lockTrigger = "IMMEDIATE")
        assertFalse(SessionHistory.countsTowardStreak(early))
        assertTrue(SessionHistory.countsTowardStreak(done))
        assertEquals(listOf(done), SessionHistory.streakEligible(listOf(early, done)))
    }
}
