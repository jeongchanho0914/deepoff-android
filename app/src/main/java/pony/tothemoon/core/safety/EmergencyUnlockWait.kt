package pony.tothemoon.core.safety

import kotlinx.serialization.Serializable
import pony.tothemoon.focusguard.core.time.BootSession
import pony.tothemoon.focusguard.core.time.ElapsedCheckpoint

/**
 * A running emergency-unlock wait. It is saved with the active lock, so it survives a reboot: its
 * remaining time uses the same monotonic checkpoint math as the lock itself.
 */
@Serializable
data class EmergencyWait(
    val durationMs: Long,
    val startWallMs: Long,
    val startElapsedMs: Long,
    val startBootCount: Int,
    val checkpoint: ElapsedCheckpoint? = null,
) {
    fun remainingMillis(
        nowWallMs: Long,
        nowElapsedMs: Long,
        currentBootCount: Int,
        wallClockTrusted: Boolean = BootSession.wallClockTrusted,
    ): Long = BootSession.computeRemainingMillis(
        nowWallMs = nowWallMs,
        nowElapsedMs = nowElapsedMs,
        currentBootCount = currentBootCount,
        startWallMs = startWallMs,
        startElapsedMs = startElapsedMs,
        startBootCount = startBootCount,
        endWallMs = startWallMs + durationMs,
        durationMs = durationMs,
        checkpoint = checkpoint,
        wallClockTrusted = wallClockTrusted,
    )

    /** A copy whose checkpoint records the remaining wait as of now (same boot only). */
    fun withCheckpoint(nowWallMs: Long, nowElapsedMs: Long, currentBootCount: Int): EmergencyWait {
        val remaining = remainingMillis(nowWallMs, nowElapsedMs, currentBootCount)
        return copy(checkpoint = ElapsedCheckpoint(remaining, nowElapsedMs, nowWallMs, currentBootCount))
    }
}

sealed interface EmergencyUnlockState {
    data object Idle : EmergencyUnlockState
    data class Waiting(val remainingMs: Long) : EmergencyUnlockState
    data object Ready : EmergencyUnlockState
}

/** Press and hold for [HOLD_MS], wait [WAIT_MS] (or the user's setting), then the lock can be ended early (and counts as broken). */
object EmergencyUnlockPolicy {
    const val HOLD_MS = 1_200L
    const val WAIT_MS = EmergencyUnlockSettings.DEFAULT_WAIT_MINUTES * 60_000L

    fun isHoldComplete(heldMs: Long): Boolean = heldMs >= HOLD_MS

    /** Starts the wait, or keeps the running one so holding again never restarts the clock. */
    fun begin(
        existing: EmergencyWait?,
        nowWallMs: Long,
        nowElapsedMs: Long,
        currentBootCount: Int,
        durationMs: Long = WAIT_MS,
    ): EmergencyWait = existing ?: EmergencyWait(
        durationMs = durationMs,
        startWallMs = nowWallMs,
        startElapsedMs = nowElapsedMs,
        startBootCount = currentBootCount,
    )

    fun cancel(): EmergencyWait? = null

    fun stateOf(
        wait: EmergencyWait?,
        nowWallMs: Long,
        nowElapsedMs: Long,
        currentBootCount: Int,
        wallClockTrusted: Boolean = BootSession.wallClockTrusted,
    ): EmergencyUnlockState {
        if (wait == null) return EmergencyUnlockState.Idle
        val remaining = wait.remainingMillis(nowWallMs, nowElapsedMs, currentBootCount, wallClockTrusted)
        return if (remaining > 0L) EmergencyUnlockState.Waiting(remaining) else EmergencyUnlockState.Ready
    }
}
