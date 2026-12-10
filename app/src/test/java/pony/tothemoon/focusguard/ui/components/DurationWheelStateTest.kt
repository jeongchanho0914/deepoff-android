package pony.tothemoon.focusguard.ui.components

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.sin

/** docs/specs/wheel-dialer.feature — 시간 휠로 잠글 시간을 정하고 최대 24시간까지 잠가요. */
class DurationWheelStateTest {

    private fun lock(h: Int, m: Int) = DurationWheelState(h, m, minMinutes = 1, maxMinutes = 1440)

    @Test
    fun `잠그기 직접은 1분부터 24시간까지 고를 수 있다`() {
        val s = DurationWheelState.open(45, minMinutes = 1, maxMinutes = DurationWheelState.LOCK_MAX_MINUTES)
        assertEquals(0, s.hours)
        assertEquals(45, s.minutes)
        assertEquals(25, s.hourCount) // 0…24
        assertTrue(lock(24, 0).canConfirm)
        assertNull(lock(24, 0).error)
        assertTrue(lock(0, 1).canConfirm)
        assertFalse(lock(24, 1).canConfirm)
        assertEquals("24시간까지만 정할 수 있어요", lock(24, 1).error)
        // Opening clamps a stored value into the range.
        assertEquals(1440, DurationWheelState.open(5000, 1, 1440).totalMinutes)
        assertEquals(1, DurationWheelState.open(0, 1, 1440).totalMinutes)
    }

    @Test
    fun `24시간을 고르면 분은 00으로 돌아간다`() {
        val settled = lock(24, 30).settled()
        assertEquals(24, settled.hours)
        assertEquals(0, settled.minutes)
        assertEquals(1440, settled.totalMinutes)
        // Generally the minutes settle to max − hours·60: with a 1시간 30분 maximum, 1:45 settles to 1:30.
        assertEquals(30, DurationWheelState(1, 45, minMinutes = 1, maxMinutes = 90).settled().minutes)
        // Within the range nothing moves.
        assertEquals(lock(23, 59), lock(23, 59).settled())
        // The hours wheel itself stops at 24.
        assertEquals(24, lock(0, 0).withHours(30).hours)
        assertEquals(0, lock(5, 0).withHours(-2).hours)
    }

    @Test
    fun `0시간 0분이면 완료를 누를 수 없고 이유를 보여준다`() {
        val zero = lock(0, 0)
        assertFalse(zero.canConfirm)
        assertEquals("0분은 정할 수 없어요 · 1분 이상", zero.error)
        assertTrue(DurationWheelState(0, 0, minMinutes = 0, maxMinutes = 60).canConfirm)
    }

    @Test
    fun `긴급 대기 직접은 5분부터 3시간까지다`() {
        val wait = DurationWheelState.open(45, minMinutes = 5, maxMinutes = 180)
        assertEquals(4, wait.hourCount) // 0…3
        val four = wait.withHours(0).withMinutes(4)
        assertFalse(four.canConfirm)
        assertEquals("5분 이상으로 정해 주세요", four.error)
        assertTrue(wait.withHours(0).withMinutes(5).canConfirm)
        val over = wait.withHours(3).withMinutes(30)
        assertEquals("3시간까지만 정할 수 있어요", over.error)
        assertEquals(180, over.settled().totalMinutes)
    }

    @Test
    fun `목표 시트는 12시간을 넘길 수 없다`() {
        val goal = DurationWheelState.open(180, minMinutes = 10, maxMinutes = DurationWheelState.GOAL_MAX_MINUTES)
        assertEquals(13, goal.hourCount) // 0…12
        assertEquals(720, goal.withHours(12).withMinutes(30).settled().totalMinutes)
        assertEquals(720, DurationWheelState.open(960, 10, DurationWheelState.GOAL_MAX_MINUTES).totalMinutes)
    }

    @Test
    fun `분 휠은 59 다음에 00으로 돌아간다`() {
        assertEquals(0, WheelMath.wrap(60, 60))
        assertEquals(59, WheelMath.wrap(-1, 60))
        assertEquals(1, WheelMath.wrap(121, 60))
        assertEquals(0, lock(1, 59).withMinutes(60).minutes)
        assertEquals(59, lock(1, 0).withMinutes(-1).minutes)
        // Chips turn the minutes wheel the short way round.
        assertEquals(10, WheelMath.shortestDelta(from = 55, to = 5, count = 60))
        assertEquals(-10, WheelMath.shortestDelta(from = 5, to = 55, count = 60))
        assertEquals(30, WheelMath.shortestDelta(from = 0, to = 30, count = 60))
        assertEquals(0, WheelMath.shortestDelta(from = 7, to = 7, count = 60))
    }

