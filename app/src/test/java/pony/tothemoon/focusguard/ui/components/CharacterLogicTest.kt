package pony.tothemoon.focusguard.ui.components

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import pony.tothemoon.focusguard.ui.components.character.CharacterCatalog
import pony.tothemoon.focusguard.ui.components.character.EmotionStage
import pony.tothemoon.focusguard.ui.components.character.EmotionVisuals
import pony.tothemoon.focusguard.ui.components.character.EyeMath
import pony.tothemoon.focusguard.ui.components.character.TiltMapper
import pony.tothemoon.focusguard.ui.components.character.VeinSize

class CharacterLogicTest {

    @Test
    fun `emotion stage follows usage against the goal`() {
        val goal = 180
        assertEquals(0, EmotionStage.fromUsage(usedMinutes = 100, goalMinutes = goal, appGoalsOver = 0))
        assertEquals(1, EmotionStage.fromUsage(144, goal, 0))
        assertEquals(2, EmotionStage.fromUsage(180, goal, 0))
        assertEquals(3, EmotionStage.fromUsage(210, goal, 0))
        assertEquals(4, EmotionStage.fromUsage(240, goal, 0))
        assertEquals(4, EmotionStage.fromUsage(100, goal, appGoalsOver = 2))
        assertEquals("one app goal over is not enough for 폭발", 0, EmotionStage.fromUsage(100, goal, appGoalsOver = 1))
        assertEquals("edge: 59 minutes over is still 화남", 3, EmotionStage.fromUsage(239, goal, 0))
    }

    @Test
    fun `emotion visuals escalate with the stage`() {
        val v = (0..4).map { EmotionVisuals.forStage(it, reduceMotion = false) }
        for (i in 1..4) {
            assertTrue("warmth rises at $i", v[i].warmAlpha > v[i - 1].warmAlpha)
            assertTrue("breathing speeds up at $i", v[i].breathPeriodMs < v[i - 1].breathPeriodMs)
            assertTrue("eyes narrow at $i", v[i].eyeHeightScale < v[i - 1].eyeHeightScale)
            assertTrue("eyes slant more at $i", v[i].eyeTiltDeg > v[i - 1].eyeTiltDeg)
        }
        assertEquals(0f, v[2].trembleAmplitudeDp)
        assertTrue(v[3].trembleAmplitudeDp > 0f && v[4].trembleAmplitudeDp > v[3].trembleAmplitudeDp)
        assertTrue(v[2].shakeEveryMs > 0)
        assertTrue(v[3].steam && !v[4].steam)
        assertEquals(VeinSize.SMALL, v[3].vein)
        assertEquals(VeinSize.BIG, v[4].vein)
        assertTrue(v[4].flames && v[4].heatHaze && v[4].glow && v[4].whiteEyes)
        assertEquals(1100, v[4].bangPeriodMs)
        for (i in 0..3) assertFalse("no flames or bang below 4 ($i)", v[i].flames || v[i].bangPeriodMs > 0)
        assertEquals(0.95f, v[4].warmAlpha)
    }

    @Test
    fun `eye shape eases between stages`() {
        val mid = EmotionStage.moodShape(1.5f)
        assertEquals((1.08f + 1.26f) / 2, mid[0], 1e-4f)
        assertEquals((0.72f + 0.5f) / 2, mid[1], 1e-4f)
        assertEquals((6f + 13f) / 2, mid[2], 1e-4f)
        assertEquals(listOf(1f, 1f, 0f), EmotionStage.moodShape(-3f).toList())
        assertEquals(listOf(1.58f, 0.3f, 31f), EmotionStage.moodShape(9f).toList())
    }

