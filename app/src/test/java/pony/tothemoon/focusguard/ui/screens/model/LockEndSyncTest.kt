package pony.tothemoon.focusguard.ui.screens.model

import org.junit.Assert.assertEquals
import org.junit.Test
import pony.tothemoon.core.model.TimerInfo
import pony.tothemoon.core.safety.EmergencyUnlockSettings
import java.time.LocalDateTime
import java.time.ZoneId

/** The confirm sheet's end time, the lock it starts and the lock screen's end time are one instant. */
class LockEndSyncTest {
    private val kst = ZoneId.of("Asia/Seoul")
    private fun ms(h: Int, m: Int, s: Int = 0, milli: Int = 0) =
        LocalDateTime.of(2026, 12, 10, h, m, s, milli * 1_000_000).atZone(kst).toInstant().toEpochMilli()
    private fun sheetEnd(nowMs: Long) =
        LockConfirmPolicy.sheet(30, LockScope.WHOLE_PHONE, 0, nowMs, kst, EmergencyUnlockSettings(enabled = true)).endTime

    @Test
    fun `확인 시트를 오래 열어 두어도 끝 시각은 지금 시각을 따라간다`() {
        val opened = ms(16, 40, 30)
        assertEquals("오후 5:10", sheetEnd(opened))
        val wait = LockConfirmPolicy.nextTickDelayMs(opened)
        assertEquals(30_000L, wait)
        assertEquals("오후 5:11", sheetEnd(opened + wait))
        assertEquals("오후 5:10", sheetEnd(opened + wait - 1))
        // On a boundary the next tick is a whole minute away, never zero.
        assertEquals(60_000L, LockConfirmPolicy.nextTickDelayMs(ms(16, 41)))
        assertEquals(1L, LockConfirmPolicy.nextTickDelayMs(ms(16, 41, 59, 999)))
    }

    @Test
    fun `누르기를 마친 순간으로 잠금을 시작해서 시트와 잠금 화면의 끝 시각이 같다`() {
        assertEquals("오후 5:10", sheetEnd(ms(16, 40, 59, 900)))
        val confirmedAt = ms(16, 41, 0, 100)
        val shownAtConfirm = sheetEnd(confirmedAt)
        assertEquals("오후 5:11", shownAtConfirm)

        val bootCount = 7
        val elapsedAtConfirm = 5_000_000L
        val timer = TimerInfo(
            minutes = 30,
            startWallTimeMs = confirmedAt,
            startElapsedRealtimeMs = elapsedAtConfirm,
            startBootCount = bootCount,
        )
        assertEquals(30 * 60_000L, timer.durationMs)
        // The lock screen and the home card, any time during the lock (every 7 s, to the last second).
        var t = 0L
        while (t < timer.durationMs) {
            val now = confirmedAt + t
            val left = timer.remainingMillis(nowWallMs = now, nowElapsedMs = elapsedAtConfirm + t, currentBootCount = bootCount)
            assertEquals("at +${t}ms", shownAtConfirm, KoreanText.lockEnd(now, left, kst))
            t += 7_000L
        }
    }

    @Test
    fun `잠금 화면 끝 시각은 남은 시간을 초 단위로 버리지 않는다`() {
        assertEquals("오후 4:41", KoreanText.lockEnd(nowMs = ms(16, 40, 0, 700), remainingMs = 59_800L, zone = kst))
        assertEquals("내일 오전 12:00", KoreanText.lockEnd(nowMs = ms(23, 59, 59, 500), remainingMs = 500L, zone = kst))
        assertEquals("오후 11:59", KoreanText.lockEnd(nowMs = ms(23, 59, 59, 500), remainingMs = 499L, zone = kst))
    }
}
