package pony.tothemoon.focusguard.ui.components

import org.junit.Assert.assertEquals
import org.junit.Test
import pony.tothemoon.focusguard.ui.components.HoldGesture.Phase

/** The hold button's timing, without Compose: press, moves, frames and release at given milliseconds. */
class HoldGestureTest {
    private val w = 300f
    private val h = 56f
    private val slop = 16f
    private fun pressed(holdMs: Long, atMs: Long = 1_000L) = HoldGesture(holdMs, slop).apply { press(atMs, 150f, 28f, w, h) }

    @Test
    fun `1200ms 버튼은 1800ms 동안 누르면 정확히 1200ms에 끝난다`() {
        val g = pressed(1_200L)
        assertEquals(Phase.HOLDING, g.frame(1_000L + 1_199L))
        assertEquals(Phase.DONE, g.frame(1_000L + 1_200L))
        // Done is final: holding on to 1.8 s and letting go changes nothing.
        assertEquals(Phase.DONE, g.release(1_000L + 1_800L))
        assertEquals(1f, g.progress(1_000L + 1_800L))
        assertEquals(Phase.DONE, g.press(5_000L, 150f, 28f, w, h))
    }

    @Test
    fun `2초 버튼은 정확히 2초에 끝난다`() {
        val g = pressed(2_000L)
        assertEquals(0f, g.progress(1_000L))
        assertEquals(0.25f, g.progress(1_500L))
        assertEquals(0.5f, g.progress(2_000L))
        assertEquals(Phase.HOLDING, g.frame(2_999L))
        assertEquals(Phase.DONE, g.frame(3_000L))
        assertEquals(1f, g.progress(3_000L))
        // A zero hold never divides by zero.
        assertEquals(0f, HoldGesture(0L, slop).apply { press(1_000L, 150f, 28f, w, h) }.progress(1_000L))
    }

    @Test
    fun `누르는 동안 손가락이 조금 움직여도 처음부터 다시 하지 않는다`() {
        val g = pressed(1_200L)
        // Small moves inside, then on each edge within the slop margin.
        for ((i, p) in listOf(152f to 30f, 160f to 20f, -slop to 28f, w + slop to 28f, 150f to -slop, 150f to h + slop).withIndex()) {
            assertEquals("move $i", Phase.HOLDING, g.move(1_100L + i * 100L, p.first, p.second))
        }
        assertEquals(0.5f, g.progress(1_600L))
        assertEquals(Phase.DONE, g.move(2_200L, 150f, 28f))
    }

    @Test
    fun `손가락이 버튼 밖으로 크게 벗어나면 누르기를 취소한다`() {
        for ((x, y) in listOf(-slop - 1f to 28f, w + slop + 1f to 28f, 150f to -slop - 1f, 150f to h + slop + 1f)) {
            val g = pressed(1_200L)
            assertEquals("($x,$y)", Phase.CANCELED, g.move(1_500L, x, y))
            assertEquals(Phase.CANCELED, g.frame(2_500L))
            assertEquals(Phase.CANCELED, g.release(2_600L))
            assertEquals(0f, g.progress(2_600L))
        }
        assertEquals(Phase.CANCELED, HoldGesture(1_200L, slop).press(1_000L, w + slop + 1f, 28f, w, h))
        // The pointer vanished (cancelled by the system): no hold, whatever the time.
        val lost = pressed(1_200L)
        assertEquals(Phase.CANCELED, lost.cancel())
        assertEquals(Phase.CANCELED, lost.release(9_000L))
        assertEquals(Phase.DONE, pressed(1_200L).apply { frame(2_200L) }.cancel())
    }

    @Test
    fun `시간이 되기 전에 손을 떼면 끝나지 않고 다시 누르면 처음부터 잰다`() {
        val g = pressed(1_200L)
        assertEquals(Phase.CANCELED, g.release(1_800L))
        assertEquals(Phase.CANCELED, g.frame(2_300L))
        g.press(5_000L, 150f, 28f, w, h)
        assertEquals(Phase.HOLDING, g.frame(6_199L))
        assertEquals(Phase.DONE, g.frame(6_200L))
        // Before any press there is nothing to finish.
        val idle = HoldGesture(1_200L, slop)
        assertEquals(Phase.IDLE, idle.frame(10_000L))
        assertEquals(Phase.IDLE, idle.release(10_000L))
    }

    @Test
    fun `화면이 한 번도 안 그려져도 시간이 지난 뒤 손을 떼면 끝난 것으로 본다`() {
        assertEquals(Phase.DONE, pressed(1_200L).release(1_000L + 1_300L))
        assertEquals(Phase.DONE, pressed(1_200L).release(1_000L + 1_200L))
        assertEquals(Phase.CANCELED, pressed(1_200L).release(1_000L + 1_199L))
        // With no frame the fill still stops at full.
        assertEquals(1f, pressed(1_200L).progress(1_000L + 5_000L))
    }
}
