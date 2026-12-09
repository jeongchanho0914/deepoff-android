package pony.tothemoon.focusguard.ui.screens.model

import pony.tothemoon.focusguard.ui.components.formatDuration

/** The home card stack (DESIGN.md §5): 사용 · 기록 · 캐릭터 · 잠그기. */
enum class HomeCard(val key: String) { USE("use"), RECORD("rec"), CHARACTER("char"), LOCK("lock") }

object HomeCards {
    val all: List<HomeCard> = listOf(HomeCard.USE, HomeCard.RECORD, HomeCard.CHARACTER, HomeCard.LOCK)

    /** The stack order with [front] first; the rest keep their tab order (rotation, as in the mockup). */
    fun order(front: HomeCard = HomeCard.LOCK): List<HomeCard> {
        val i = all.indexOf(front)
        return all.drop(i) + all.take(i)
    }

    fun tabLabels(characterName: String): List<String> = listOf("사용", "기록", characterName, "잠그기")

    fun fromKey(key: String?): HomeCard? = HomeCard.entries.firstOrNull { it.key == key }
}

/** The lock card's time chips: 30분 · 1시간 · 2시간 · 직접 (the custom one shows its value once set). */
object LockChips {
    val PRESETS = listOf(30, 60, 120)
    const val DEFAULT_MINUTES = 60

    data class Chip(val minutes: Int, val label: String, val selected: Boolean, val isCustom: Boolean)

    fun chips(chosenMinutes: Int, custom: Boolean): List<Chip> =
        PRESETS.map { Chip(it, formatDuration(it), !custom && it == chosenMinutes, false) } +
            Chip(if (custom) chosenMinutes else 0, if (custom) formatDuration(chosenMinutes) else "직접", custom, true)
}
