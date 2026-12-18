package pony.tothemoon.focusguard.ui.screens.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import pony.tothemoon.core.safety.EmergencyUnlockPolicy
import pony.tothemoon.core.safety.EmergencyUnlockSettings
import pony.tothemoon.core.safety.EmergencyUnlockState
import java.time.ZoneId

class SettingsV18Test {
    @Test
    fun `settings no longer lists the usage goal and the apps open during a lock`() {
        val settings = V18Source.read("focusguard/ui/screens/SettingsScreen.kt")
        listOf("사용 목표", "잠금 중에도 열 앱", "onGoals", "onAllowedApps", "dailyGoalMinutes", "allowedAppCount").forEach {
            assertFalse("SettingsScreen still has $it", settings.contains(it))
        }
        // The 잠금 group keeps two rows, so it is not empty.
        val lockGroup = settings.substringAfter("GroupTitle(\"잠금\")").substringBefore("GroupTitle(")
        assertTrue(lockGroup.contains("긴급 해제 사용"))
        assertTrue(lockGroup.contains("잠그기 전에 확인"))
        // Still reachable: 사용 목표 from the home 사용 card, 열 앱 from the 차단 tab.
        val shell = V18Source.read("focusguard/ui/screens/AppShell.kt")
        val homeCall = shell.substringAfter("0 -> HomeScreen(").substringBefore("1 -> ScheduleScreen(")
        assertTrue(homeCall.contains("onGoals = { routes.add(SubRoute.GOALS) }"))
        assertTrue(V18Source.function("focusguard/ui/screens/HomeCardsUi.kt", "fun UseCardContent(").contains("SoftPill(\"목표\", onClick = onGoals"))
        assertTrue(shell.contains("2 -> BlocksScreen("))
    }

    @Test
    fun `a new install waits three minutes for emergency unlock`() {
        val fresh = EmergencyUnlockSettings()
        assertTrue(fresh.enabled)
        assertEquals(3, fresh.waitMinutes)
        assertEquals(3 * 60_000L, fresh.waitMs)
        assertEquals(fresh, EmergencyUnlockSettings.fromStored(enabled = null, waitMinutes = null))
    }

    @Test
    fun `a saved emergency wait is kept after the update`() {
        listOf(5, 10, 30, 45, 60, 180).forEach {
            assertEquals(it, EmergencyUnlockSettings.fromStored(enabled = null, waitMinutes = it).waitMinutes)
        }
        assertFalse(EmergencyUnlockSettings.fromStored(enabled = false, waitMinutes = 30).enabled)
        assertTrue(EmergencyUnlockSettings.fromStored(enabled = true, waitMinutes = null).enabled)
        assertEquals(3, EmergencyUnlockSettings.fromStored(enabled = false, waitMinutes = null).waitMinutes)
    }

    @Test
    fun `an install updated from an older version keeps the 30-minute wait it had`() {
        assertEquals(30, EmergencyUnlockSettings.PRE_V18_DEFAULT_WAIT_MINUTES)
        assertEquals(30, EmergencyUnlockSettings.waitToKeepOnUpdate(storedWait = null, updatedFromOlderVersion = true))
        assertEquals(null, EmergencyUnlockSettings.waitToKeepOnUpdate(storedWait = null, updatedFromOlderVersion = false))
        listOf(3, 10, 30, 45).forEach {
            assertEquals(null, EmergencyUnlockSettings.waitToKeepOnUpdate(storedWait = it, updatedFromOlderVersion = true))
        }
        assertEquals(30, EmergencyUnlockSettings.fromStored(null, EmergencyUnlockSettings.waitToKeepOnUpdate(null, true)).waitMinutes)
        // The store runs it once per install as a DataStore migration (before its first read or write).
        val store = java.io.File("src/main/java/pony/tothemoon/core/datastore/EmergencySettingsStore.kt").readText()
        assertTrue(store.contains("produceMigrations = { listOf(KeepOldEmergencyDefault(it)) }"))
        assertTrue(store.contains("EmergencyUnlockSettings.waitToKeepOnUpdate(this[WAIT_MINUTES_KEY], updatedFromOlderVersion())"))
        assertTrue(store.contains("currentData[V18_DEFAULT_CHECKED_KEY] != true"))
    }

