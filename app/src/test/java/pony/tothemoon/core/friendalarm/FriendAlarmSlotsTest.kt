package pony.tothemoon.core.friendalarm

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class FriendAlarmSlotsTest {
    private val now = 1_800_000_000_000L
    private val hour = 3_600_000L

    private fun slot(index: Int, status: String = FriendAlarmStatus.PENDING, fireAt: Long = now + hour) =
        FriendAlarmSlots.Slot(index, status, fireAt)

    @Test
    fun `slots are picked so a sender never has more than 20`() {
        assertEquals(0, FriendAlarmSlots.pick(emptyList(), now))
        assertEquals(2, FriendAlarmSlots.pick(listOf(slot(0), slot(1)), now))
        assertEquals(1, FriendAlarmSlots.pick(listOf(slot(0), slot(2)), now))
        assertEquals("alice_7", FriendAlarmSlots.docId("alice", 7))

        val all = (0 until 20).map { slot(it) }
        assertNull(FriendAlarmSlots.pick(all, now))
        // A finished alarm frees its slot.
        assertEquals(4, FriendAlarmSlots.pick(all.map { if (it.index == 4) slot(4, FriendAlarmStatus.DISMISSED) else it }, now))
        assertEquals(9, FriendAlarmSlots.pick(all.map { if (it.index == 9) slot(9, FriendAlarmStatus.MISSED) else it }, now))
        // So does one that fired more than a day ago and was never answered.
        assertEquals(6, FriendAlarmSlots.pick(all.map { if (it.index == 6) slot(6, fireAt = now - 25 * hour) else it }, now))
        // A delivered or snoozed alarm that is still recent keeps its slot.
        assertNull(FriendAlarmSlots.pick(all.map { slot(it.index, FriendAlarmStatus.SNOOZED) }, now))
    }
}
