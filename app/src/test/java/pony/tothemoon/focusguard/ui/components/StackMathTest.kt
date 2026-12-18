package pony.tothemoon.focusguard.ui.components

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.assertFalse
import org.junit.Test
import kotlin.math.abs

class StackMathTest {

    @Test
    fun `swiping the front card sends it to the back`() {
        val order = listOf("A", "B", "C", "D")
        assertEquals(listOf("B", "C", "D", "A"), CardStackMath.swap(order))
        assertEquals(listOf("D", "A", "B", "C"), CardStackMath.bringToFront(order, "D"))
        assertEquals(order, CardStackMath.bringToFront(order, "Z"))
        assertEquals(listOf("A"), CardStackMath.swap(listOf("A")))
        assertEquals(emptyList<String>(), CardStackMath.swap(emptyList<String>()))
    }

    @Test
    fun `release decides between swap and spring back`() {
        val swap = CardStackMath.Release.SWAP
        val back = CardStackMath.Release.SPRING_BACK
        assertEquals("tap", swap, CardStackMath.release(dx = 3f, dy = 2f, durationMs = 120, cancelled = false))
        assertEquals("long drag", swap, CardStackMath.release(dx = 71f, dy = 0f, durationMs = 900, cancelled = false))
        assertEquals("quick fling", swap, CardStackMath.release(dx = 30f, dy = 0f, durationMs = 40, cancelled = false))
        assertEquals("slow short drag", back, CardStackMath.release(dx = 30f, dy = 0f, durationMs = 400, cancelled = false))
        assertEquals("quick but tiny", back, CardStackMath.release(dx = 20f, dy = 0f, durationMs = 10, cancelled = false))
        assertEquals("cancel never swaps", back, CardStackMath.release(dx = 200f, dy = 0f, durationMs = 50, cancelled = true))
        assertEquals("cancelled tap", back, CardStackMath.release(dx = 0f, dy = 0f, durationMs = 50, cancelled = true))
    }

    @Test
    fun `drag tilt never exceeds 8 degrees and the card stays near its slot`() {
        for (dx in listOf(-5000f, -400f, -60f, 0f, 35f, 160f, 9000f)) for (dy in listOf(-3000f, -80f, 0f, 50f, 700f)) {
            val p = CardStackMath.drag(dx, dy)
            assertTrue("rotX ${p.rotationX}", abs(p.rotationX) <= 8f)
            assertTrue("rotY ${p.rotationY}", abs(p.rotationY) <= 8f)
            assertTrue("x ${p.x}", abs(p.x) <= 26f)
            assertTrue("y ${p.y}", abs(p.y) <= 40f)
            assertTrue(p.progress in 0f..1f)
            assertTrue(p.scale in 0.96f..1f)
        }
        val still = CardStackMath.drag(0f, 0f)
        assertEquals(0f, still.x)
        assertEquals(1f, still.scale)
    }

    @Test
    fun `back cards step down, darken and the fourth fades out`() {
        val s = (0..4).map { CardStackMath.slot(it.toFloat()) }
        assertEquals(listOf(0f, 16f, 32f, 48f, 48f), s.map { it.y })
        assertEquals(1f, s[0].brightness, 1e-6f)
        assertEquals(0.86f, s[1].brightness, 1e-6f)
        assertEquals(0.72f, s[2].brightness, 1e-6f)
        assertEquals(1f, s[2].alpha)
        assertEquals(0f, s[3].alpha)
        assertEquals(0f, s[4].alpha)
        assertEquals(0.5f, CardStackMath.slot(2.5f).alpha, 1e-6f)
        assertTrue("deeper cards are smaller", s[1].scale < s[0].scale && s[2].scale < s[1].scale)
    }

    @Test
    fun `toast stack offsets match the stacked and open formulas`() {
        val n = 3
        val stacked = (0 until n).map { ToastStackMath.place(it, n, open = false) }
        assertEquals(listOf(28f, 14f, 0f), stacked.map { it.y })
        assertEquals(listOf(1f, 0.95f, 0.9f), stacked.map { it.scale })
        val open = (0 until n).map { ToastStackMath.place(it, n, open = true) }
        assertEquals(listOf(148f, 74f, 0f), open.map { it.y })
        assertEquals(listOf(1f, 1f, 1f), open.map { it.scale })
        assertEquals(64f + 2 * 14f, ToastStackMath.height(n, open = false))
        assertEquals(3 * 64f + 2 * 10f, ToastStackMath.height(n, open = true))
        assertEquals(0f, ToastStackMath.place(3, 4, open = false).alpha)
    }

    @Test
    fun `scrolling inside an overflowing card never swaps it`() {
        // A drag the card's own scroll took first cancels the card gesture, whatever the distance.
        assertTrue(CardStackMath.gestureCancelled(upConsumed = false, childScrolled = true))
        assertTrue(CardStackMath.gestureCancelled(upConsumed = true, childScrolled = false))
        assertFalse(CardStackMath.gestureCancelled(upConsumed = false, childScrolled = false))
        val scrolled = CardStackMath.gestureCancelled(upConsumed = false, childScrolled = true)
        assertEquals(CardStackMath.Release.SPRING_BACK, CardStackMath.release(dx = 2f, dy = 3f, durationMs = 300, cancelled = scrolled))
        // A plain tap and a long drag of the card still swap.
        val plain = CardStackMath.gestureCancelled(upConsumed = false, childScrolled = false)
        assertEquals(CardStackMath.Release.SWAP, CardStackMath.release(dx = 2f, dy = 3f, durationMs = 120, cancelled = plain))
        assertEquals(CardStackMath.Release.SWAP, CardStackMath.release(dx = 80f, dy = 0f, durationMs = 900, cancelled = plain))
        // The card stack records a move its child consumed and uses it on release.
        val stack = java.io.File("src/main/java/pony/tothemoon/focusguard/ui/components/CardStack.kt").readText()
        assertTrue(stack.contains("if (change.isConsumed) childScrolled = true"))
        assertTrue(stack.contains("cancelled = CardStackMath.gestureCancelled(change.isConsumed, childScrolled)"))
    }
}
