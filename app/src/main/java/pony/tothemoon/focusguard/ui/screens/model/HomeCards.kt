package pony.tothemoon.focusguard.ui.screens.model

import pony.tothemoon.focusguard.ui.components.formatDuration
import pony.tothemoon.focusguard.ui.theme.HomeCardShape

/** The home card stack (DESIGN.md §5, v18): 캐릭터 · 사용 · 기록 · 잠그기. */
enum class HomeCard(val key: String) { CHARACTER("char"), USE("use"), RECORD("rec"), LOCK("lock") }

object HomeCards {
    /** Pill order = stack order (v18): the character first. */
    val all: List<HomeCard> = listOf(HomeCard.CHARACTER, HomeCard.USE, HomeCard.RECORD, HomeCard.LOCK)

    /** The stack order with [front] first; the rest keep their tab order (rotation, as in the mockup). */
    fun order(front: HomeCard = all.first()): List<HomeCard> {
        val i = all.indexOf(front)
        return all.drop(i) + all.take(i)
    }

    fun tabLabels(characterName: String): List<String> = listOf(characterName, "사용", "기록", "잠그기")

    fun fromKey(key: String?): HomeCard? = HomeCard.entries.firstOrNull { it.key == key }

    /** The character card's button: "까망이 꾸미러 가기". */
    fun customizeLabel(characterName: String): String = "$characterName 꾸미러 가기"

    /** The height one face needs, in dp (the 사용 face grows with its app rows). */
    fun faceHeightDp(card: HomeCard, shape: HomeCardShape, useApps: Int): Int = when (card) {
        HomeCard.LOCK -> when (shape) {
            HomeCardShape.BAR -> 452
            HomeCardShape.TIMELINE -> 556
            HomeCardShape.TWO_BARS -> 452
        }
        HomeCard.USE -> 268 + 40 * useApps
        HomeCard.RECORD -> 390
        HomeCard.CHARACTER -> 440
    }

    /**
     * One stage height for all four faces (v18): the tallest face, with the 사용 face at its most app
     * rows, so the pills under the stack never move when the front face, the lock time or type changes.
     */
    fun stageHeightDp(shape: HomeCardShape): Int = all.maxOf { faceHeightDp(it, shape, UsageCards.MAX_APPS) }

    /** The height the card stack gives [front]: always the stage height. */
    @Suppress("UNUSED_PARAMETER")
    fun cardHeightFor(front: HomeCard, shape: HomeCardShape): Int = stageHeightDp(shape)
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