    @Test
    fun `시간 휠은 끝에서 멈추고 고무줄처럼 늘어난다`() {
        assertEquals(-0.35f, WheelMath.rubberBand(-1f, count = 25, loop = false), 1e-4f)
        assertEquals(24.7f, WheelMath.rubberBand(26f, count = 25, loop = false), 1e-4f)
        assertEquals(12.5f, WheelMath.rubberBand(12.5f, count = 25, loop = false), 1e-4f)
        assertEquals(-3f, WheelMath.rubberBand(-3f, count = 60, loop = true), 1e-4f)
        assertEquals(24, WheelMath.snapTarget(26f, 0f, count = 25, loop = false, reduceMotion = false))
        assertEquals(0, WheelMath.snapTarget(-1f, 0f, count = 25, loop = false, reduceMotion = false))
        assertEquals(24, WheelMath.clampIndex(30, count = 25, loop = false))
        assertEquals(30, WheelMath.clampIndex(30, count = 60, loop = true))
    }

    @Test
    fun `손을 떼면 속도만큼 더 가서 가장 가까운 칸에 멈춘다`() {
        // 2.4 + 0.01 items/ms · 380 ms = 6.2 → 6
        assertEquals(6, WheelMath.snapTarget(2.4f, 0.01f, count = 25, loop = false, reduceMotion = false))
        assertEquals(-2, WheelMath.snapTarget(2.4f, -0.012f, count = 60, loop = true, reduceMotion = false))
        assertEquals(0, WheelMath.snapTarget(2.4f, -0.012f, count = 25, loop = false, reduceMotion = false))
        assertEquals(3, WheelMath.snapTarget(2.6f, 0f, count = 25, loop = false, reduceMotion = false))
        assertEquals(220, WheelMath.settleDurationMs(from = 3f, to = 3))
        assertEquals(420, WheelMath.settleDurationMs(from = 0f, to = 4)) // √4 · 210
        assertEquals(1100, WheelMath.settleDurationMs(from = 0f, to = 59))
    }

    @Test
    fun `동작 줄이기를 켜면 던지지 않고 가장 가까운 칸으로만 맞춘다`() {
        assertEquals(2, WheelMath.snapTarget(2.4f, 0.05f, count = 25, loop = false, reduceMotion = true))
        assertEquals(3, WheelMath.snapTarget(2.6f, -0.05f, count = 60, loop = true, reduceMotion = true))
    }

    @Test
    fun `이웃 숫자를 누르면 그 칸으로 간다`() {
        val r = WheelMath.radius(54f)
        fun dyFor(items: Int) = (r * sin(items * WheelMath.ITEM_DEGREES * PI / 180)).toFloat()
        assertEquals(0, WheelMath.tapSteps(0f, r))
        assertEquals(0, WheelMath.tapSteps(dyFor(1) * 0.4f, r))
        assertEquals(1, WheelMath.tapSteps(dyFor(1), r))
        assertEquals(-1, WheelMath.tapSteps(-dyFor(1), r))
        assertEquals(2, WheelMath.tapSteps(dyFor(2), r))
        assertEquals(-2, WheelMath.tapSteps(-dyFor(2), r))
        // A tap past the drum's edge still lands on a real item.
        assertEquals(4, WheelMath.tapSteps(r * 5, r))
    }

    @Test
    fun `이웃 숫자는 작아지고 가장자리로 갈수록 흐려진다`() {
        assertEquals(1f, WheelMath.itemScale(0f), 1e-6f)
        assertEquals(0.58f, WheelMath.itemScale(1f), 1e-6f) // 56 · 0.58 ≈ 33
        assertEquals(0.58f, WheelMath.itemScale(-1f), 1e-6f)
        assertEquals(0.79f, WheelMath.itemScale(0.5f), 1e-6f)
        assertEquals(0.48f, WheelMath.itemScale(2f), 1e-6f)
        assertEquals(0.43f, WheelMath.itemScale(3f), 1e-6f)
        assertEquals(0.43f, WheelMath.itemScale(4f), 1e-6f)
        assertEquals(1f, WheelMath.itemAlpha(0f), 1e-6f)
        assertEquals(0.8861f, WheelMath.itemAlpha(1f), 1e-3f) // cos 22° ^ 1.6 = 0.92718 ^ 1.6
        assertEquals(0f, WheelMath.itemAlpha(4.5f), 1e-6f) // 99°: behind the drum
    }

    @Test
    fun `칩을 누르면 두 휠이 그 값으로 간다`() {
        assertEquals(listOf(30, 60, 120, 1440), DurationWheelState.LOCK_CHIPS)
        val day = lock(0, 45).chip(1440)
        assertEquals(24, day.hours)
        assertEquals(0, day.minutes)
        assertTrue(day.isChipSelected(1440))
        assertFalse(day.isChipSelected(120))
        val ninety = lock(0, 45).chip(90)
        assertEquals(1, ninety.hours)
        assertEquals(30, ninety.minutes)
        assertEquals("하루", DurationWheelState.chipLabel(1440))
        assertEquals("2시간", DurationWheelState.chipLabel(120))
        assertEquals("30분", DurationWheelState.chipLabel(30))
    }

