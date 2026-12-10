package pony.tothemoon.focusguard.ui.screens.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import pony.tothemoon.core.safety.EmergencyUnlockSettings
import pony.tothemoon.core.safety.EmergencyUnlockState

class LockOverlayDisplayTest {
    @Test
    fun `emergency off hides the hold button and shows the settings hint`() {
        val control = LockOverlayDisplay.control(EmergencyUnlockSettings(enabled = false))
        assertTrue(control is EmergencyControl.Off)
        control as EmergencyControl.Off
        assertEquals("긴급 해제를 꺼 두었어요", control.line)
        assertEquals("(설정에서 켤 수 있어요)", control.hint)
    }

    @Test
    fun `emergency on shows the hold-to-unlock button`() {
        val control = LockOverlayDisplay.control(EmergencyUnlockSettings(enabled = true))
        assertEquals(EmergencyControl.Hold(holdMs = 1_200L, label = "길게 눌러 일찍 풀기"), control)
    }

    @Test
    fun `emergency call, phone and alarm are offered whatever the settings`() {
        val expected = listOf(AlwaysOpen.EMERGENCY_CALL, AlwaysOpen.PHONE, AlwaysOpen.ALARM)
        for (enabled in listOf(true, false)) {
            for (waiting in listOf(true, false)) {
                assertEquals(expected, LockOverlayDisplay.alwaysOpen(EmergencyUnlockSettings(enabled = enabled), waiting))
            }
        }
        assertEquals(listOf("긴급전화", "전화", "알람"), expected.map { it.label })
    }

    @Test
    fun `a running wait shows the countdown and a way back to focus`() {
        val w = LockOverlayDisplay.waitScreen(EmergencyUnlockState.Waiting(remainingMs = (29 * 60 + 40) * 1000L), waitMinutes = 30)
        assertEquals("29:40", w.clock)
        assertEquals("30분이 지나면 풀려요", w.line)
        assertEquals("계속 집중하기", w.action)
        assertEquals(false, w.ready)
        assertEquals("30분", w.chip)
    }

    @Test
    fun `a finished wait offers to unlock`() {
        val w = LockOverlayDisplay.waitScreen(EmergencyUnlockState.Ready, waitMinutes = 30)
        assertTrue(w.ready)
        assertEquals("지금 풀기", w.action)
        assertEquals("0:00", w.clock)
    }

    @Test
    fun `the lock countdown uses minutes and seconds under an hour and hours above`() {
        assertEquals("42:17", LockOverlayDisplay.countdown((42 * 60 + 17) * 1000L))
        assertEquals("1:02:03", LockOverlayDisplay.countdown((3600 + 2 * 60 + 3) * 1000L))
        assertEquals("0:00", LockOverlayDisplay.countdown(-5L))
    }

    @Test
    fun `잠금이 대기보다 먼저 끝나면 대기 화면은 잠금이 끝나는 시각을 말한다`() {
        val w = LockOverlayDisplay.waitScreen(
            EmergencyUnlockState.Waiting(remainingMs = 30 * 60_000L), waitMinutes = 30,
            lockRemainingMs = 11 * 60_000L, lockEndClock = "오후 4:41",
        )
        assertEquals("오후 4:41에 잠금이 끝나요", w.line)
        assertEquals("11:00", w.clock)
        // The bar empties with the clock it sits under: 11 of the 30 wait minutes.
        assertEquals(11f / 30f, w.fill, 1e-6f)
        assertEquals("계속 집중하기", w.action)
        assertEquals(false, w.ready)
        // Past midnight the end clock keeps its 내일.
        val late = LockOverlayDisplay.waitScreen(
            EmergencyUnlockState.Waiting(remainingMs = 30 * 60_000L), waitMinutes = 30,
            lockRemainingMs = 10 * 60_000L - 1, lockEndClock = "내일 오전 12:10",
        )
        assertEquals("내일 오전 12:10에 잠금이 끝나요", late.line)
        assertEquals("10:00", late.clock)
    }

    @Test
    fun `대기가 잠금보다 먼저 끝나면 대기 화면은 기다리는 시간을 말한다`() {
        val waiting = EmergencyUnlockState.Waiting(remainingMs = (29 * 60 + 40) * 1000L)
        val w = LockOverlayDisplay.waitScreen(waiting, waitMinutes = 30, lockRemainingMs = 2 * 3_600_000L, lockEndClock = "오후 6:30")
        assertEquals("30분이 지나면 풀려요", w.line)
        assertEquals("29:40", w.clock)
        assertEquals((29 * 60 + 40) / 1800f, w.fill, 1e-6f)
        // Both end together: the wait is what the person is waiting for.
        val tie = LockOverlayDisplay.waitScreen(waiting, waitMinutes = 30, lockRemainingMs = waiting.remainingMs, lockEndClock = "오후 4:41")
        assertEquals("30분이 지나면 풀려요", tie.line)
        // A finished wait says so, whatever the lock does.
        val ready = LockOverlayDisplay.waitScreen(EmergencyUnlockState.Ready, waitMinutes = 30, lockRemainingMs = 60_000L, lockEndClock = "오후 4:41")
        assertEquals("기다림이 끝났어요", ready.line)
        assertEquals("0:00", ready.clock)
        assertEquals(0f, ready.fill)
        // No end clock (unknown): keep the wait copy rather than print a blank time.
        val noClock = LockOverlayDisplay.waitScreen(waiting, waitMinutes = 30, lockRemainingMs = 60_000L, lockEndClock = null)
        assertEquals("30분이 지나면 풀려요", noClock.line)
        assertEquals("29:40", noClock.clock)
    }
}
