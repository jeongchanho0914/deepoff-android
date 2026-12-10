package pony.tothemoon.focusguard.ui.screens.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import pony.tothemoon.core.usage.UsageGoals

class UsageCardTest {
    private val m = 60_000L

    @Test
    fun `the use card shows time left or over against the daily goal`() {
        val goals = UsageGoals(dailyTotalMinutes = 180, perAppMinutes = emptyMap())
        val under = UsageCards.build(130 * m, emptyMap(), emptyMap(), goals)
        assertEquals("50분 남았어요", under.status)
        assertFalse(under.over)
        val over = UsageCards.build(205 * m, emptyMap(), emptyMap(), goals)
        assertEquals("25분 넘었어요", over.status)
        assertTrue(over.over)
        assertEquals(25, over.overMinutes)
        assertEquals("딱 다 썼어요", UsageCards.build(180 * m, emptyMap(), emptyMap(), goals).status)
        assertEquals("목표 없음", UsageCards.build(10 * m, emptyMap(), emptyMap(), UsageGoals.NONE).status)
    }

    @Test
    fun `app rows list only apps with a goal, the most used first, at most three`() {
        val goals = UsageGoals(180, mapOf("yt" to 40, "ig" to 40, "tt" to 20, "nv" to 30))
        val used = mapOf("yt" to 50 * m, "ig" to 10 * m, "tt" to 25 * m, "nv" to 5 * m, "kakao" to 90 * m)
        val card = UsageCards.build(180 * m, used, mapOf("yt" to "유튜브"), goals)
        assertEquals(listOf("yt", "tt", "ig"), card.apps.map { it.packageName })
        assertEquals("유튜브", card.apps.first().label)
        assertTrue(card.apps.first().over)
        assertEquals("ig", card.apps.last().label) // no label known: the package name
    }
}
