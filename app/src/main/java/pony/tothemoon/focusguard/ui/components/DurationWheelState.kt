package pony.tothemoon.focusguard.ui.components

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * The value behind the 시간/분 wheel sheet (DESIGN.md "Wheel picker sheet", mockup `UI.DurSheet`).
 *
 * The hours wheel runs 0…⌊[maxMinutes]/60⌋ and stops at its ends; the minutes wheel runs 00–59 and loops.
 * While a wheel moves the total may pass [maxMinutes] (shown with its reason); when the wheels settle the
 * minutes go back to `max − hours·60`, so at 24시간 the minutes return to 00. Below [minMinutes] 완료 is
 * disabled with the reason (visible validation, no silent clamp).
 */
data class DurationWheelState(
    val hours: Int,
    val minutes: Int,
    val minMinutes: Int = 1,
    val maxMinutes: Int = LOCK_MAX_MINUTES,
) {
    val totalMinutes: Int get() = hours * 60 + minutes

    /** Items on the hours wheel (0…⌊max/60⌋). */
    val hourCount: Int get() = maxMinutes / 60 + 1

    /** The reason the value cannot be confirmed, in the app's voice, or null when it is valid. */
    val error: String?
        get() = when {
            totalMinutes == 0 && minMinutes > 0 -> "0분은 정할 수 없어요 · ${formatDuration(minMinutes)} 이상"
            totalMinutes < minMinutes -> "${formatDuration(minMinutes)} 이상으로 정해 주세요"
            totalMinutes > maxMinutes -> "${formatDuration(maxMinutes)}까지만 정할 수 있어요"
            else -> null
        }

    val canConfirm: Boolean get() = error == null

    fun withHours(h: Int): DurationWheelState = copy(hours = h.coerceIn(0, hourCount - 1))

    fun withMinutes(m: Int): DurationWheelState = copy(minutes = WheelMath.wrap(m, MINUTE_COUNT))

    /**
     * Where the wheels come to rest: past the maximum, the minutes go back to `max − hours·60`. Only the last
     * hour can pass the maximum ([withHours] stops at ⌊max/60⌋), so that is always 0…59.
     */
    fun settled(): DurationWheelState =
        if (totalMinutes > maxMinutes) copy(minutes = maxMinutes - hours * 60) else this

    /** A quick chip moves both wheels to [minutes]. */
    fun chip(minutes: Int): DurationWheelState = withHours(minutes / 60).withMinutes(minutes % 60)

    fun isChipSelected(minutes: Int): Boolean = totalMinutes == minutes

    companion object {
        const val MINUTE_COUNT = 60
        const val LOCK_MAX_MINUTES = 24 * 60
        const val GOAL_MAX_MINUTES = 12 * 60
        val LOCK_CHIPS = listOf(30, 60, 120, LOCK_MAX_MINUTES)

        fun open(valueMinutes: Int, minMinutes: Int = 1, maxMinutes: Int = LOCK_MAX_MINUTES): DurationWheelState {
            val v = valueMinutes.coerceIn(minMinutes, maxMinutes)
            return DurationWheelState(v / 60, v % 60, minMinutes, maxMinutes)
        }

        /** "하루" for 24시간, otherwise [formatDuration]. */
        fun chipLabel(minutes: Int): String = if (minutes == LOCK_MAX_MINUTES) "하루" else formatDuration(minutes)
    }
}

/** Pure geometry and motion of one wheel (DESIGN.md "Wheel picker sheet" → Geometry, Motion, Input). */
object WheelMath {
    /** Degrees between neighbouring items on the drum. */
    const val ITEM_DEGREES = 22f
    /** Past an end the hours wheel moves this fraction of the finger. */
    const val RUBBER_BAND = 0.35f
    /** A release projects the target this far ahead at the release velocity. */
    const val FLING_PROJECTION_MS = 380f
    const val MIN_SETTLE_MS = 220
    const val MAX_SETTLE_MS = 1100
    const val SETTLE_MS_PER_SQRT_ITEM = 210f

    fun wrap(index: Int, count: Int): Int = ((index % count) + count) % count

    fun clampIndex(index: Int, count: Int, loop: Boolean): Int = if (loop) index else index.coerceIn(0, count - 1)

    /** Drum radius for a row pitch: `pitch / sin 22°` (54 → ≈144). */
    fun radius(pitch: Float): Float = (pitch / sin(ITEM_DEGREES * PI / 180)).toFloat()