    @Test
    fun `the emergency wait chips are 3, 10, 30 minutes and custom`() {
        assertEquals(listOf(3, 10, 30), EmergencyUnlockSettings.PRESET_WAIT_MINUTES)
        assertEquals(listOf("3분", "10분", "30분", "직접"), EmergencyWaitCopy.chipLabels(3))
        assertEquals(listOf("3분", "10분", "30분", "직접"), EmergencyWaitCopy.chipLabels(30))
        assertEquals(listOf("3분", "10분", "30분", "45분"), EmergencyWaitCopy.chipLabels(45))
        assertEquals(listOf(0, 1, 2, 3, 3), listOf(3, 10, 30, 45, 60).map { EmergencyWaitCopy.selectedChip(it) })
    }

    @Test
    fun `a custom emergency wait stays between three minutes and three hours`() {
        assertEquals(3, EmergencyUnlockSettings.MIN_WAIT_MINUTES)
        assertEquals(180, EmergencyUnlockSettings.MAX_WAIT_MINUTES)
        assertEquals(listOf(3L, 3L, 3L, 4L, 180L, 180L), listOf(0, 2, 3, 4, 180, 181).map { EmergencyUnlockSettings.clampMinutes(it) })
        assertEquals(3, EmergencyUnlockSettings.fromStored(null, 1).waitMinutes)
        assertEquals(180, EmergencyUnlockSettings.fromStored(null, 500).waitMinutes)
        // The settings wheel uses the same range.
        val settings = V18Source.read("focusguard/ui/screens/SettingsScreen.kt")
        assertTrue(settings.contains("minMinutes = EmergencyUnlockSettings.MIN_WAIT_MINUTES, maxMinutes = EmergencyUnlockSettings.MAX_WAIT_MINUTES"))
    }

    @Test
    fun `every emergency wait copy follows the setting`() {
        val fresh = EmergencyUnlockSettings()
        assertEquals("길게 눌러 풀면 3분 기다려요", EmergencyWaitCopy.settingsSub(fresh))
        assertEquals("길게 눌러 풀면 45분 기다려요", EmergencyWaitCopy.settingsSub(fresh.copy(waitMinutes = 45)))
        assertEquals("잠그면 끝날 때까지 풀 수 없어요", EmergencyWaitCopy.settingsSub(fresh.copy(enabled = false)))
        assertEquals("길게 눌러 풀면 1시간 30분 기다려요", EmergencyWaitCopy.waitLine(90))
        assertTrue(V18Source.read("focusguard/ui/screens/SettingsScreen.kt").contains("note = { EmergencyWaitCopy.waitLine(it) }"))
        val kst = ZoneId.of("Asia/Seoul")
        assertEquals("1.2초 꾹 누르고 3분 기다리기", LockConfirmPolicy.sheet(60, LockScope.WHOLE_PHONE, 0, 0L, kst, fresh).earlyUnlock)
        assertEquals("1.2초 꾹 누르고 10분 기다리기", LockConfirmPolicy.sheet(60, LockScope.WHOLE_PHONE, 0, 0L, kst, fresh.copy(waitMinutes = 10)).earlyUnlock)
        val wait = LockOverlayDisplay.waitScreen(EmergencyUnlockState.Waiting(fresh.waitMs), fresh.waitMinutes)
        assertEquals("3분이 지나면 풀려요", wait.line)
        assertEquals("3분", wait.chip)
        assertEquals(fresh.waitMs, EmergencyUnlockPolicy.WAIT_MS)
        assertTrue(V18Source.function("focusguard/ui/screens/SettingsScreen.kt", "fun SettingsScreen(").contains("sub = EmergencyWaitCopy.settingsSub(emergency)"))
    }
}
