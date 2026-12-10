package pony.tothemoon.focusguard.ui.screens.model

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate

class WeekViewTest {
    private val wed = LocalDate.of(2026, 12, 9)

    @Test
    fun `this week runs Monday to Sunday with today marked`() {
        val week = WeekView.week(wed, emptyMap())
        assertEquals(listOf("월", "화", "수", "목", "금", "토", "일"), week.map { it.label })
        assertEquals(LocalDate.of(2026, 12, 7), week.first().date)
        assertEquals(listOf(false, false, true, false, false, false, false), week.map { it.isToday })
        assertEquals(listOf(false, false, false, true, true, true, true), week.map { it.future })
        assertEquals("12월 7–13일", WeekView.title(wed))
        assertEquals("11월 30일–12월 6일", WeekView.title(LocalDate.of(2026, 12, 3)))
    }

    @Test
    fun `a day's ring fills with its focus time up to two hours`() {
        val week = WeekView.week(wed, mapOf(LocalDate.of(2026, 12, 7) to 60, LocalDate.of(2026, 12, 8) to 180))
        assertEquals(0.5f, week[0].ring, 0.0001f)
        assertEquals(1f, week[1].ring, 0.0001f)
        assertEquals(0f, week[2].ring, 0.0001f)
    }
}
