package pony.tothemoon.core.usage

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

class GoalNotificationPolicyTest {
    private val seoul = ZoneId.of("Asia/Seoul")
    private fun at(h: Int, m: Int = 0, day: Int = 9) =
        LocalDateTime.of(2026, 12, day, h, m).atZone(seoul).toInstant().toEpochMilli()

    private fun decide(
        state: GoalNotifyState,
        stage: EmotionStage,
        now: Long,
        lock: Boolean = false,
    ) = GoalNotificationPolicy.decide(state, stage, now, seoul, lock)

    @Test
    fun risingToStageOneNotifiesOnce() {
        val d = decide(GoalNotifyState(), EmotionStage.WARY, at(10))
        assertTrue(d.notify)
        assertEquals(1, d.state.highestNotified)
        assertEquals(at(10), d.state.lastNotifiedAtMs)
        assertEquals(LocalDate.of(2026, 12, 9), d.state.dayKey)
    }

    @Test
    fun sameStageNeverRepeats() {
        val first = decide(GoalNotifyState(), EmotionStage.WARY, at(10)).state
        val again = decide(first, EmotionStage.WARY, at(11))
        assertFalse(again.notify)
        assertEquals(first, again.state)
    }

    @Test
    fun lowerStageNeverNotifiesAndSameStageAgainStaysQuiet() {
        var s = decide(GoalNotifyState(), EmotionStage.ANGRY, at(10)).state
        assertFalse(decide(s, EmotionStage.PEEVED, at(11)).notify)
        assertFalse(decide(s, EmotionStage.ANGRY, at(12)).notify)
        val up = decide(s, EmotionStage.EXPLODED, at(13))
        assertTrue(up.notify)
        assertEquals(4, up.state.highestNotified)
    }

    @Test
    fun notificationsAreAtMostOnePerFifteenMinutes() {
        val sent = decide(GoalNotifyState(), EmotionStage.WARY, at(10)).state
        val early = decide(sent, EmotionStage.PEEVED, at(10, 14))
        assertFalse(early.notify)
        assertEquals(1, early.state.highestNotified) // held back, not recorded
        assertTrue(decide(sent, EmotionStage.PEEVED, at(10, 15)).notify)
        assertTrue(decide(early.state, EmotionStage.PEEVED, at(10, 20)).notify)
    }

    @Test
    fun noNotificationDuringAnActiveLock() {
        val d = decide(GoalNotifyState(), EmotionStage.ANGRY, at(10), lock = true)
        assertFalse(d.notify)
        assertEquals(0, d.state.highestNotified)
        assertTrue(decide(d.state, EmotionStage.ANGRY, at(10, 1), lock = false).notify)
    }

    @Test
    fun calmNeverNotifies() {
        assertFalse(decide(GoalNotifyState(), EmotionStage.CALM, at(10)).notify)
    }

    @Test
    fun newDayStartsOver() {
        val yesterday = decide(GoalNotifyState(), EmotionStage.EXPLODED, at(23, 50, day = 9)).state
        val today = decide(yesterday, EmotionStage.WARY, at(0, 10, day = 10))
        assertTrue(today.notify)
        assertEquals(LocalDate.of(2026, 12, 10), today.state.dayKey)
        assertEquals(1, today.state.highestNotified)
    }

    @Test
    fun clockGoingBackwardsDoesNotMuteNotificationsForever() {
        val sent = GoalNotifyState(LocalDate.of(2026, 12, 9), 1, at(20))
        assertTrue(decide(sent, EmotionStage.PEEVED, at(10)).notify)
    }

    @Test
    fun copyGetsFirmerPerStageWithoutInsults() {
        assertNull(GoalNotificationCopy.forStage(EmotionStage.CALM, null))
        val titles = listOf(EmotionStage.WARY, EmotionStage.PEEVED, EmotionStage.ANGRY, EmotionStage.EXPLODED)
            .map { GoalNotificationCopy.forStage(it, "유튜브 목표 40분을 17분 넘었어요")!!.title }
        assertEquals(
            listOf(
                "이쯤에서 마무리해 볼까요?",
                "이제 그만 잠가 주세요.",
                "지금 바로 내려놓아요.",
                "더는 안 돼요. 지금 잠그기를 눌러요.",
            ),
            titles,
        )
        assertEquals(4, titles.toSet().size)
        assertEquals("유튜브 목표 40분을 17분 넘었어요", GoalNotificationCopy.forStage(EmotionStage.ANGRY, "유튜브 목표 40분을 17분 넘었어요")!!.body)
        assertNotEquals("", GoalNotificationCopy.forStage(EmotionStage.WARY, null)!!.body)
    }
}
