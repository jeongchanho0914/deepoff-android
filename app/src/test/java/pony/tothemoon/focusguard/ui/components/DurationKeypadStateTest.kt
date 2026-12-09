package pony.tothemoon.focusguard.ui.components

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DurationKeypadStateTest {

    private fun DurationKeypadState.type(vararg keys: String): DurationKeypadState =
        keys.fold(this) { s, k -> if (k == "back") s.backspace() else s.press(k) }

    @Test
    fun `keypad digits enter from the right`() {
        val s = DurationKeypadState.open(30)
        assertEquals(1, s.type("1").totalMinutes)
        assertEquals(12, s.type("1", "2").totalMinutes)
        val after = s.type("1", "2", "5")
        assertEquals(85, after.totalMinutes)
        assertEquals(1, after.hours)
        assertEquals(25, after.minutes)
    }

    @Test
    fun `the first digit replaces the starting value`() {
        val s = DurationKeypadState.open(120)
        assertEquals(120, s.totalMinutes)
        assertEquals(4, s.type("4").totalMinutes)
    }

    @Test
    fun `minutes above 59 roll over into hours`() {
        val s = DurationKeypadState.open(0).type("9", "0")
        assertEquals(90, s.totalMinutes)
        assertEquals(1, s.hours)
        assertEquals(30, s.minutes)
        assertEquals("1시간 30분", formatDuration(s.totalMinutes))
    }

    @Test
    fun `backspace removes the last digit and on a fresh keypad clears it`() {
        assertEquals(0, DurationKeypadState.open(45).backspace().totalMinutes)
        assertEquals(12, DurationKeypadState.open(45).type("1", "2", "5", "back").totalMinutes)
        assertEquals(0, DurationKeypadState.open(45).type("1", "back", "back").totalMinutes)
    }

    @Test
    fun `the keypad keeps at most four digits and ignores leading zeros`() {
        val s = DurationKeypadState.open(10).type("0", "0", "1", "2", "3", "4", "5")
        assertEquals("1234", s.digits)
        assertEquals(12 * 60 + 34, s.totalMinutes)
        assertEquals("100", DurationKeypadState.open(10).type("1", "00").digits)
    }

    @Test
    fun `values outside the range disable confirm with the reason`() {
        val zero = DurationKeypadState.open(30).type("0")
        assertFalse(zero.canConfirm)
        assertEquals("1분 이상으로 정해 주세요", zero.error)

        val tooLong = DurationKeypadState.open(30).type("1", "2", "0", "1")
        assertEquals(721, tooLong.totalMinutes)
        assertFalse(tooLong.canConfirm)
        assertEquals("12시간까지만 정할 수 있어요", tooLong.error)

        val max = DurationKeypadState.open(30).type("1", "2", "0", "0")
        assertTrue(max.canConfirm)
        assertNull(max.error)

        val wait = DurationKeypadState.open(30, minMinutes = 5, maxMinutes = 180).type("4")
        assertEquals("5분 이상으로 정해 주세요", wait.error)
    }

    @Test
    fun `a quick chip sets the value and the next digit appends`() {
        val chip = DurationKeypadState.open(30).chip(90)
        assertEquals(90, chip.totalMinutes)
        assertEquals("130", chip.digits)
        val appended = chip.press("5")
        assertEquals("1305", appended.digits)
        assertEquals(13 * 60 + 5, appended.totalMinutes)
    }
}
