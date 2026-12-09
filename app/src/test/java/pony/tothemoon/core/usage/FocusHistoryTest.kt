package pony.tothemoon.core.usage

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

class FocusHistoryTest {
    private val seoul = ZoneId.of("Asia/Seoul")
    private val today = LocalDate.of(2026, 12, 9)
    private fun at(date: LocalDate, h: Int, m: Int = 0) =
        LocalDateTime.of(date, java.time.LocalTime.of(h, m)).atZone(seoul).toInstant().toEpochMilli()
    private val now = at(today, 20)

    @Test
    fun sessionCrossingMidnightIsSplitBetweenTwoDays() {
        val y = today.minusDays(1)
        val h = FocusHistory.dailyMinutes(listOf(at(y, 23, 30) to at(today, 0, 30)), now, seoul)
        assertEquals(30, h.first { it.date == y }.minutes)
        assertEquals(30, h.first { it.date == today }.minutes)
    }

    @Test
    fun historyHasOneHundredFiveDaysEndingToday() {
        val h = FocusHistory.dailyMinutes(listOf(at(today, 9) to at(today, 10)), now, seoul)
        assertEquals(105, h.size)
        assertEquals(today, h.last().date)
        assertEquals(today.minusDays(104), h.first().date)
        assertEquals(60, h.last().minutes)
        assertEquals(0, h[50].minutes)
    }

    @Test
    fun historyIgnoresSessionsOlderThanFifteenWeeks() {
        val old = today.minusWeeks(16)
        val h = FocusHistory.dailyMinutes(listOf(at(old, 9) to at(old, 11)), now, seoul)
        assertEquals(0, h.sumOf { it.minutes })
    }

    @Test
    fun historyNeverCountsTimeAfterNow() {
        val h = FocusHistory.dailyMinutes(listOf(at(today, 19) to at(today, 23)), now, seoul)
        assertEquals(60, h.last().minutes)
    }
}
