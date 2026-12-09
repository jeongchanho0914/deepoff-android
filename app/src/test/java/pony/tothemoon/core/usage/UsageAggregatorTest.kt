package pony.tothemoon.core.usage

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

class UsageAggregatorTest {
    private val seoul = ZoneId.of("Asia/Seoul")
    private val day = LocalDate.of(2026, 12, 9)
    private val dayStart = DayBoundary.startOfDayMs(day, seoul)

    private fun at(h: Int, m: Int = 0, s: Int = 0, zone: ZoneId = seoul, date: LocalDate = day): Long =
        LocalDateTime.of(date, java.time.LocalTime.of(h, m, s)).atZone(zone).toInstant().toEpochMilli()

    private fun fg(pkg: String, t: Long) = UsageEventRecord(pkg, UsageEventKind.FOREGROUND, t)
    private fun bg(pkg: String, t: Long) = UsageEventRecord(pkg, UsageEventKind.BACKGROUND, t)
    private fun off(t: Long) = UsageEventRecord(null, UsageEventKind.SCREEN_OFF, t)
    private fun agg(events: List<UsageEventRecord>, end: Long = at(23, 59), zone: ZoneId = seoul, start: Long = dayStart) =
        UsageAggregator.aggregate(events, start, end, zone)

    private val min = 60_000L

    @Test
    fun sumsForegroundTimePerAppFromEvents() {
        val r = agg(listOf(fg("yt", at(10)), bg("yt", at(10, 20))))
        assertEquals(20 * min, r.perAppMs["yt"])
        assertEquals(20 * min, r.totalMs)
    }

    @Test
    fun screenOffClosesOpenSessions() {
        val r = agg(listOf(fg("yt", at(10)), off(at(10, 5)), bg("yt", at(11))))
        assertEquals(5 * min, r.perAppMs["yt"])
        assertEquals(5 * min, r.totalMs)
    }

    @Test
    fun stillOpenSessionCountsUpToNow() {
        val r = agg(listOf(fg("yt", at(10))), end = at(10, 7))
        assertEquals(7 * min, r.perAppMs["yt"])
        assertEquals(7 * min, r.totalMs)
    }

    @Test
    fun sessionIsSplitAcrossHourBuckets() {
        val r = agg(listOf(fg("yt", at(10, 50)), bg("yt", at(11, 20))))
        assertEquals(10, r.hourlyMinutes[10])
        assertEquals(20, r.hourlyMinutes[11])
        assertEquals(30, r.hourlyMinutes.sum())
        assertEquals(24, r.hourlyMinutes.size)
    }

    @Test
    fun hourlyBucketsUseTheLocalZoneNotUtc() {
        val r = agg(listOf(fg("yt", at(0, 30)), bg("yt", at(0, 50))))
        assertEquals(20, r.hourlyMinutes[0])
        assertEquals(0, r.hourlyMinutes[15])
    }

    @Test
    fun overlappingAppsCountOnceInTheTotal() {
        val r = agg(listOf(fg("a", at(10)), fg("b", at(10)), bg("a", at(10, 10)), bg("b", at(10, 10))))
        assertEquals(10 * min, r.perAppMs["a"])
        assertEquals(10 * min, r.perAppMs["b"])
        assertEquals(10 * min, r.totalMs)
        assertEquals(10, r.hourlyMinutes[10])
    }

    @Test
    fun eventsBeforeTheWindowAreClamped() {
        val r = agg(listOf(fg("yt", dayStart - 30 * min), bg("yt", dayStart + 10 * min)))
        assertEquals(10 * min, r.perAppMs["yt"])
    }

    @Test
    fun emptyEventsGiveAnEmptyAggregate() {
        val r = agg(emptyList())
        assertEquals(0L, r.totalMs)
        assertTrue(r.perAppMs.isEmpty())
        assertEquals(List(24) { 0 }, r.hourlyMinutes)
    }

    @Test
    fun ownAppIsExcludedFromUsage() {
        val r = UsageAggregator.aggregate(
            listOf(fg("me", at(9)), bg("me", at(9, 30)), fg("yt", at(10)), bg("yt", at(10, 5))),
            dayStart, at(23), seoul, excludedPackages = setOf("me"),
        )
        assertEquals(setOf("yt"), r.perAppMs.keys)
        assertEquals(5 * min, r.totalMs)
        assertEquals(0, r.hourlyMinutes[9])
    }

    @Test
    fun springForwardDayKeepsTwentyFourBuckets() {
        val sp = ZoneId.of("America/New_York")
        val date = LocalDate.of(2026, 3, 8) // 02:00 -> 03:00
        val start = DayBoundary.startOfDayMs(date, sp)
        val end = DayBoundary.startOfDayMs(date.plusDays(1), sp)
        val r = UsageAggregator.aggregate(
            listOf(fg("a", start), bg("a", end)), start, end, sp,
        )
        assertEquals(24, r.hourlyMinutes.size)
        assertEquals(23 * 60 * min, r.totalMs) // the day is 23 hours long
        assertEquals(r.totalMs, r.hourlyMs.sum())
        assertEquals(0L, r.hourlyMs[2]) // the skipped hour stays empty
    }

    @Test
    fun yesterdaySameTimeWindowEndsAtTheSameWallClockTime() {
        val now = at(15, 30)
        val (start, end) = DayBoundary.yesterdaySameTime(now, seoul)
        assertEquals(at(0, date = day.minusDays(1)), start)
        assertEquals(at(15, 30, date = day.minusDays(1)), end)
        // across a spring-forward day the end is still the same local clock time
        val ny = ZoneId.of("America/New_York")
        val nowNy = at(15, 30, zone = ny, date = LocalDate.of(2026, 3, 9))
        val (sNy, eNy) = DayBoundary.yesterdaySameTime(nowNy, ny)
        assertEquals(at(15, 30, zone = ny, date = LocalDate.of(2026, 3, 8)), eNy)
        assertEquals(DayBoundary.startOfDayMs(LocalDate.of(2026, 3, 8), ny), sNy)
    }

    private fun fgA(pkg: String, cls: String, t: Long) = UsageEventRecord(pkg, UsageEventKind.FOREGROUND, t, cls)
    private fun bgA(pkg: String, cls: String, t: Long) = UsageEventRecord(pkg, UsageEventKind.BACKGROUND, t, cls)

    @Test
    fun `switching activities inside one app keeps the app session open`() {
        // PAUSED(A) -> RESUMED(B) -> STOPPED(A): the late STOPPED of A must not close B's session.
        val r = agg(
            listOf(
                fgA("ig", "Feed", at(10)),
                bgA("ig", "Feed", at(10, 10)),
                fgA("ig", "Story", at(10, 10)),
                bgA("ig", "Feed", at(10, 10, 1)),
                bgA("ig", "Story", at(10, 30)),
            ),
        )
        assertEquals(30 * min, r.perAppMs["ig"])
        assertEquals(30 * min, r.totalMs)
    }

    @Test
    fun `a background event without an activity name closes every activity of that app`() {
        val r = agg(listOf(fgA("yt", "Main", at(9)), fgA("yt", "Player", at(9, 5)), bg("yt", at(9, 20))))
        assertEquals(20 * min, r.perAppMs["yt"])
    }

    @Test
    fun `an app already in front before the window counts from the window start`() {
        val r = agg(listOf(fg("yt", at(23, 30, date = day.minusDays(1)))), end = at(0, 40))
        assertEquals(40 * min, r.perAppMs["yt"])
        assertEquals(40, r.hourlyMinutes[0])
    }
}
