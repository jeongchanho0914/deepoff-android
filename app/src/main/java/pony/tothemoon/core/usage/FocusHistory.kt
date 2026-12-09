package pony.tothemoon.core.usage

import java.time.LocalDate
import java.time.ZoneId

/** Focus minutes of one local day, for the 잔디 heatmap. */
data class DayFocus(val date: LocalDate, val minutes: Int)

/** Pure history maths over saved lock sessions (`lock_usages`). Never leaves the device. */
object FocusHistory {
    const val WEEKS = 15
    const val DAYS = WEEKS * 7

    /** First instant covered by a [DAYS]-day history that ends on the local day of [nowMs]. */
    fun windowStartMs(nowMs: Long, zone: ZoneId): Long =
        DayBoundary.startOfDayMs(DayBoundary.dayKey(nowMs, zone).minusDays(DAYS - 1L), zone)

    /**
     * One entry per day for the last [DAYS] days, oldest first, ending today. A session that crosses
     * midnight is split between the days; days without a session are 0.
     */
    fun dailyMinutes(
        sessions: List<Pair<Long, Long>>,
        nowMs: Long,
        zone: ZoneId,
    ): List<DayFocus> {
        val today = DayBoundary.dayKey(nowMs, zone)
        val first = today.minusDays(DAYS - 1L)
        val perDayMs = HashMap<LocalDate, Long>()
        for ((rawStart, rawEnd) in sessions) {
            val end = minOf(rawEnd, nowMs)
            var cursor = rawStart
            while (cursor < end) {
                val day = DayBoundary.dayKey(cursor, zone)
                val dayEnd = DayBoundary.nextMidnightMs(cursor, zone)
                val segmentEnd = minOf(end, dayEnd)
                if (segmentEnd <= cursor) break
                if (day >= first && day <= today) perDayMs[day] = (perDayMs[day] ?: 0L) + (segmentEnd - cursor)
                cursor = segmentEnd
            }
        }
        return (0 until DAYS).map { i ->
            val date = first.plusDays(i.toLong())
            DayFocus(date, ((perDayMs[date] ?: 0L) / MINUTE_MS).toInt())
        }
    }
}
