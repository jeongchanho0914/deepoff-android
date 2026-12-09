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

    @Volatile
    var currentBootCount: Int = -1
        private set

    fun init(context: Context): Int {
        val bootCount = runCatching {
            Settings.Global.getInt(context.contentResolver, Settings.Global.BOOT_COUNT, -1)
        }.getOrDefault(-1)
        currentBootCount = bootCount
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
    ): Long {
        if (endWallMs <= 0L) return 0L
        if (durationMs <= 0L) return (endWallMs - nowWallMs).coerceAtLeast(0L)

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
}
