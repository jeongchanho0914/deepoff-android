package pony.tothemoon.focusguard.ui.screens.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneId

class BlockedTodayTest {
    private val seoul = ZoneId.of("Asia/Seoul")
    private fun at(d: Int, h: Int, m: Int) = LocalDateTime.of(2026, 12, d, h, m).atZone(seoul).toInstant().toEpochMilli()

    @Test
    fun `blocked items keep today's newest first up to twenty`() {
        var raw: String? = null
        for (i in 0 until 25) raw = BlockedToday.add(raw, BlockedItem(at(9, 10, i), "com.google.android.youtube", BlockedKind.SHORTS), at(9, 10, i), seoul)
        val items = BlockedToday.read(raw, at(9, 11, 0), seoul)
        assertEquals(20, items.size)
        assertEquals(at(9, 10, 24), items.first().timeMs)
        assertEquals(at(9, 10, 5), items.last().timeMs)
    }

    @Test
    fun `yesterday's blocked items are dropped at midnight`() {
        var raw = BlockedToday.add(null, BlockedItem(at(8, 23, 50), "com.instagram.android", BlockedKind.REELS), at(8, 23, 50), seoul)
        raw = BlockedToday.add(raw, BlockedItem(at(9, 0, 10), "com.zhiliaoapp.musically", BlockedKind.APP), at(9, 0, 10), seoul)
        val items = BlockedToday.read(raw, at(9, 8, 0), seoul)
        assertEquals(listOf("com.zhiliaoapp.musically"), items.map { it.packageName })
    }

    @Test
    fun `a damaged blocked log reads as empty`() {
        assertTrue(BlockedToday.read("{not json", at(9, 8, 0), seoul).isEmpty())
        assertTrue(BlockedToday.read(null, at(9, 8, 0), seoul).isEmpty())
    }
}
