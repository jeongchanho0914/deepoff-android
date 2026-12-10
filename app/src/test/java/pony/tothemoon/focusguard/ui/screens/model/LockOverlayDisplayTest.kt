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
}
