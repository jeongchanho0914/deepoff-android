package pony.tothemoon.core.friendalarm

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class FriendAlarmTextTest {
    @Test
    fun `custom alarm text is trimmed and limited to 16 characters`() {
        assertNull(AlarmContent.custom(""))
        assertNull(AlarmContent.custom("    "))
        assertNull(AlarmContent.custom("12345678901234567"))
        assertEquals("1234567890123456", AlarmContent.custom("1234567890123456")?.text)
        assertEquals("일어나", AlarmContent.custom("  일어나  ")?.text)
        assertEquals(ALARM_KIND_CUSTOM, AlarmContent.custom("물 마셔")?.kind)
    }

    @Test
    fun `preset ids map to the five phrases and an unknown preset is neutral`() {
        assertEquals(5, AlarmPreset.entries.size)
        assertEquals("지금 일어나", AlarmContent.preset(AlarmPreset.WAKE).displayText())
        assertEquals("물 마시자", AlarmContent(ALARM_KIND_PRESET, "water").displayText())
        assertEquals("알람이 왔어요", AlarmContent(ALARM_KIND_PRESET, "from-a-newer-app").displayText())
        assertEquals("오늘도 파이팅", AlarmContent(ALARM_KIND_CUSTOM, "오늘도 파이팅").displayText())
    }
}

class FriendAlarmTimingTest {
    private val seoul = java.time.ZoneId.of("Asia/Seoul")
    private fun ms(s: String) = java.time.ZonedDateTime.parse(s).toInstant().toEpochMilli()

    @Test
    fun `a scheduled time of day maps to the next occurrence within 24 hours`() {
        val now = ms("2026-12-09T22:00:00+09:00")
        // Later today.
        assertEquals(ms("2026-12-09T23:30:00+09:00"), FriendAlarmTiming.nextOccurrenceMs(23 * 60 + 30, now, seoul))
        // Already passed today: tomorrow (this crosses midnight in KST).
        assertEquals(ms("2026-12-10T07:30:00+09:00"), FriendAlarmTiming.nextOccurrenceMs(7 * 60 + 30, now, seoul))
        // The same minute as now is not "now": it means tomorrow.
        assertEquals(ms("2026-12-10T22:00:00+09:00"), FriendAlarmTiming.nextOccurrenceMs(22 * 60, now, seoul))
        // Stepping past midnight wraps around.
        assertEquals(ms("2026-12-10T00:05:00+09:00"), FriendAlarmTiming.nextOccurrenceMs(1440 + 5, now, seoul))
        assertEquals(ms("2026-12-09T23:55:00+09:00"), FriendAlarmTiming.nextOccurrenceMs(-5, now, seoul))
    }
}
