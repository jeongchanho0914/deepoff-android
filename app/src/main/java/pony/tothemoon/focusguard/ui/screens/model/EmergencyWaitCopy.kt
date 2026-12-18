package pony.tothemoon.focusguard.ui.screens.model

import pony.tothemoon.core.safety.EmergencyUnlockSettings
import pony.tothemoon.focusguard.ui.components.formatDuration

/** 설정 › 잠금 › 긴급 해제: the helper line and the wait chips (3분 · 10분 · 30분 · 직접). */
object EmergencyWaitCopy {
    private val presets = EmergencyUnlockSettings.PRESET_WAIT_MINUTES

    /** "길게 눌러 풀면 3분 기다려요": the settings row and the custom-wait wheel. */
    fun waitLine(waitMinutes: Int): String = "길게 눌러 풀면 ${formatDuration(waitMinutes)} 기다려요"

    fun settingsSub(settings: EmergencyUnlockSettings): String =
        if (settings.enabled) waitLine(settings.waitMinutes) else "잠그면 끝날 때까지 풀 수 없어요"

    /** The preset chips, then 직접 (showing the custom value when one is set). */
    fun chipLabels(waitMinutes: Int): List<String> =
        presets.map { formatDuration(it) } + if (waitMinutes in presets) "직접" else formatDuration(waitMinutes)

    /** The chip index for [waitMinutes]: its preset, or the last (직접). */
    fun selectedChip(waitMinutes: Int): Int = presets.indexOf(waitMinutes).let { if (it < 0) presets.size else it }
}
