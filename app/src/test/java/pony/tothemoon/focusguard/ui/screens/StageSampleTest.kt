package pony.tothemoon.focusguard.ui.screens

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import pony.tothemoon.core.usage.EmotionEngine
import pony.tothemoon.core.usage.EmotionStage
import pony.tothemoon.core.usage.UsageGoals

class StageSampleTest {
    @Test
    fun `샘플 화면 단계는 문자열로 넘겨도 그 단계를 쓴다`() {
        assertEquals(3, DebugLaunch.stageOf("3"))
        assertEquals(3, DebugLaunch.stageOf(3))
        assertEquals(0, DebugLaunch.stageOf(" 0 "))
        assertEquals(4, DebugLaunch.stageOf("9"))
        assertEquals(0, DebugLaunch.stageOf(-2))
        assertEquals(null, DebugLaunch.stageOf("화남"))
        assertEquals(null, DebugLaunch.stageOf(null))
    }

    @Test
    fun `실제 감정 단계는 단계별 이름과 한 줄로 이어진다`() {
        val min = 60_000L
        val emotion = EmotionEngine.evaluate(totalMs = (120 + 31) * min, perAppMs = emptyMap(), goals = UsageGoals(120, emptyMap()))
        assertEquals(EmotionStage.ANGRY, emotion.stage)
        assertEquals("화남", stageName(emotion.stage.level))
        assertTrue(stageLine(emotion.stage.level).startsWith("목표보다 30분 넘게"))
        assertEquals(listOf("평온", "눈치", "언짢음", "화남", "폭발"), EmotionStage.entries.map { stageName(it.level) })
    }
}
