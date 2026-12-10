package pony.tothemoon.focusguard.ui.screens.model

import pony.tothemoon.core.safety.EmergencyUnlockPolicy
import pony.tothemoon.core.safety.EmergencyUnlockSettings
import pony.tothemoon.core.safety.EmergencyUnlockState
import pony.tothemoon.focusguard.ui.components.formatDuration

/** The bottom of the lock screen: the hold-to-unlock button, or one line when emergency unlock is off. */
sealed interface EmergencyControl {
    data class Hold(val holdMs: Long, val label: String) : EmergencyControl
    data class Off(val line: String, val hint: String) : EmergencyControl
}

/** Always reachable from the lock and wait screens, whatever the settings (DESIGN.md §7). */
enum class AlwaysOpen(val label: String) { EMERGENCY_CALL("긴급전화"), PHONE("전화"), ALARM("알람") }

/** [fill]: the bar under the clock, 1 → 0 as the countdown it shows runs out (out of the whole wait). */
data class WaitScreenModel(val clock: String, val line: String, val chip: String, val ready: Boolean, val action: String, val fill: Float)

object LockOverlayDisplay {
    fun control(settings: EmergencyUnlockSettings): EmergencyControl =
        if (settings.enabled) {
            EmergencyControl.Hold(EmergencyUnlockPolicy.HOLD_MS, "길게 눌러 일찍 풀기")
        } else {
            EmergencyControl.Off("긴급 해제를 꺼 두었어요", "(설정에서 켤 수 있어요)")
        }

    @Suppress("UNUSED_PARAMETER")
    fun alwaysOpen(settings: EmergencyUnlockSettings, waiting: Boolean): List<AlwaysOpen> = AlwaysOpen.entries.toList()

    /**
     * The emergency wait. When the lock itself ends before the wait ([lockRemainingMs] shorter), the screen
     * says when the lock ends ("오후 4:41에 잠금이 끝나요", [lockEndClock]) and counts down to that instead.
     */
    fun waitScreen(
        state: EmergencyUnlockState,
        waitMinutes: Int,
        lockRemainingMs: Long? = null,
        lockEndClock: String? = null,
    ): WaitScreenModel {
        val ready = state == EmergencyUnlockState.Ready
        val remaining = (state as? EmergencyUnlockState.Waiting)?.remainingMs ?: if (ready) 0L else waitMinutes * 60_000L
        val lockFirst = !ready && lockRemainingMs != null && lockEndClock != null && lockRemainingMs < remaining
        val shown = if (lockFirst) lockRemainingMs!! else remaining
        return WaitScreenModel(
            fill = (shown.toFloat() / (waitMinutes * 60_000L).coerceAtLeast(1L)).coerceIn(0f, 1f),
            clock = countdown(shown),
            line = when {
                ready -> "기다림이 끝났어요"
                lockFirst -> "${lockEndClock}에 잠금이 끝나요"
                else -> "${formatDuration(waitMinutes)}이 지나면 풀려요"
            },
            chip = formatDuration(waitMinutes),
            ready = ready,
            action = if (ready) "지금 풀기" else "계속 집중하기",
        )
    }

    /** "42:17" under an hour, "1:02:03" above; never negative. */
    fun countdown(ms: Long): String {
        val total = (ms.coerceAtLeast(0L) + 999L) / 1000L
        val h = total / 3600
        val m = (total % 3600) / 60
        val s = total % 60
        return if (h > 0) "$h:${m.toString().padStart(2, '0')}:${s.toString().padStart(2, '0')}" else "$m:${s.toString().padStart(2, '0')}"
    }
}
