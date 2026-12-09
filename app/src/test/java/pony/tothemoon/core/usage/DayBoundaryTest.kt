package pony.tothemoon.core.usage

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

class DayBoundaryTest {
    @Test
    fun dayKeyFlipsAtLocalMidnightInSeoul() {
        val seoul = ZoneId.of("Asia/Seoul")
        fun ms(h: Int, m: Int, s: Int, d: Int) =
            LocalDateTime.of(2026, 12, d, h, m, s).atZone(seoul).toInstant().toEpochMilli()
        val before = ms(23, 59, 59, 9)
        val after = ms(0, 0, 0, 10)
        assertNotEquals(DayBoundary.dayKey(before, seoul), DayBoundary.dayKey(after, seoul))
        assertEquals(LocalDate.of(2026, 12, 9), DayBoundary.dayKey(before, seoul))
        assertEquals(LocalDate.of(2026, 12, 10), DayBoundary.dayKey(after, seoul))
        // 15:00 UTC is already the next day in Seoul
        assertEquals(after, DayBoundary.nextMidnightMs(before, seoul))
    }

    @Test
    fun nextMidnightIsDstSafe() {
        // São Paulo skipped midnight on 2018-11-04: the day starts at 01:00 and is 23 hours long.
        val sp = ZoneId.of("America/Sao_Paulo")
        val noon = LocalDateTime.of(2018, 11, 3, 12, 0).atZone(sp).toInstant().toEpochMilli()
        val next = DayBoundary.nextMidnightMs(noon, sp)
        val z = java.time.Instant.ofEpochMilli(next).atZone(sp)
        assertEquals(LocalDate.of(2018, 11, 4), z.toLocalDate())
        assertEquals(1, z.hour)
        // the day that follows is 23 hours long, so adding 24h would overshoot the next midnight
        val dayAfter = DayBoundary.nextMidnightMs(next, sp)
        assertEquals(23 * 3_600_000L, dayAfter - next)
        // fall back: a 25-hour day
        val ny = ZoneId.of("America/New_York")
        val start = DayBoundary.startOfDayMs(LocalDate.of(2026, 11, 1), ny)
        assertEquals(25 * 3_600_000L, DayBoundary.nextMidnightMs(start, ny) - start)
    }
}
