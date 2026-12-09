package pony.tothemoon.core.database

/** Pure helpers over saved lock sessions. */
object SessionHistory {
    /** A session that was ended early (emergency unlock) is broken and never counts toward a streak. */
    fun countsTowardStreak(usage: LockUsageEntity): Boolean = !usage.endedEarly

    fun streakEligible(usages: List<LockUsageEntity>): List<LockUsageEntity> =
        usages.filter(::countsTowardStreak)
}
