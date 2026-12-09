package pony.tothemoon.focusguard.core.time

import kotlinx.serialization.Serializable

/**
 * A saved snapshot of a lock's remaining time, taken on the monotonic clock.
 *
 * It lets the remaining time survive a reboot without trusting the wall clock: after the device
 * restarts, [BootSession.computeRemainingMillis] subtracts only the real time that passed since this
 * snapshot instead of comparing the wall clock with the planned end time.
 */
@Serializable
data class ElapsedCheckpoint(
    val remainingMs: Long,
    val elapsedRealtimeMs: Long,
    val wallMs: Long,
    val bootCount: Int,
)
