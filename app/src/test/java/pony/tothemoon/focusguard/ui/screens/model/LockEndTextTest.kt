package pony.tothemoon.focusguard.ui.screens.model

import org.junit.Assert.assertEquals
import org.junit.Test
import pony.tothemoon.core.safety.EmergencyUnlockSettings
import java.time.LocalTime

/** docs/specs/wheel-dialer.feature — the end line and the 24-hour lock path. */
class LockEndTextTest {

    @Test
    fun `끝 시각이 자정을 넘으면 내일을 붙인다`() {
        assertEquals("내일 오후 1:58", KoreanText.endAt(LocalTime.of(13, 58), 1440))
        assertEquals("오후 9:40", KoreanText.endAt(LocalTime.of(21, 0), 40))
        assertEquals("내일 오전 12:00", KoreanText.endAt(LocalTime.of(23, 30), 30))
        assertEquals("오후 11:59", KoreanText.endAt(LocalTime.of(23, 29), 30))
        assertEquals("내일 오전 1:56", KoreanText.endAt(LocalTime.of(22, 56), 180))
    }

    @Test
    fun `잠금 화면과 홈의 잠금 중 카드도 끝 시각이 자정을 넘으면 내일을 붙인다`() {
        assertEquals("내일 오후 1:58", KoreanText.endAfter(LocalTime.of(13, 58, 30), 86_399))
        assertEquals("오후 11:59", KoreanText.endAfter(LocalTime.of(23, 59, 0), 59))
        assertEquals("내일 오전 12:00", KoreanText.endAfter(LocalTime.of(23, 59, 30), 30))
        assertEquals("오후 9:40", KoreanText.endAfter(LocalTime.of(21, 0, 0), 2_400))
    }

    @Test
    fun `확인 시트와 잠금 카드는 24시간 잠금을 받아들인다`() {
        val sheet = LockConfirmPolicy.sheet(
            minutes = 1440,
            scope = LockScope.WHOLE_PHONE,
            appCount = 0,
            now = LocalTime.of(13, 58),
            emergency = EmergencyUnlockSettings(enabled = false, waitMinutes = 30),
        )
        assertEquals("24시간 잠글까요?", sheet.title)
        assertEquals("내일 오후 1:58", sheet.endTime)
        assertEquals("내일 오후 1:58까지 풀 수 없어요. 긴급전화·전화·알람만 쓸 수 있어요.", sheet.warningBody)
        val projection = LockProjections.project(List(24) { 1 }, List(24) { 2.0 }, nowHour = 13.0, minutes = 1440)
        assertEquals(24.0, projection.lockEndHour, 1e-9)
        assertEquals(22, projection.savedMinutes) // 2/h for the 11 hours left today
    }
}
