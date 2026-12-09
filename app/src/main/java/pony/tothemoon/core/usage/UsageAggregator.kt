package pony.tothemoon.core.usage

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.temporal.ChronoUnit

/** What the aggregator needs from a platform usage event: no Android types, so it runs on the JVM. */
enum class UsageEventKind { FOREGROUND, BACKGROUND, SCREEN_OFF }

data class UsageEventRecord(
    val packageName: String?,
    val kind: UsageEventKind,
    val timeMs: Long,
    /** The activity class, so sessions pair per activity instance; null when the platform gives none. */
    val className: String? = null,
)

data class UsageAggregate(
    /** Time with any app in front. Apps that overlap (split screen) count once. */
    val totalMs: Long,
    val perAppMs: Map<String, Long>,
    /** 24 local-clock hour buckets (index = local hour of day). */
    val hourlyMs: List<Long>,
) {
    /** Whole minutes per hour bucket, for charts. */
    val hourlyMinutes: List<Int> get() = hourlyMs.map { (it / MINUTE_MS).toInt() }

    companion object {
        val EMPTY = UsageAggregate(0L, emptyMap(), List(24) { 0L })
    }
}

object UsageAggregator {
    private const val HOURS = 24

    /**
     * How far before a window the events are read, so an app that was already in front when the
     * window began is seen (its FOREGROUND event lies before the window).
     */
    const val SEED_LOOKBACK_MS: Long = 6L * 60 * MINUTE_MS

    /**
     * Turns raw foreground/background events inside `[startMs, endMs]` into per-app, total and hourly time.
     * Sessions are closed by a background event, by the screen turning off, or by [endMs] (an app that is
     * still in front counts up to now). Events are clamped into the window.
     */
    fun aggregate(
        events: List<UsageEventRecord>,
        startMs: Long,
        endMs: Long,
        zone: ZoneId,
        excludedPackages: Set<String> = emptySet(),
    ): UsageAggregate {
        if (endMs <= startMs) return UsageAggregate.EMPTY
        val sessions = ArrayList<Triple<String, Long, Long>>()
        // An app is in front while at least one of its activities is; pairing per activity keeps
        // PAUSED(A) → RESUMED(B) → STOPPED(A) inside one app from closing B's session early.
        val openSince = HashMap<String, Long>()
        val openActivities = HashMap<String, MutableSet<String?>>()

        fun closeApp(pkg: String, at: Long) {
            openActivities.remove(pkg)
            val from = openSince.remove(pkg) ?: return
            if (at > from) sessions += Triple(pkg, from, at)
        }

        // Events before the window are clamped to its start, so an app that was already in front
        // when the window began (midnight) counts from the start instead of from its next event.
        for (event in events.sortedBy { it.timeMs }) {
            val ts = event.timeMs.coerceIn(startMs, endMs)
            when (event.kind) {
                UsageEventKind.SCREEN_OFF -> openSince.keys.toList().forEach { closeApp(it, ts) }
                UsageEventKind.FOREGROUND -> {
                    val pkg = event.packageName ?: continue
                    if (pkg in excludedPackages) continue
                    if (pkg !in openSince) openSince[pkg] = ts
                    openActivities.getOrPut(pkg) { HashSet() } += event.className
                }
                UsageEventKind.BACKGROUND -> {
                    val pkg = event.packageName ?: continue
                    val activities = openActivities[pkg] ?: continue
                    if (event.className == null) {
                        closeApp(pkg, ts)
                    } else {
                        activities -= event.className
                        if (activities.isEmpty()) closeApp(pkg, ts)
                    }
                }
            }
        }
        openSince.keys.toList().forEach { closeApp(it, endMs) }

        val perApp = HashMap<String, Long>()
        for ((pkg, from, to) in sessions) perApp[pkg] = (perApp[pkg] ?: 0L) + (to - from)

        val merged = mergeIntervals(sessions.map { it.second to it.third })
        val hourly = LongArray(HOURS)
        var total = 0L
        for ((from, to) in merged) {
            total += to - from
            distributeByLocalHour(from, to, zone, hourly)
        }
        return UsageAggregate(total, perApp, hourly.toList())
    }

    private fun mergeIntervals(intervals: List<Pair<Long, Long>>): List<Pair<Long, Long>> {
        val result = ArrayList<Pair<Long, Long>>()
        for ((from, to) in intervals.sortedBy { it.first }) {
            val last = result.lastOrNull()
            if (last != null && from <= last.second) {
                if (to > last.second) result[result.lastIndex] = last.first to to
            } else {
                result += from to to
            }
        }
        return result
    }

    private fun distributeByLocalHour(from: Long, to: Long, zone: ZoneId, out: LongArray) {
        var cursor = from
        while (cursor < to) {
            val zdt = Instant.ofEpochMilli(cursor).atZone(zone)
            val nextHour = zdt.truncatedTo(ChronoUnit.HOURS).plusHours(1).toInstant().toEpochMilli()
            val segmentEnd = minOf(to, nextHour)
            if (segmentEnd <= cursor) break
            out[zdt.hour] += segmentEnd - cursor
            cursor = segmentEnd
        }
    }
}

/** Local-day maths that survives a time zone with a missing or repeated midnight hour. */
object DayBoundary {
    fun dayKey(nowMs: Long, zone: ZoneId): LocalDate = Instant.ofEpochMilli(nowMs).atZone(zone).toLocalDate()

    fun startOfDayMs(date: LocalDate, zone: ZoneId): Long = date.atStartOfDay(zone).toInstant().toEpochMilli()

    /** The first instant of the next local day (a day can be 23 or 25 hours long). */
    fun nextMidnightMs(nowMs: Long, zone: ZoneId): Long = startOfDayMs(dayKey(nowMs, zone).plusDays(1), zone)

    /** Yesterday from its start up to the same wall-clock time as [nowMs]. */
    fun yesterdaySameTime(nowMs: Long, zone: ZoneId): Pair<Long, Long> {
        val now = Instant.ofEpochMilli(nowMs).atZone(zone)
        val yesterday = now.toLocalDate().minusDays(1)
        val start = startOfDayMs(yesterday, zone)
        val end = ZonedDateTime.of(yesterday, now.toLocalTime(), zone).toInstant().toEpochMilli()
        return start to end.coerceIn(start, startOfDayMs(now.toLocalDate(), zone))
    }
}

internal const val MINUTE_MS = 60_000L
