package pony.tothemoon.core.alarm

/** Lock kinds ordered by strength: a phone lock beats a dumb-phone lock, which beats an app lock. */
enum class LockStrength { NONE, APP_LOCK, DUMB_PHONE, PHONE_LOCK }

/**
 * The lock that is active right now, as seen by a reservation that wants to start.
 * [indefinite] is true for a dumb-phone lock without an end time.
 */
data class ActiveLockState(
    val strength: LockStrength,
    val remainingMs: Long,
    val indefinite: Boolean = false,
) {
    companion object {
        val NONE = ActiveLockState(LockStrength.NONE, 0L)
    }
}

/** Pure rules for starting a reservation while another lock may already be active. */
object ReservationPriority {

    /**
     * Whether a reservation of [incoming] strength that would run for [incomingRemainingMs] may start.
     *
     * - An indefinite active lock is never replaced.
     * - A weaker lock never replaces a stronger one (no downgrade).
     * - A stronger lock replaces a finite one; the same strength only replaces it when it lasts longer.
     */
    fun shouldActivate(
        active: ActiveLockState,
        incoming: LockStrength,
        incomingRemainingMs: Long,
    ): Boolean {
        if (incoming == LockStrength.NONE || incomingRemainingMs <= 0L) return false
        if (active.strength == LockStrength.NONE) return true
        if (active.indefinite) return false
        return incoming > active.strength ||
            (incoming == active.strength && incomingRemainingMs > active.remainingMs)
    }

    /** Merges a timer lock and a dumb-phone lock that are active at the same time. */
    fun combine(a: ActiveLockState, b: ActiveLockState): ActiveLockState {
        val primary = when {
            a.strength > b.strength -> a
            b.strength > a.strength -> b
            else -> if (a.remainingMs >= b.remainingMs) a else b
        }
        return primary.copy(indefinite = a.indefinite || b.indefinite)
    }

    /**
     * Remaining lock time for a reservation whose alarm fired at [nowMs]. A late alarm (Doze) ends at
     * the scheduled end, `scheduledStartMs + durationMs`, not [durationMs] from now. Without a
     * scheduled start, or when it lies in the future, the full duration is used.
     */
    fun remainingFromScheduledStart(scheduledStartMs: Long?, durationMs: Long, nowMs: Long): Long {
        if (durationMs <= 0L) return 0L
        if (scheduledStartMs == null) return durationMs
        val late = (nowMs - scheduledStartMs).coerceAtLeast(0L)
        return (durationMs - late).coerceIn(0L, durationMs)
    }
}

/** Maps the stored lock state and a reservation's settings onto [ReservationPriority] inputs. */
object ReservationLockMapping {

    /** The strongest lock now active, merging the timer lock and the dumb-phone lock. */
    fun activeState(
        timer: pony.tothemoon.core.model.TimerInfo?,
        settings: pony.tothemoon.core.datastore.AppSettingsSnapshot,
    ): ActiveLockState {
        val timerState = timer?.takeIf { it.isActive() }?.let {
            ActiveLockState(
                strength = if (it.lockType == pony.tothemoon.core.model.LockType.PHONE_LOCK) {
                    LockStrength.PHONE_LOCK
                } else {
                    LockStrength.APP_LOCK
                },
                remainingMs = it.remainingMillis(),
            )
        } ?: ActiveLockState.NONE
        val dumbState = if (settings.isDumbPhoneActive()) {
            ActiveLockState(
                strength = LockStrength.DUMB_PHONE,
                remainingMs = settings.dumbPhoneRemainingMillis(),
                indefinite = settings.dumbPhoneEndAtMillis <= 0L,
            )
        } else {
            ActiveLockState.NONE
        }
        return ReservationPriority.combine(timerState, dumbState)
    }

    fun strengthOf(isDumbPhone: Boolean, isPomodoro: Boolean, hasBlockedApps: Boolean): LockStrength = when {
        isDumbPhone -> LockStrength.DUMB_PHONE
        isPomodoro -> LockStrength.PHONE_LOCK
        !hasBlockedApps -> LockStrength.PHONE_LOCK
        else -> LockStrength.APP_LOCK
    }
}
