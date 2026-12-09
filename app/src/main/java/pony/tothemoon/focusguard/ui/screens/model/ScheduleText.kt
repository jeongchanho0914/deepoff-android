package pony.tothemoon.focusguard.ui.screens.model

import pony.tothemoon.focusguard.ui.components.formatDuration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

/** One past run of a lock session, as the schedule's kept rate needs it. */
data class LockRun(val startMs: Long, val endedEarly: Boolean, val reserved: Boolean)

/** Text and numbers on a scheduled-lock card (예약): days, length, start chip, this week's kept rate. */
object ScheduleText {
    private val NAMES = listOf("월", "화", "수", "목", "금", "토", "일")

    /** ISO days (1 = Mon) → "매일", "월–금", "주말", "토", or "월·수·금". */
    fun days(repeatType: String, daysOfWeek: String): String {
        if (repeatType == "DAILY") return "매일"
        if (repeatType == "SPECIFIC_DATES") return "날짜 지정"
        val d = daysOfWeek.split(',').mapNotNull { it.trim().toIntOrNull() }.filter { it in 1..7 }.distinct().sorted()
        val base = when {
            d.size == 7 -> "매일"
            d == listOf(1, 2, 3, 4, 5) -> "월–금"
            d == listOf(6, 7) -> "주말"
            d.isEmpty() -> "요일 없음"
            isRun(d) && d.size >= 3 -> "${NAMES[d.first() - 1]}–${NAMES[d.last() - 1]}"
            else -> d.joinToString("·") { NAMES[it - 1] }
        }
        return if (repeatType == "BIWEEKLY") "격주 $base" else base
    }

    private fun isRun(d: List<Int>) = d.zipWithNext().all { (a, b) -> b == a + 1 }

    /** Length from start to end; an end at or before the start runs past midnight. */
    fun lengthMinutes(startHour: Int, startMinute: Int, endHour: Int, endMinute: Int): Int {
        val s = startHour * 60 + startMinute
        val e = endHour * 60 + endMinute
        return if (e > s) e - s else e + 24 * 60 - s
    }

    fun length(startHour: Int, startMinute: Int, endHour: Int, endMinute: Int): String =
        formatDuration(lengthMinutes(startHour, startMinute, endHour, endMinute))

    fun start(startHour: Int, startMinute: Int): String = KoreanText.clock(LocalTime.of(startHour, startMinute))

    /**
     * This week's kept rate in percent: of the days this week (Monday to today) the lock was due and has
     * started, how many have a scheduled lock run starting within 10 minutes of its start time that was
     * not ended early. Null when it was not due yet this week.
     */
    fun keptPercent(
        today: LocalDate,
        now: LocalTime,
        startHour: Int,
        startMinute: Int,
        scheduledOn: (LocalDate) -> Boolean,
        runs: List<LockRun>,
        zone: ZoneId,
    ): Int? {
        val start = LocalTime.of(startHour, startMinute)
        val monday = today.minusDays((today.dayOfWeek.value - 1).toLong())
        var due = 0
        var kept = 0
        var d = monday
        while (!d.isAfter(today)) {
            if (scheduledOn(d) && (d.isBefore(today) || !now.isBefore(start))) {
                due++
                val at = d.atTime(start).atZone(zone).toInstant().toEpochMilli()
                if (runs.any { it.reserved && !it.endedEarly && kotlin.math.abs(it.startMs - at) <= 10 * 60_000L }) kept++
            }
            d = d.plusDays(1)
        }
        return if (due == 0) null else kept * 100 / due
    }

    /** "내일 오전 9:00" / "오늘 오후 11:00" / "12월 14일 오후 2:00" for the next start. */
    fun nextLabel(nextMs: Long, nowMs: Long, zone: ZoneId): String {
        val next = Instant.ofEpochMilli(nextMs).atZone(zone)
        val today = Instant.ofEpochMilli(nowMs).atZone(zone).toLocalDate()
        val day = when (next.toLocalDate()) {
            today -> "오늘"
            today.plusDays(1) -> "내일"
            else -> "${next.monthValue}월 ${next.dayOfMonth}일"
        }
        return "$day ${KoreanText.clock(next.toLocalTime())}"
    }
}
