package pony.tothemoon.core.usage

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class EmotionEngineTest {
    private val min = 60_000L
    private val goals100 = UsageGoals(100, emptyMap())
    private fun total(usedMin: Long, goals: UsageGoals = goals100) =
        EmotionEngine.evaluate(usedMin * min, emptyMap(), goals)

    @Test
    fun belowEightyPercentIsCalm() {
        assertEquals(EmotionStage.CALM, total(79).stage)
        assertNull(total(79).line)
        // exact boundary in milliseconds: 79.999 minutes is still calm
        assertEquals(EmotionStage.CALM, EmotionEngine.evaluate(80 * min - 1, emptyMap(), goals100).stage)
    }

    @Test
    fun eightyPercentIsStageOne() {
        assertEquals(EmotionStage.WARY, total(80).stage)
        assertEquals(EmotionStage.WARY, total(99).stage)
    }

    @Test
    fun reachingTheGoalIsStageTwo() {
        assertEquals(EmotionStage.PEEVED, total(100).stage)
    }

    @Test
    fun twentyNineMinutesOverStaysStageTwo() {
        assertEquals(EmotionStage.PEEVED, total(129).stage)
        assertEquals(EmotionStage.PEEVED, EmotionEngine.evaluate(130 * min - 1, emptyMap(), goals100).stage)
    }

    @Test
    fun thirtyMinutesOverIsStageThree() {
        assertEquals(EmotionStage.ANGRY, total(130).stage)
        assertEquals(EmotionStage.ANGRY, total(159).stage)
    }

    @Test
    fun sixtyMinutesOverIsStageFour() {
        assertEquals(EmotionStage.EXPLODED, total(160).stage)
    }

    @Test
    fun twoExceededAppGoalsIsStageFour() {
        val goals = UsageGoals(null, mapOf("a" to 40, "b" to 30))
        val s = EmotionEngine.evaluate(0, mapOf("a" to 41 * min, "b" to 31 * min), goals)
        assertEquals(EmotionStage.EXPLODED, s.stage)
        // sitting exactly at the goal is stage 2 and does not count as exceeded
        val exact = EmotionEngine.evaluate(0, mapOf("a" to 40 * min, "b" to 30 * min), goals)
        assertEquals(EmotionStage.PEEVED, exact.stage)
    }

    @Test
    fun oneExceededAppGoalFollowsItsOwnOverage() {
        val goals = UsageGoals(null, mapOf("yt" to 40))
        assertEquals(EmotionStage.PEEVED, EmotionEngine.evaluate(0, mapOf("yt" to 57 * min), goals).stage)
        assertEquals(EmotionStage.ANGRY, EmotionEngine.evaluate(0, mapOf("yt" to 70 * min), goals).stage)
    }

    @Test
    fun worstOfTotalAndPerAppWins() {
        val goals = UsageGoals(100, mapOf("yt" to 40))
        val s = EmotionEngine.evaluate(85 * min, mapOf("yt" to 75 * min), goals)
        assertEquals(EmotionStage.WARY, s.totalStage)
        assertEquals(EmotionStage.ANGRY, s.appStage)
        assertEquals(EmotionStage.ANGRY, s.stage)
    }

    @Test
    fun noGoalsMeansCalm() {
        val s = EmotionEngine.evaluate(999 * min, mapOf("yt" to 500 * min), UsageGoals.NONE)
        assertEquals(EmotionStage.CALM, s.stage)
        assertNull(s.line)
    }

    @Test
    fun lineNamesTheWorstAppAndMinutesOver() {
        val goals = UsageGoals(null, mapOf("yt" to 40, "ig" to 40))
        val s = EmotionEngine.evaluate(
            0, mapOf("yt" to 57 * min, "ig" to 45 * min), goals,
            labelOf = { if (it == "yt") "유튜브" else "인스타그램" },
        )
        assertEquals("유튜브 목표 40분을 17분 넘었어요", s.line)
        assertEquals("yt", s.worstApp?.packageName)
    }

    @Test
    fun lineFallsBackToTheDailyGoal() {
        val s = EmotionEngine.evaluate(197 * min, mapOf("yt" to 10 * min), UsageGoals(180, mapOf("yt" to 40)))
        assertEquals("하루 목표 3시간을 17분 넘었어요", s.line)
        assertEquals(EmotionStage.PEEVED, s.stage)
    }

    @Test
    fun lineSaysTimeLeftWhenWary() {
        assertEquals("하루 목표까지 20분 남았어요", total(80).line)
        val s = EmotionEngine.evaluate(0, mapOf("yt" to 35 * min), UsageGoals(null, mapOf("yt" to 40)), labelOf = { "유튜브" })
        assertEquals("유튜브 목표까지 5분 남았어요", s.line)
    }

    @Test
    fun formatMinutesUsesHoursWhenWhole() {
        assertEquals("17분", EmotionEngine.formatMinutes(17))
        assertEquals("1시간", EmotionEngine.formatMinutes(60))
        assertEquals("1시간 30분", EmotionEngine.formatMinutes(90))
    }

    @Test
    fun praiseWhenYesterdayStayedWithinGoals() {
        val goals = UsageGoals(180, mapOf("yt" to 40))
        assertTrue(EmotionEngine.keptYesterday(150 * min, mapOf("yt" to 40 * min), goals))
        val s = EmotionEngine.evaluate(10 * min, emptyMap(), goals, praise = true)
        assertTrue(s.praise)
        // praise never shows over an upset character
        assertFalse(EmotionEngine.evaluate(200 * min, emptyMap(), goals, praise = true).praise)
    }

    @Test
    fun noPraiseWhenYesterdayHadNoDataOrWentOver() {
        val goals = UsageGoals(180, mapOf("yt" to 40))
        assertFalse(EmotionEngine.keptYesterday(null, emptyMap(), goals))
        assertFalse(EmotionEngine.keptYesterday(0, emptyMap(), goals))
        assertFalse(EmotionEngine.keptYesterday(181 * min, emptyMap(), goals))
        assertFalse(EmotionEngine.keptYesterday(100 * min, mapOf("yt" to 41 * min), goals))
        assertFalse(EmotionEngine.keptYesterday(100 * min, emptyMap(), UsageGoals.NONE))
    }
}
