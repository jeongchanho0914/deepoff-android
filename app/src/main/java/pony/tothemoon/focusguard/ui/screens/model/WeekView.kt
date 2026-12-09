package pony.tothemoon.focusguard.ui.screens.model

import java.time.DayOfWeek
import java.time.LocalDate

data class WeekDay(val date: LocalDate, val label: String, val isToday: Boolean, val future: Boolean, val ring: Float, val minutes: Int)

/** 홈 › 이번 주: Monday to Sunday, each ring filled by that day's focus time (full at two hours). */
object WeekView {
    const val RING_FULL_MINUTES = 120
    private val LABELS = listOf("월", "화", "수", "목", "금", "토", "일")

    fun monday(today: LocalDate): LocalDate = today.minusDays((today.dayOfWeek.value - DayOfWeek.MONDAY.value).toLong())

    fun week(today: LocalDate, focusByDate: Map<LocalDate, Int>): List<WeekDay> {
        val mon = monday(today)
        return (0 until 7).map { i ->
            val d = mon.plusDays(i.toLong())
            val minutes = focusByDate[d] ?: 0
            WeekDay(
                date = d,
                label = LABELS[i],
                isToday = d == today,
                future = d.isAfter(today),
                ring = (minutes.toFloat() / RING_FULL_MINUTES).coerceIn(0f, 1f),
                minutes = minutes,
            )
        }
    }

    /** "12월 7–13일", or "11월 30일–12월 6일" across a month. */
    fun title(today: LocalDate): String {
        val mon = monday(today)
        val sun = mon.plusDays(6)
        return if (mon.month == sun.month) {
            "${mon.monthValue}월 ${mon.dayOfMonth}–${sun.dayOfMonth}일"
        } else {
            "${mon.monthValue}월 ${mon.dayOfMonth}일–${sun.monthValue}월 ${sun.dayOfMonth}일"
        }
    }
}
