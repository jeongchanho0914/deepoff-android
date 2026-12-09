package pony.tothemoon.core.alarm

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ReservationPriorityTest {

    private companion object {
        const val MINUTE = 60_000L
        const val HOUR = 60 * MINUTE
        const val SCHEDULED = 1_750_000_000_000L
    }

    private fun active(strength: LockStrength, remainingMs: Long, indefinite: Boolean = false) =
        ActiveLockState(strength, remainingMs, indefinite)

    @Test
    fun lateAlarmEndsAtScheduledEndInsteadOfFullDuration() {
        assertEquals(
            40 * MINUTE,
            ReservationPriority.remainingFromScheduledStart(SCHEDULED, HOUR, SCHEDULED + 20 * MINUTE),
        )
    }

    @Test
    fun lateAlarmPastScheduledEndDoesNotStartLock() {
        assertEquals(
            0L,
            ReservationPriority.remainingFromScheduledStart(SCHEDULED, HOUR, SCHEDULED + 90 * MINUTE),
        )
    }

    @Test
    fun alarmWithoutScheduledStartUsesFullDuration() {
        assertEquals(HOUR, ReservationPriority.remainingFromScheduledStart(null, HOUR, SCHEDULED))
    }

    @Test
    fun scheduledStartInTheFutureIsNotShortenedOrExtended() {
        assertEquals(
            HOUR,
            ReservationPriority.remainingFromScheduledStart(SCHEDULED + 5 * HOUR, HOUR, SCHEDULED),
        )
    }

    @Test
    fun shortReservationDoesNotOverwriteIndefiniteDumbPhone() {
        val current = active(LockStrength.DUMB_PHONE, 0L, indefinite = true)
        assertFalse(ReservationPriority.shouldActivate(current, LockStrength.DUMB_PHONE, 10 * MINUTE))
    }

    @Test
    fun shortPhoneLockReservationDoesNotOverrideIndefiniteDumbPhone() {
        val current = active(LockStrength.DUMB_PHONE, 0L, indefinite = true)
        assertFalse(ReservationPriority.shouldActivate(current, LockStrength.PHONE_LOCK, 10 * MINUTE))
    }

    @Test
    fun indefiniteDumbPhoneBlocksEvenWhenFiniteTimerIsActive() {
        val combined = ReservationPriority.combine(
            active(LockStrength.PHONE_LOCK, 20 * MINUTE),
            active(LockStrength.DUMB_PHONE, 0L, indefinite = true),
        )
        assertTrue(combined.indefinite)
        assertFalse(ReservationPriority.shouldActivate(combined, LockStrength.PHONE_LOCK, 5 * HOUR))
    }

    @Test
    fun longerSameStrengthReservationExtendsActiveLock() {
        val current = active(LockStrength.DUMB_PHONE, 30 * MINUTE)
        assertTrue(ReservationPriority.shouldActivate(current, LockStrength.DUMB_PHONE, 2 * HOUR))
    }

    @Test
    fun shorterSameStrengthReservationDoesNotShortenActiveLock() {
        val current = active(LockStrength.APP_LOCK, 2 * HOUR)
        assertFalse(ReservationPriority.shouldActivate(current, LockStrength.APP_LOCK, 30 * MINUTE))
    }

    @Test
    fun strongerFiniteReservationUpgradesFiniteLock() {
        val current = active(LockStrength.APP_LOCK, 2 * HOUR)
        assertTrue(ReservationPriority.shouldActivate(current, LockStrength.PHONE_LOCK, 10 * MINUTE))
    }

    @Test
    fun weakerReservationNeverDowngradesActiveLock() {
        val current = active(LockStrength.PHONE_LOCK, 10 * MINUTE)
        assertFalse(ReservationPriority.shouldActivate(current, LockStrength.APP_LOCK, 5 * HOUR))
    }

    @Test
    fun reservationStartsWhenNothingIsActive() {
        assertTrue(ReservationPriority.shouldActivate(ActiveLockState.NONE, LockStrength.APP_LOCK, MINUTE))
    }

    @Test
    fun reservationStrengthFollowsLockKind() {
        assertEquals(LockStrength.DUMB_PHONE, ReservationLockMapping.strengthOf(true, false, false))
        assertEquals(LockStrength.PHONE_LOCK, ReservationLockMapping.strengthOf(false, true, true))
        assertEquals(LockStrength.PHONE_LOCK, ReservationLockMapping.strengthOf(false, false, false))
        assertEquals(LockStrength.APP_LOCK, ReservationLockMapping.strengthOf(false, false, true))
    }
}
