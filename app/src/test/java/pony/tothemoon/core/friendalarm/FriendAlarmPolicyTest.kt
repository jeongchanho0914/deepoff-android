package pony.tothemoon.core.friendalarm

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FriendAlarmPolicyTest {
    private val now = 1_800_000_000_000L
    private val min = 60_000L

    private fun alarm(
        id: String,
        fireAt: Long,
        status: String = FriendAlarmStatus.PENDING,
    ) = FriendAlarm(
        id = id, from = "alice", to = "bob",
        content = AlarmContent.preset(AlarmPreset.WAKE),
        fireAtMs = fireAt, createdAtMs = now - min, status = status,
    )

    @Test
    fun `a pending alarm in the future is scheduled at its time`() {
        val plan = FriendAlarmPolicy.plan(listOf(alarm("alice_0", now + 20 * min)), now, LocalAlarmState())
        assertEquals(listOf<SyncAction>(SyncAction.Schedule("alice_0", now + 20 * min)), plan)
    }

    @Test
    fun `an alarm that is already scheduled at the same time is left alone`() {
        val state = LocalAlarmState(scheduled = mapOf("alice_0" to now + 20 * min))
        assertEquals(emptyList<SyncAction>(), FriendAlarmPolicy.plan(listOf(alarm("alice_0", now + 20 * min)), now, state))
    }

    @Test
    fun `a changed fireAt reschedules the alarm`() {
        val state = LocalAlarmState(scheduled = mapOf("alice_0" to now + 20 * min))
        val plan = FriendAlarmPolicy.plan(listOf(alarm("alice_0", now + 45 * min)), now, state)
        assertEquals(listOf<SyncAction>(SyncAction.Schedule("alice_0", now + 45 * min)), plan)
    }

    @Test
    fun `a due now alarm rings immediately once`() {
        val due = alarm("alice_0", now - 5_000)
        assertEquals(listOf<SyncAction>(SyncAction.RingNow("alice_0")), FriendAlarmPolicy.plan(listOf(due), now, LocalAlarmState()))
        // The same alarm while its ring screen is up (the listener fires again): nothing more.
        val ringing = LocalAlarmState(ringing = setOf("alice_0"))
        assertEquals(emptyList<SyncAction>(), FriendAlarmPolicy.plan(listOf(due), now, ringing))
        // A due alarm that also has an AlarmManager entry cancels that entry so it cannot ring a second time.
        val scheduled = LocalAlarmState(scheduled = mapOf("alice_0" to now + 1_000))
        assertEquals(
            listOf(SyncAction.Cancel("alice_0"), SyncAction.RingNow("alice_0")),
            FriendAlarmPolicy.plan(listOf(due), now, scheduled),
        )
    }

    @Test
    fun `an alarm that already rang or was dismissed here does not ring again`() {
        val handled = LocalAlarmState(handledIds = setOf("alice_0"))
        assertEquals(emptyList<SyncAction>(), FriendAlarmPolicy.plan(listOf(alarm("alice_0", now - 1_000)), now, handled))
        // The server shows it dismissed (answered on another path): not rung, and a leftover entry is cancelled.
        val scheduled = LocalAlarmState(scheduled = mapOf("alice_1" to now + 10 * min))
        val plan = FriendAlarmPolicy.plan(listOf(alarm("alice_1", now + 10 * min, FriendAlarmStatus.DISMISSED)), now, scheduled)
        assertEquals(listOf<SyncAction>(SyncAction.Cancel("alice_1")), plan)
        // A delivered one (already rang) is not rung again either.
        val delivered = alarm("alice_2", now - 1_000, FriendAlarmStatus.DELIVERED)
        assertEquals(emptyList<SyncAction>(), FriendAlarmPolicy.plan(listOf(delivered), now, LocalAlarmState()))
    }

    @Test
    fun `an expired alarm is skipped and marked missed`() {
        val old = alarm("alice_0", now - FriendAlarmConfig.EXPIRY_MS - 1)
        assertEquals(listOf<SyncAction>(SyncAction.MarkMissed("alice_0")), FriendAlarmPolicy.plan(listOf(old), now, LocalAlarmState()))
        // Exactly at the limit it still rings.
        val edge = alarm("alice_1", now - FriendAlarmConfig.EXPIRY_MS)
        assertEquals(listOf<SyncAction>(SyncAction.RingNow("alice_1")), FriendAlarmPolicy.plan(listOf(edge), now, LocalAlarmState()))
        // An expired alarm with a leftover entry cancels it first.
        val state = LocalAlarmState(scheduled = mapOf("alice_0" to now - 40 * min))
        assertEquals(
            listOf(SyncAction.Cancel("alice_0"), SyncAction.MarkMissed("alice_0")),
            FriendAlarmPolicy.plan(listOf(old), now, state),
        )
    }

    @Test
    fun `a snoozed alarm rings again after five minutes`() {
        val plan = FriendAlarmPolicy.snooze(now)
        assertEquals(now + 5 * min, plan.untilMs)
        assertEquals(FriendAlarmStatus.SNOOZED, plan.remoteStatus)
        // Next sync: the alarm is snoozed on the server and has a local snooze time in the future.
        val state = LocalAlarmState(snoozeUntil = mapOf("alice_0" to plan.untilMs))
        val snoozed = alarm("alice_0", now - 2 * min, FriendAlarmStatus.SNOOZED)
        assertEquals(
            listOf<SyncAction>(SyncAction.Schedule("alice_0", plan.untilMs)),
            FriendAlarmPolicy.plan(listOf(snoozed), now, state),
        )
    }

    @Test
    fun `a snooze that came due rings, and a snooze that expired is skipped`() {
        val state = LocalAlarmState(snoozeUntil = mapOf("alice_0" to now - min, "alice_1" to now - 31 * min))
        val plan = FriendAlarmPolicy.plan(
            listOf(
                alarm("alice_0", now - 20 * min, FriendAlarmStatus.SNOOZED),
                alarm("alice_1", now - 40 * min, FriendAlarmStatus.SNOOZED),
            ),
            now, state,
        )
        assertTrue(SyncAction.RingNow("alice_0") in plan)
        assertTrue(SyncAction.MarkMissed("alice_1") in plan)
        assertFalse(SyncAction.RingNow("alice_1") in plan)
    }

    @Test
    fun `two triggers for the same alarm start one ring`() {
        val idle = LocalAlarmState()
        assertTrue(FriendAlarmPolicy.shouldStartRing("alice_0", idle))
        val ringing = idle.copy(ringing = setOf("alice_0"))
        assertFalse(FriendAlarmPolicy.shouldStartRing("alice_0", ringing))
        assertFalse(FriendAlarmPolicy.shouldStartRing("alice_0", idle.copy(handledIds = setOf("alice_0"))))
        assertTrue(FriendAlarmPolicy.shouldStartRing("alice_1", ringing))
    }

    @Test
    fun `a scheduled alarm the sender deleted is cancelled and the list order does not matter`() {
        val state = LocalAlarmState(scheduled = mapOf("alice_9" to now + 5 * min))
        val plan = FriendAlarmPolicy.plan(
            listOf(alarm("alice_2", now + 30 * min), alarm("alice_1", now + 10 * min), alarm("alice_1", now + 10 * min)),
            now, state,
        )
        assertEquals(
            listOf<SyncAction>(
                SyncAction.Schedule("alice_1", now + 10 * min),
                SyncAction.Schedule("alice_2", now + 30 * min),
                SyncAction.Cancel("alice_9"),
            ),
            plan,
        )
        // A partial list (not complete) never cancels entries it does not mention.
        assertFalse(SyncAction.Cancel("alice_9") in FriendAlarmPolicy.plan(emptyList(), now, state, complete = false))
    }

    @Test
    fun `sender status labels are honest about a now alarm that has not rung yet`() {
        assertEquals("아직 전달 안 됨", FriendAlarmPolicy.senderStatusLabel(FriendAlarmStatus.PENDING, now - 1, now, null))
        assertEquals("예약됨", FriendAlarmPolicy.senderStatusLabel(FriendAlarmStatus.PENDING, now + min, now, null))
        assertEquals("껐어요", FriendAlarmPolicy.senderStatusLabel(FriendAlarmStatus.DISMISSED, now - 1, now, null))
        assertEquals("일어났어요라고 답했어요", FriendAlarmPolicy.senderStatusLabel(FriendAlarmStatus.DISMISSED, now - 1, now, "일어났어요"))
    }
}
