package pony.tothemoon.focusguard.ui.screens.model

import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * What locking for a while does to today's screen time (the 잠그기 card graph, mockup `UI.dayModel`):
 * today's real use so far, plus the usual use for the hours still to come, minus the usual use inside
 * the lock window. All in minutes; hours are local clock hours as fractions (20.5 = 20:30).
 */
data class LockProjection(
    val pastMinutes: Int,
    val expectedMinutes: Int,
    val savedMinutes: Int,
    val nowHour: Double,
    val lockEndHour: Double,
    val todayHourly: List<Int>,
    val usualHourly: List<Double>,
) {
    val afterMinutes: Int get() = expectedMinutes - savedMinutes
    /** Fewer than one minute saved reads as "변화 없음". */
    val changes: Boolean get() = savedMinutes >= 1
}

object LockProjections {
    fun project(todayHourly: List<Int>, usualHourly: List<Double>, nowHour: Double, minutes: Int): LockProjection {
        val hf = nowHour.coerceIn(0.0, 24.0)
        val cur = floor(hf).toInt()
        val end = min(24.0, hf + minutes / 60.0)
        var past = 0.0
        var rest = 0.0
        var saved = 0.0
        for (i in 0 until 24) {
            val a = todayHourly.getOrElse(i) { 0 }.toDouble()
            val p = usualHourly.getOrElse(i) { 0.0 }
            val after = max(0.0, (i + 1).toDouble() - max(i.toDouble(), hf))
            val overlap = max(0.0, min((i + 1).toDouble(), end) - max(i.toDouble(), hf))
            if (i < cur) past += a else if (i == cur) past += a * (hf - i)
            rest += p * after
            saved += p * overlap
        }
        return LockProjection(
            pastMinutes = past.roundToInt(),
            expectedMinutes = (past + rest).roundToInt(),
            savedMinutes = saved.roundToInt(),
            nowHour = hf,
            lockEndHour = end,
            todayHourly = List(24) { todayHourly.getOrElse(it) { 0 } },
            usualHourly = List(24) { usualHourly.getOrElse(it) { 0.0 } },
        )
    }

    /**
     * The usual use for the rest of today: what was used yesterday after this time of day, spread evenly
     * over the hours left. Without yesterday's data the pattern is empty (the card then says 변화 없음).
     */
    fun usualPattern(yesterdayTotalMs: Long?, yesterdaySameTimeMs: Long, nowHour: Double): List<Double> {
        if (yesterdayTotalMs == null) return List(24) { 0.0 }
        val restMinutes = max(0L, yesterdayTotalMs - yesterdaySameTimeMs) / 60_000.0
        val hoursLeft = 24.0 - nowHour.coerceIn(0.0, 24.0)
        if (hoursLeft <= 0.0 || restMinutes <= 0.0) return List(24) { 0.0 }
        val rate = restMinutes / hoursLeft
        val cur = floor(nowHour).toInt()
        return List(24) { if (it >= cur) rate else 0.0 }
    }
}