    /** A dragged position past either end of a non-looping wheel stretches at [RUBBER_BAND]. */
    fun rubberBand(position: Float, count: Int, loop: Boolean): Float = when {
        loop -> position
        position < 0f -> position * RUBBER_BAND
        position > count - 1 -> (count - 1) + (position - (count - 1)) * RUBBER_BAND
        else -> position
    }

    /** The item a release settles on: `position + velocity·380 ms`, rounded; reduce motion ignores the velocity. */
    fun snapTarget(position: Float, velocityItemsPerMs: Float, count: Int, loop: Boolean, reduceMotion: Boolean): Int {
        val projected = if (reduceMotion) position else position + velocityItemsPerMs * FLING_PROJECTION_MS
        return clampIndex(projected.roundToInt(), count, loop)
    }

    /** Ease-out time to travel from [from] to [to]: `√distance · 210`, kept within 220–1100 ms. */
    fun settleDurationMs(from: Float, to: Int): Int =
        (sqrt(abs(to - from)) * SETTLE_MS_PER_SQRT_ITEM).roundToInt().coerceIn(MIN_SETTLE_MS, MAX_SETTLE_MS)

    /** Signed steps from [from] to [to] on a looping wheel of [count], the short way round. */
    fun shortestDelta(from: Int, to: Int, count: Int): Int {
        val d = wrap(to - from, count)
        return if (d > count / 2) d - count else d
    }

    /** A tap [dyPx] from the wheel's centre lands on the item drawn there (the drum's arcsine). */
    fun tapSteps(dyPx: Float, radiusPx: Float): Int {
        val s = (dyPx / radiusPx).coerceIn(-0.99f, 0.99f)
        return (asin(s) * 180 / PI / ITEM_DEGREES).roundToInt()
    }

    /** Neighbour scale: 1 − .42·min(|off|,1) − .1·clamp(|off|−1, 0, 1.5), so a neighbour of 56 sp is ≈33 sp. */
    fun itemScale(offset: Float): Float {
        val o = abs(offset)
        return 1f - 0.42f * min(o, 1f) - 0.1f * (o - 1f).coerceIn(0f, 1.5f)
    }

    /** Opacity cos(a)^1.6 for an item [offset] rows from the centre. */
    fun itemAlpha(offset: Float): Float =
        max(0.0, cos(offset * ITEM_DEGREES * PI / 180)).pow(1.6).toFloat()

    /** TalkBack's value text: "2시간", "40분". */
    fun valueText(value: Int, unit: String): String = "$value$unit"

    /** Inner steps for a 0…count−1 range so one TalkBack adjustment moves exactly one item. */
    fun accessibilitySteps(count: Int): Int = (count - 2).coerceAtLeast(0)
}

/**
 * Where one wheel is heading, kept apart from the number under the centre. A wheel hands its target to the
 * owner the moment it aims (fling, tap, key, TalkBack), so the owner's value is always a target or an outside
 * change (a chip, the 24시간 fix), never a number passed on the way. Following passed numbers raced the move:
 * an older one arrived after a newer was passed and turned the wheel back, so a chip stopped two items in.
 *
 * Every aim bumps [aims]. The wheel re-checks the owner's value after each aim, even when the value did not
 * change (the 24시간 fix can keep 00 while the wheel aimed at 20), and a check made before a newer aim does
 * nothing: the newer aim's own check follows.
 */
class WheelGoal(private val count: Int, private val loop: Boolean, start: Int) {
    /** The whole item the wheel is heading to; not wrapped, so a looping wheel keeps its direction. */
    var target: Int = start
        private set

    /** Snapshot state, so an aim that leaves the owner's value unchanged still recomposes and re-checks. */
    var aims: Int by mutableIntStateOf(0)
        private set

    /** The number the target shows (0 until count). */
    val value: Int get() = WheelMath.wrap(target, count)

    /** Aims at [index] (clamped on a wheel that does not loop) and returns the new target. */
    fun aim(index: Int): Int {
        target = WheelMath.clampIndex(index, count, loop)
        aims++
        return target
    }

    /** Items to move so the wheel shows [value]; 0 when it already heads there or [seenAims] is out of date. */
    fun stepsTo(value: Int, seenAims: Int = aims): Int = when {
        seenAims != aims -> 0
        loop -> WheelMath.shortestDelta(this.value, value, count)
        else -> value - target
    }
}

/** `UI.dur`: 45 → "45분", 60 → "1시간", 90 → "1시간 30분". */
fun formatDuration(minutes: Int): String {
    val h = minutes / 60
    val r = minutes % 60
    return when {
        h == 0 -> "${minutes}분"
        r == 0 -> "${h}시간"
        else -> "${h}시간 ${r}분"
    }
}
