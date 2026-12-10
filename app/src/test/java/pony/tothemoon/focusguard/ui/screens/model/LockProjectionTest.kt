package pony.tothemoon.focusguard.ui.screens.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LockProjectionTest {
    private fun today(vararg used: Pair<Int, Int>): List<Int> = List(24) { h -> used.firstOrNull { it.first == h }?.second ?: 0 }
    private fun usualFrom(hour: Int, perHour: Double): List<Double> = List(24) { if (it >= hour) perHour else 0.0 }

    @Test
    fun `locking removes the usual use inside the lock window from today's expected total`() {
        val p = LockProjections.project(today(10 to 60, 15 to 60), usualFrom(20, 30.0), nowHour = 20.0, minutes = 60)
        assertEquals(120, p.pastMinutes)
        assertEquals(240, p.expectedMinutes)
        assertEquals(30, p.savedMinutes)
        assertEquals(210, p.afterMinutes)
        assertTrue(p.changes)
    }

    @Test
    fun `a lock that runs past midnight only counts until midnight`() {
        val p = LockProjections.project(today(), usualFrom(0, 30.0), nowHour = 23.0, minutes = 120)
        assertEquals(24.0, p.lockEndHour, 0.0001)
        assertEquals(30, p.savedMinutes)
        assertEquals(30, p.expectedMinutes)
    }

    @Test
    fun `with no usual use the card says nothing changes`() {
        val p = LockProjections.project(today(9 to 40), List(24) { 0.0 }, nowHour = 14.5, minutes = 60)
        assertEquals(0, p.savedMinutes)
        assertFalse(p.changes)
        assertEquals(p.expectedMinutes, p.afterMinutes)
    }

    @Test
    fun `the usual pattern spreads yesterday's rest of day over the hours left`() {
        val usual = LockProjections.usualPattern(yesterdayTotalMs = 5 * 3_600_000L, yesterdaySameTimeMs = 2 * 3_600_000L, nowHour = 21.0)
        assertEquals(60.0, usual[21], 0.0001)
        assertEquals(60.0, usual[22], 0.0001)
        assertEquals(60.0, usual[23], 0.0001)
        assertEquals(0.0, usual[20], 0.0001)
        assertEquals(List(24) { 0.0 }, LockProjections.usualPattern(null, 0L, 21.0))
    }
}