    @Test
    fun `reduce motion gives a still pose with the same colour and eyes`() {
        val live = EmotionVisuals.forStage(4, reduceMotion = false)
        val still = EmotionVisuals.forStage(4, reduceMotion = true)
        assertEquals(0f, still.trembleAmplitudeDp)
        assertEquals(1f, still.breathAmplitude)
        assertEquals(0, still.bangPeriodMs)
        assertEquals(0, still.shakeEveryMs)
        assertFalse(still.blinks)
        assertEquals(live.warmAlpha, still.warmAlpha)
        assertEquals(live.eyeHeightScale, still.eyeHeightScale)
        assertEquals(live.eyeTiltDeg, still.eyeTiltDeg)
        assertTrue(still.whiteEyes && still.flames)
        assertEquals(1.1f, still.staticScaleX)
        assertEquals(1.04f, still.staticScaleY)
    }

    @Test
    fun `ten character variants with distinct names`() {
        val names = CharacterCatalog.all.map { it.name }
        assertEquals(
            listOf("까망이", "주홍이", "아이보리", "연어", "복숭아", "잿빛", "불꽃", "새싹", "왕관", "달무리"),
            names,
        )
        assertEquals(10, names.toSet().size)
        assertEquals("까망이", CharacterCatalog.variant(-1).name)
        assertEquals("까망이", CharacterCatalog.variant(42).name)
        assertEquals("달무리", CharacterCatalog.variant(9).name)
    }

    @Test
    fun `tilt maps pitch and roll to the eye look point within one`() {
        val rest = TiltMapper.map(pitchDeg = 40f, rollDeg = 0f)
        assertEquals(0f, rest.x, 1e-6f)
        assertEquals(0f, rest.y, 1e-6f)
        val half = TiltMapper.map(pitchDeg = 54f, rollDeg = -14f)
        assertEquals(-0.5f, half.x, 1e-6f)
        assertEquals(0.5f, half.y, 1e-6f)
        val far = TiltMapper.map(pitchDeg = 40f + 90f, rollDeg = 60f)
        assertEquals(1f, far.x, 1e-6f)
        assertEquals(1f, far.y, 1e-6f)
        val farOther = TiltMapper.map(pitchDeg = 40f - 28f, rollDeg = -28f)
        assertEquals(-1f, farOther.x, 1e-6f)
        assertEquals(-1f, farOther.y, 1e-6f)
    }

    @Test
    fun `tilt changes below half a degree are skipped`() {
        assertFalse(TiltMapper.shouldApply(lastPitch = 40f, lastRoll = 0f, pitch = 40.3f, roll = -0.4f))
        assertTrue(TiltMapper.shouldApply(lastPitch = 40f, lastRoll = 0f, pitch = 40.6f, roll = 0f))
        assertTrue(TiltMapper.shouldApply(lastPitch = 40f, lastRoll = 0f, pitch = 40f, roll = 0.5f))
        assertTrue(TiltMapper.shouldApply(lastPitch = null, lastRoll = null, pitch = 40f, roll = 0f))
    }

    @Test
    fun `eyes stay inside the character bounds for any look point`() {
        val shape = CharacterCatalog.variant(0).eyes
        var steps = 0
        for (ix in -10..10) for (iy in -10..10) for (stage in listOf(0f, 2.5f, 4f)) {
            val eyes = EyeMath.eyes(lookX = ix / 10f, lookY = iy / 10f, shape = shape, moodStage = stage, lid = 1f)
            assertEquals(2, eyes.size)
            for (e in eyes) {
                assertTrue("cx ${e.cx} at ($ix,$iy)", e.cx in 0f..100f)
                assertTrue("cy ${e.cy} at ($ix,$iy)", e.cy in 0f..100f)
                assertTrue(e.width > 0f && e.height >= 0.6f)
            }
            steps++
        }
        assertEquals(21 * 21 * 3, steps)
        val centred = EyeMath.eyes(0f, 0f, shape, 0f, 1f)
        assertEquals(50f - 0.19f * 50f, centred[0].cx, 0.01f)
        assertEquals(50f + 0.19f * 50f, centred[1].cx, 0.01f)
    }
}