    @Test
    fun `휠이 지나가는 숫자는 고른 값을 바꾸지 않는다`() {
        // 0:45 → 하루. Only settled or outside values reach the sheet state; the numbers passed stay live.
        var state = DurationWheelState.open(45, maxMinutes = DurationWheelState.LOCK_MAX_MINUTES)
        val hours = WheelGoal(state.hourCount, loop = false, start = state.hours)
        val minutes = WheelGoal(DurationWheelState.MINUTE_COUNT, loop = true, start = state.minutes)
        state = state.chip(1440)
        assertEquals(24, hours.stepsTo(state.hours))
        assertEquals(15, minutes.stepsTo(state.minutes)) // 45 → 00 forward through 59
        hours.aim(hours.target + 24)
        minutes.aim(minutes.target + 15)
        // The settle reports the number on screen: 00, not item 60 of the loop.
        assertEquals(60, minutes.target)
        assertEquals(0, minutes.value)
        assertEquals(24, hours.value)
        // The wheels pass 1, 2 and 46, 47: the state they follow is still 24:00, so nothing turns them back.
        assertEquals(24 * 60, state.totalMinutes)
        assertEquals(0, hours.stepsTo(state.hours))
        assertEquals(0, minutes.stepsTo(state.minutes))
        // Each settle comes back as the same value: no new move.
        state = state.withHours(hours.value).settled().withMinutes(minutes.value).settled()
        assertEquals(24 * 60, state.totalMinutes)
        assertEquals(0, hours.stepsTo(state.hours))
        assertEquals(0, minutes.stepsTo(state.minutes))

        // A fast fling stops at 24 with the minutes at 51: the settle fixes them to 00 and that wheel follows.
        var flung = DurationWheelState(hours = 22, minutes = 51)
        val m = WheelGoal(DurationWheelState.MINUTE_COUNT, loop = true, start = 51)
        flung = flung.withHours(24).settled()
        assertEquals(0, flung.minutes)
        assertEquals(9, m.stepsTo(flung.minutes))
        assertEquals(0, WheelMath.wrap(m.aim(m.target + 9), DurationWheelState.MINUTE_COUNT))
        assertEquals(0, m.stepsTo(flung.minutes))
        // The hour wheel never runs past its ends.
        assertEquals(24, WheelGoal(25, loop = false, start = 20).aim(30))
    }

    @Test
    fun `24시간에서 분 휠을 돌려도 분은 00으로 돌아간다`() {
        var state = DurationWheelState(hours = 24, minutes = 0)
        val minutes = WheelGoal(DurationWheelState.MINUTE_COUNT, loop = true, start = 0)
        // The wheel aims at 20 and hands it to the state at once; the 24-hour rule sends it back to 00.
        val seen = minutes.aim(20).let { minutes.aims }
        state = state.withMinutes(minutes.value).settled()
        assertEquals(0, state.minutes)
        // The value did not change, yet the aim asks for a new check: the wheel must go back 20 items.
        assertEquals(-20, minutes.stepsTo(state.minutes, seen))
        // ↑ (one item) the same way.
        minutes.aim(minutes.target - 20)
        val up = minutes.aim(minutes.target + 1).let { minutes.aims }
        state = state.withMinutes(minutes.value).settled()
        assertEquals(-1, minutes.stepsTo(state.minutes, up))
    }

    @Test
    fun `도는 중에 누른 칩과 완료는 휠이 가는 값을 쓴다`() {
        var state = DurationWheelState.open(120, maxMinutes = DurationWheelState.LOCK_MAX_MINUTES)
        val hours = WheelGoal(state.hourCount, loop = false, start = state.hours)
        // A fling aims at 6: the state takes 6:00 before the wheel arrives, so 완료 would confirm 6시간.
        hours.aim(6)
        state = state.withHours(hours.value).settled()
        assertEquals(360, state.totalMinutes)
        assertTrue(state.canConfirm)
        // 2시간 while it turns is a change again, and the wheel is sent back.
        state = state.chip(120)
        assertEquals(-4, hours.stepsTo(state.hours, hours.aims))
    }

    @Test
    fun `늦게 온 확인은 새로 겨눈 휠을 되돌리지 않는다`() {
        val hours = WheelGoal(25, loop = false, start = 2)
        hours.aim(6)
        val first = hours.aims
        hours.aim(9)
        // A check for the first aim arrives after the second: it does nothing (the second one's check follows).
        assertEquals(0, hours.stepsTo(6, first))
        assertEquals(0, hours.stepsTo(9, hours.aims))
        assertEquals(-3, hours.stepsTo(6, hours.aims))
        assertEquals(first + 1, hours.aims)
    }

    @Test
    fun `휠 읽어주기는 2시간처럼 단위를 붙여 읽는다`() {
        assertEquals("2시간", WheelMath.valueText(2, "시간"))
        assertEquals("40분", WheelMath.valueText(40, "분"))
        // TalkBack up/down moves one item: 0…n-1 with n-2 inner steps is a step of exactly 1.
        assertEquals(23, WheelMath.accessibilitySteps(count = 25))
        assertEquals(58, WheelMath.accessibilitySteps(count = 60))
        assertEquals(0, WheelMath.accessibilitySteps(count = 1))
    }
}
