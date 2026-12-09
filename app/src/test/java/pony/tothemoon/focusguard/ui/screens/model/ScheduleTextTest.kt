package pony.tothemoon.focusguard.ui.screens.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

class ScheduleTextTest {
    private val seoul = ZoneId.of("Asia/Seoul")

    @Test
    fun `a reservation card names its days, length and start time`() {
        assertEquals("월–금", ScheduleText.days("WEEKLY", "1,2,3,4,5"))
        assertEquals("매일", ScheduleText.days("DAILY", ""))
        assertEquals("매일", ScheduleText.days("WEEKLY", "1,2,3,4,5,6,7"))
        assertEquals("주말", ScheduleText.days("WEEKLY", "6,7"))
        assertEquals("토", ScheduleText.days("WEEKLY", "6"))
        assertEquals("월·수·금", ScheduleText.days("WEEKLY", "5,1,3"))
        assertEquals("격주 화–목", ScheduleText.days("BIWEEKLY", "2,3,4"))
        assertEquals("2시간", ScheduleText.length(9, 0, 11, 0))
        assertEquals("7시간", ScheduleText.length(23, 0, 6, 0))
        assertEquals("오전 9:00", ScheduleText.start(9, 0))
        assertEquals("오후 11:00", ScheduleText.start(23, 0))
    }

    @Test
    fun `a reservation's percent is the share of this week's runs kept to the end`() {
        val wed = LocalDate.of(2026, 12, 9)
        fun at(d: Int, h: Int, m: Int) = LocalDate.of(2026, 12, d).atTime(h, m).atZone(seoul).toInstant().toEpochMilli()
        val weekdays: (LocalDate) -> Boolean = { it.dayOfWeek.value <= 5 }
        val runs = listOf(
            LockRun(at(7, 9, 1), endedEarly = false, reserved = true), // Mon kept
            LockRun(at(8, 9, 0), endedEarly = true, reserved = true), // Tue broken
            LockRun(at(9, 9, 3), endedEarly = false, reserved = false), // Wed: a manual lock does not count
        )
        // Mon, Tue, Wed are due by 10:00 on Wednesday: 1 of 3 kept.
        assertEquals(33, ScheduleText.keptPercent(wed, LocalTime.of(10, 0), 9, 0, weekdays, runs, seoul))
        // At 8:00 on Wednesday, Wednesday's run is not due yet: 1 of 2.
        assertEquals(50, ScheduleText.keptPercent(wed, LocalTime.of(8, 0), 9, 0, weekdays, runs, seoul))
        assertNull(ScheduleText.keptPercent(wed, LocalTime.of(10, 0), 9, 0, { false }, runs, seoul))
    }

    @Test
    fun `the next scheduled start reads today, tomorrow or a date`() {
        fun at(d: Int, h: Int) = LocalDate.of(2026, 12, d).atTime(h, 0).atZone(seoul).toInstant().toEpochMilli()
        assertEquals("내일 오전 9:00", ScheduleText.nextLabel(at(10, 9), at(9, 22), seoul))
        assertEquals("오늘 오후 11:00", ScheduleText.nextLabel(at(9, 23), at(9, 22), seoul))
        assertEquals("12월 14일 오후 2:00", ScheduleText.nextLabel(at(14, 14), at(9, 22), seoul))
    }
}
