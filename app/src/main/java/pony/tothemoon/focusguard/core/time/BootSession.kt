package pony.tothemoon.focusguard.core.time

import android.content.Context
import android.provider.Settings

/**
 * Tracks the Android boot session counter ([Settings.Global.BOOT_COUNT]) so monotonic
 * `SystemClock.elapsedRealtime()` anchors are ONLY trusted within the same boot session.
 *
 * Across a device reboot, `elapsedRealtime()` resets to 0. Without checking `BOOT_COUNT`,
 * once post-reboot uptime reaches `startElapsedMs`, `nowElapsedMs - startElapsedMs` drops
 * back near 0 and resets multi-day locks (e.g., 7-day block-settings lock) back to full duration.
 */
object BootSession {

    /** Longest device-off time that the wall clock is allowed to remove from a lock after a reboot. */
    const val MAX_PLAUSIBLE_DOWNTIME_MS = 12L * 60L * 60L * 1000L

    /**
     * After a reboot, a wall-clock jump may remove time from a lock, but never all of it at once:
     * this much of the real remaining time stays, counting down with uptime.
     */
    const val REBOOT_FLOOR_MS = 5L * 60L * 1000L

    @Volatile
    var currentBootCount: Int = -1
        private set

    /**
     * True when the wall clock is network-provided ([Settings.Global.AUTO_TIME] on), so the time the
     * device was off can be counted after a reboot. With manual time only uptime is counted.
     */
    @Volatile
    var wallClockTrusted: Boolean = false
        private set

    fun init(context: Context): Int {
        val bootCount = runCatching {
            Settings.Global.getInt(context.contentResolver, Settings.Global.BOOT_COUNT, -1)
        }.getOrDefault(-1)
        currentBootCount = bootCount
        wallClockTrusted = runCatching {
            Settings.Global.getInt(context.contentResolver, Settings.Global.AUTO_TIME, 0) == 1
        }.getOrDefault(false)
        return bootCount
    }

    /**
     * Pure, unit-testable remaining time calculation.
     *
     * - When both [startBootCount] and [currentBootCount] are known (`>= 0`):
     *   - Same boot (`startBootCount == currentBootCount`) with a valid monotonic anchor
     *     (`startElapsedMs > 0L && nowElapsedMs >= startElapsedMs`):
     *     computes `(durationMs - (nowElapsedMs - startElapsedMs)).coerceIn(0L, durationMs)`.
     *     Immune to both forward AND backward wall-clock tampering.
     *   - Different boot (`startBootCount != currentBootCount`):
     *     NEVER uses `elapsedRealtime`; computes `(endWallMs - nowWallMs).coerceIn(0L, durationMs)`.
     * - When [startBootCount] is unknown (`< 0`, legacy record) on a boot-count-aware device
     *   ([currentBootCount] `>= 0`):
     *   falls back safely to wall clock `(endWallMs - nowWallMs).coerceIn(0L, durationMs)` so
     *   legacy locks cannot get reset after a reboot.
     * - When both boot counts are `< 0` (e.g., unit tests without [init] or devices without
     *   `BOOT_COUNT`): uses monotonic clock if `startElapsedMs > 0L && nowElapsedMs >= startElapsedMs`,
     *   otherwise falls back to wall clock.
     * - With a valid [checkpoint] (saved on the monotonic clock while the lock was running):
     *   - same boot: `checkpoint.remainingMs - (nowElapsedMs - checkpoint.elapsedRealtimeMs)`;
     *     the wall clock is never read.
     *   - after a reboot: only real elapsed time is subtracted. Uptime since boot always counts. The
     *     wall-clock delta since the checkpoint counts for the time the device was off only when
     *     [wallClockTrusted], never when the clock went backwards, and at most
     *     [MAX_PLAUSIBLE_DOWNTIME_MS]. A wall-clock jump can never end the lock at once: up to
     *     [REBOOT_FLOOR_MS] of uptime-based time is kept, counting down with uptime. The lock can
     *     never grow and never becomes permanent, because uptime always counts down.
     */
    fun computeRemainingMillis(
        nowWallMs: Long,
        nowElapsedMs: Long,
        currentBootCount: Int,
        startWallMs: Long,
        startElapsedMs: Long,
        startBootCount: Int,
        endWallMs: Long,
        durationMs: Long,
        checkpoint: ElapsedCheckpoint? = null,
        wallClockTrusted: Boolean = BootSession.wallClockTrusted,
    ): Long {
        if (endWallMs <= 0L) return 0L
        if (durationMs <= 0L) return (endWallMs - nowWallMs).coerceAtLeast(0L)

        if (checkpoint != null && checkpoint.remainingMs >= 0L &&
            checkpoint.bootCount >= 0 && currentBootCount >= 0
        ) {
            if (checkpoint.bootCount == currentBootCount) {
                val elapsed = (nowElapsedMs - checkpoint.elapsedRealtimeMs).coerceAtLeast(0L)
                return (checkpoint.remainingMs - elapsed).coerceIn(0L, durationMs)
            }
            return remainingAfterReboot(checkpoint, nowWallMs, nowElapsedMs, wallClockTrusted, durationMs)
        }

        val sameKnownBoot =
            startBootCount >= 0 && currentBootCount >= 0 && startBootCount == currentBootCount
        val unknownBothBoots = startBootCount < 0 && currentBootCount < 0
        val canTrustMonotonic =
            (sameKnownBoot || unknownBothBoots) && startElapsedMs > 0L && nowElapsedMs >= startElapsedMs

        if (canTrustMonotonic) {
            val elapsedByMono = nowElapsedMs - startElapsedMs
            return (durationMs - elapsedByMono).coerceIn(0L, durationMs)
        }

        return (endWallMs - nowWallMs).coerceIn(0L, durationMs)
    }

    private fun remainingAfterReboot(
        checkpoint: ElapsedCheckpoint,
        nowWallMs: Long,
        nowElapsedMs: Long,
        wallClockTrusted: Boolean,
        durationMs: Long,
    ): Long {
        val uptime = nowElapsedMs.coerceAtLeast(0L)
        val wallDelta = nowWallMs - checkpoint.wallMs
        val downtime = if (wallClockTrusted && wallDelta > uptime) {
            minOf(wallDelta - uptime, MAX_PLAUSIBLE_DOWNTIME_MS)
        } else {
            0L
        }
        val byUptime = (checkpoint.remainingMs - uptime).coerceAtLeast(0L)
        val byWall = (checkpoint.remainingMs - uptime - downtime).coerceAtLeast(0L)
        val floor = if (downtime > 0L) {
            minOf(byUptime, (REBOOT_FLOOR_MS - uptime).coerceAtLeast(0L))
        } else {
            0L
        }
        return maxOf(byWall, floor).coerceIn(0L, durationMs)
    }
}
