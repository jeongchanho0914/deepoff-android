package pony.tothemoon.core.usage

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class UsageGoalsCodecTest {
    @Test
    fun goalsRoundTripThroughTheStoredString() {
        val goals = UsageGoals(150, mapOf("a" to 40, "b" to 15))
        assertEquals(goals, UsageGoalsCodec.decode(UsageGoalsCodec.encode(goals)))
        assertEquals(UsageGoals.NONE, UsageGoalsCodec.decode(UsageGoalsCodec.encode(UsageGoals.NONE)))
    }

    @Test
    fun damagedStoredGoalsFallBackToDefaults() {
        assertEquals(UsageGoals.DEFAULT, UsageGoalsCodec.decode("{not json"))
        assertEquals(UsageGoals.DEFAULT, UsageGoalsCodec.decode(null))
        assertEquals(180, UsageGoals.DEFAULT.dailyTotalMinutes)
    }

    @Test
    fun nonPositiveGoalsAreDropped() {
        val s = UsageGoals(0, mapOf("a" to 0, "b" to -5, "c" to 30)).sanitized()
        assertNull(s.dailyTotalMinutes)
        assertEquals(mapOf("c" to 30), s.perAppMinutes)
    }
}
