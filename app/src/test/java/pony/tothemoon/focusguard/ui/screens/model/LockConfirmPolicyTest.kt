package pony.tothemoon.focusguard.ui.screens.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import pony.tothemoon.core.safety.EmergencyUnlockSettings
import java.time.LocalTime

class LockConfirmPolicyTest {
    private val on = EmergencyUnlockSettings(enabled = true, waitMinutes = 30)
    private val off = EmergencyUnlockSettings(enabled = false, waitMinutes = 30)
    private val at2040 = LocalTime.of(20, 40)

    @Test
    fun `emergency on asks before locking with a short hold and a skip option`() {
        assertTrue(LockConfirmPolicy.shouldAsk(emergencyEnabled = true, confirmBeforeLock = true))
        val sheet = LockConfirmPolicy.sheet(60, LockScope.WHOLE_PHONE, 0, at2040, on)
        assertEquals(1_200L, sheet.holdMs)
        assertTrue(sheet.showSkip)
        assertNull(sheet.warningTitle)
    }

    @Test
    fun `emergency on with skip chosen locks without asking`() {
        assertFalse(LockConfirmPolicy.shouldAsk(emergencyEnabled = true, confirmBeforeLock = false))
    }

    @Test
    fun `emergency off always asks with a longer hold, a warning and no skip option`() {
        assertTrue(LockConfirmPolicy.shouldAsk(emergencyEnabled = false, confirmBeforeLock = false))
        assertTrue(LockConfirmPolicy.shouldAsk(emergencyEnabled = false, confirmBeforeLock = true))
        val sheet = LockConfirmPolicy.sheet(60, LockScope.WHOLE_PHONE, 0, at2040, off)
        assertEquals(2_000L, sheet.holdMs)
        assertFalse(sheet.showSkip)
        assertEquals("긴급 해제가 꺼져 있어요", sheet.warningTitle)
        assertEquals("오후 9:40까지 풀 수 없어요. 긴급전화·전화·알람만 쓸 수 있어요.", sheet.warningBody)
        assertNull(sheet.earlyUnlock)
    }

    @Test
    fun `holding to the end with skip checked stops asking next time`() {
        assertFalse(LockConfirmPolicy.confirmBeforeLockAfterHold(emergencyEnabled = true, skipChecked = true, current = true))
        assertTrue(LockConfirmPolicy.confirmBeforeLockAfterHold(emergencyEnabled = true, skipChecked = false, current = true))
        // With emergency unlock off there is no skip option, so nothing changes.
        assertTrue(LockConfirmPolicy.confirmBeforeLockAfterHold(emergencyEnabled = false, skipChecked = true, current = true))
    }

    @Test
    fun `turning emergency unlock off brings the question back`() {
        assertTrue(LockConfirmPolicy.confirmBeforeLockAfterEmergencyChange(emergencyEnabled = false, current = false))
        assertFalse(LockConfirmPolicy.confirmBeforeLockAfterEmergencyChange(emergencyEnabled = true, current = false))
    }

    @Test
    fun `the sheet summary names the end time, the scope and the early unlock wait`() {
        val sheet = LockConfirmPolicy.sheet(60, LockScope.WHOLE_PHONE, 0, at2040, on)
        assertEquals("1시간 잠글까요?", sheet.title)
        assertEquals("오후 9:40", sheet.endTime)
        assertEquals("휴대폰 전체", sheet.scopeLabel)
        assertEquals("휴대폰 전체", sheet.lockedValue)
        assertEquals("1.2초 꾹 누르고 30분 기다리기", sheet.earlyUnlock)
        assertEquals("1시간 30분 잠글까요?", LockConfirmPolicy.sheet(90, LockScope.WHOLE_PHONE, 0, at2040, on).title)
        // Past midnight the end time says 내일 (DESIGN.md Wheel picker sheet → Live line; wheel-dialer node).
        assertEquals("내일 오전 12:10", LockConfirmPolicy.sheet(90, LockScope.WHOLE_PHONE, 0, at2040.plusHours(2), on).endTime)
    }

    @Test
    fun `the apps-only summary counts the chosen apps`() {
        val sheet = LockConfirmPolicy.sheet(30, LockScope.APPS_ONLY, 4, at2040, on)
        assertEquals("고른 앱만", sheet.scopeLabel)
        assertEquals("고른 앱 4개", sheet.lockedValue)
    }

    @Test
    fun `a scheduled lock started by hand uses its own title`() {
        val sheet = LockConfirmPolicy.sheet(120, LockScope.WHOLE_PHONE, 0, at2040, on, title = LockConfirmPolicy.scheduledTitle("업무 집중"))
        assertEquals("업무 집중을 지금 시작할까요?", sheet.title)
        assertEquals("밤 숏폼 끊기를 지금 시작할까요?", LockConfirmPolicy.scheduledTitle("밤 숏폼 끊기"))
    }
}
