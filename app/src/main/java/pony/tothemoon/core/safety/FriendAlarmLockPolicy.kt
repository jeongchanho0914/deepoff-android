package pony.tothemoon.core.safety

/**
 * How the lock engine treats DeepOff's own friend-alarm ring screen. A friend alarm is a real alarm: like calls and
 * the clock app it must never be covered by the lock overlay, sent home or force-stopped.
 */
object FriendAlarmLockPolicy {
    /** Matches the activity in AndroidManifest.xml (FriendAlarmLockPolicyTest checks the manifest and the source). */
    const val RING_ACTIVITY_CLASS = "pony.tothemoon.core.friendalarm.FriendAlarmRingActivity"

    /** If the user never answers, the lock overlay is restored after this long so a lock cannot stay open. */
    const val RING_SAFETY_TIMEOUT_MS = 10L * 60 * 1000

    /** The lock overlay steps aside for a ring only when a DeepOff lock is on screen. */
    fun shouldStepAsideForRing(lockOverlayActive: Boolean): Boolean = lockOverlayActive

    /** Once the ring ends the overlay is back (the lock carries on); nothing to do when no lock was active. */
    fun shouldRestoreAfterRing(lockOverlayActive: Boolean): Boolean = lockOverlayActive

    /**
     * The ring screen may only hide the lock while it is in front. The moment it loses focus (HOME, back, recents,
     * another app, screen off) the overlay must be back, otherwise the launcher stays uncovered. Rotation is not leaving.
     */
    data class LeaveDecision(val snoozeUnanswered: Boolean, val endRingAndRestoreLock: Boolean)

    fun onLeaveRingScreen(unansweredCount: Int, changingConfigurations: Boolean): LeaveDecision =
        if (changingConfigurations) LeaveDecision(false, false)
        else LeaveDecision(snoozeUnanswered = unansweredCount > 0, endRingAndRestoreLock = true)

    fun shouldRestoreOnTimeout(nowMs: Long, steppedAsideAtMs: Long): Boolean =
        nowMs - steppedAsideAtMs >= RING_SAFETY_TIMEOUT_MS

    /** The engine never force-stops DeepOff itself (that would kill the ring screen and the lock). */
    fun isOwnPackage(packageName: String, ownPackage: String): Boolean = packageName == ownPackage
}
