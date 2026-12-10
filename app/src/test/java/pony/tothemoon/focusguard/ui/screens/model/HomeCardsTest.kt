package pony.tothemoon.focusguard.ui.screens.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class HomeCardsTest {
    @Test
    fun `home cards are use, record, character and lock with lock in front by default`() {
        assertEquals(listOf(HomeCard.USE, HomeCard.RECORD, HomeCard.CHARACTER, HomeCard.LOCK), HomeCards.all)
        assertEquals(HomeCard.LOCK, HomeCards.order().first())
        assertEquals(listOf(HomeCard.LOCK, HomeCard.USE, HomeCard.RECORD, HomeCard.CHARACTER), HomeCards.order())
    }

    @Test
    fun `a requested front card rotates the stack without reordering it`() {
        assertEquals(
            listOf(HomeCard.RECORD, HomeCard.CHARACTER, HomeCard.LOCK, HomeCard.USE),
            HomeCards.order(HomeCards.fromKey("rec") ?: HomeCard.LOCK),
        )
        assertEquals(null, HomeCards.fromKey("nope"))
    }

    @Test
    fun `the character tab is named after the chosen character`() {
        assertEquals(listOf("사용", "기록", "주홍이", "잠그기"), HomeCards.tabLabels("주홍이"))
    }

    @Test
    fun `the lock card offers 30 minutes, 1 hour, 2 hours and a custom time`() {
        val chips = LockChips.chips(chosenMinutes = 60, custom = false)
        assertEquals(listOf("30분", "1시간", "2시간", "직접"), chips.map { it.label })
        assertEquals(listOf(false, true, false, false), chips.map { it.selected })
        assertTrue(chips.last().isCustom)
    }

    @Test
    fun `a custom time replaces the custom chip label`() {
        val chips = LockChips.chips(chosenMinutes = 45, custom = true)
        assertEquals("45분", chips.last().label)
        assertEquals(listOf(false, false, false, true), chips.map { it.selected })
        assertEquals("1시간 15분", LockChips.chips(chosenMinutes = 75, custom = true).last().label)
    }
}
