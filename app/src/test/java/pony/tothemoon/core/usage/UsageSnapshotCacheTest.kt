package pony.tothemoon.core.usage

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

class UsageSnapshotCacheTest {
    private val seoul = ZoneId.of("Asia/Seoul")
    private val day = LocalDate.of(2026, 12, 9)
    private fun at(h: Int, m: Int = 0, s: Int = 0, date: LocalDate = day) =
        LocalDateTime.of(date, java.time.LocalTime.of(h, m, s)).atZone(seoul).toInstant().toEpochMilli()

    private class FakeSource(var access: Boolean = true) : UsageSource {
        var queries = 0
        var provider: (Long, Long) -> List<UsageEventRecord> = { _, _ -> emptyList() }
        override fun hasAccess() = access
        override fun events(startMs: Long, endMs: Long): List<UsageEventRecord> { queries++; return provider(startMs, endMs) }
        override fun systemCategoryOf(packageName: String): Int? = null
        override fun labelOf(packageName: String) = packageName.uppercase()
    }

    private var now = at(12)
    private val source = FakeSource()
    private val cache = UsageSnapshotCache(source, { now }, { seoul }, ownPackage = "me")

    @Test
    fun refreshWithinOneMinuteReusesTheCachedSnapshot() {
        val first = cache.get()
        val queriesAfterFirst = source.queries
        now += 59_000
        assertSame(first, cache.get())
        assertEquals(queriesAfterFirst, source.queries)
    }

    @Test
    fun refreshAfterOneMinuteReadsAgain() {
        cache.get()
        val q = source.queries
        now += 60_000
        cache.get()
        assertTrue(source.queries > q)
    }

    @Test
    fun forcedRefreshBypassesTheCache() {
        cache.get()
        val q = source.queries
        cache.get(force = true)
        assertTrue(source.queries > q)
    }

    @Test
    fun missingUsageAccessGivesEmptySnapshotWithoutQuerying() {
        source.access = false
        val snap = cache.get()
        assertFalse(snap.accessGranted)
        assertEquals(0, source.queries)
        assertEquals(0L, snap.totalMs)
    }

    @Test
    fun cacheIsDroppedAtLocalMidnight() {
        now = at(23, 59, 30)
        val before = cache.get()
        val q = source.queries
        now = at(0, 0, 10, date = day.plusDays(1))
        val after = cache.get()
        assertTrue(source.queries > q)
        assertEquals(day.plusDays(1), after.dayKey)
        assertEquals(day, before.dayKey)
    }

    @Test
    fun snapshotCarriesTodayYesterdayCategoriesAndLabels() {
        val ys = DayBoundary.startOfDayMs(day.minusDays(1), seoul)
        val ts = DayBoundary.startOfDayMs(day, seoul)
        // Today's query is the one that reaches past today's start (it may begin earlier, to see an app
        // already in front at midnight); yesterday's ends exactly at today's start.
        source.provider = { _, e ->
            if (e > ts) listOf(
                UsageEventRecord("yt", UsageEventKind.FOREGROUND, at(10)),
                UsageEventRecord("yt", UsageEventKind.BACKGROUND, at(10, 20)),
                UsageEventRecord("me", UsageEventKind.FOREGROUND, at(11)),
                UsageEventRecord("me", UsageEventKind.BACKGROUND, at(11, 30)),
            ) else listOf(
                UsageEventRecord("yt", UsageEventKind.FOREGROUND, ys + 3_600_000),
                UsageEventRecord("yt", UsageEventKind.BACKGROUND, ys + 3_600_000 + 15 * 60_000L),
                UsageEventRecord("yt", UsageEventKind.FOREGROUND, ys + 20 * 3_600_000L),
                UsageEventRecord("yt", UsageEventKind.BACKGROUND, ys + 20 * 3_600_000L + 10 * 60_000L),
            )
        }
        val snap = cache.get()
        assertEquals(20 * 60_000L, snap.totalMs)
        assertEquals(mapOf("yt" to 20 * 60_000L), snap.perAppMs)
        assertEquals(15 * 60_000L, snap.yesterdaySameTimeMs)
        assertEquals(25 * 60_000L, snap.yesterdayTotalMs)
        assertEquals(20 * 60_000L, snap.perCategoryMs[UsageCategory.OTHER])
        assertEquals("YT", snap.appLabels["yt"])
        assertEquals(20, snap.hourlyMinutes[10])
    }

    @Test
    fun `an app in front since before midnight counts from midnight`() {
        val opened = at(23, 30, date = day.minusDays(1))
        val all = listOf(UsageEventRecord("yt", UsageEventKind.FOREGROUND, opened))
        source.provider = { s, e -> all.filter { it.timeMs in s..e } }
        now = at(0, 40)
        val snap = cache.get(force = true)
        assertEquals(40 * 60_000L, snap.totalMs)
        assertEquals(40 * 60_000L, snap.perAppMs["yt"])
    }
}
