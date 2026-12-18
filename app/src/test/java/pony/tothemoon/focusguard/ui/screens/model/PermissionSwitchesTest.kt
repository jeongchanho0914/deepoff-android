package pony.tothemoon.focusguard.ui.screens.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import pony.tothemoon.feature.timer.service.ShizukuConnectionStatus

class PermissionSwitchesTest {
    private val mixed = PermissionStatus(
        accessibility = true, overlay = false, usage = true, exactAlarm = false, phone = true, battery = false,
        shizuku = ShizukuConnectionStatus.NEED_PERMISSION,
    )
    private val flipped = PermissionStatus(
        accessibility = false, overlay = true, usage = false, exactAlarm = true, phone = false, battery = true,
        shizuku = ShizukuConnectionStatus.SHIZUKU_READY,
    )

    @Test
    fun `each permission switch is on exactly when the permission is granted`() {
        val rows = PermissionSwitches.rows(mixed)
        assertEquals(listOf("accessibility", "overlay", "usage", "alarm", "phone", "battery", "shizuku"), rows.map { it.key })
        assertEquals(listOf(true, false, true, false, true, false, false), rows.map { it.granted })
        assertEquals(listOf(false, true, false, true, false, true, true), PermissionSwitches.rows(flipped).map { it.granted })
        val titles = rows.map { it.title }
        listOf("접근성 서비스", "정확한 알람", "전화 권한", "배터리 최적화 예외", "Shizuku").forEach { assertTrue(it, it in titles) }
        assertEquals("선택 · 더 단단하게 막아요", rows.last().sub)
        // One permission at a time: only its own row turns on.
        val none = PermissionStatus(false, false, false, false, false, false, ShizukuConnectionStatus.NOT_INSTALLED)
        val one = listOf(
            none.copy(accessibility = true), none.copy(overlay = true), none.copy(usage = true), none.copy(exactAlarm = true),
            none.copy(phone = true), none.copy(battery = true), none.copy(shizuku = ShizukuConnectionStatus.SHIZUKU_READY),
        )
        one.forEachIndexed { i, status ->
            assertEquals("only row $i", List(7) { it == i }, PermissionSwitches.rows(status).map { it.granted })
        }
    }

    @Test
    fun `the Shizuku switch is on only when Shizuku is running and allowed`() {
        val on = ShizukuConnectionStatus.entries.filter { PermissionSwitches.shizukuOn(it) }
        assertEquals(listOf(ShizukuConnectionStatus.PERMANENT_READY, ShizukuConnectionStatus.SHIZUKU_READY), on)
        ShizukuConnectionStatus.entries.forEach { s ->
            assertEquals(s.name, PermissionSwitches.shizukuOn(s), PermissionSwitches.rows(mixed.copy(shizuku = s)).last().granted)
        }
    }

    @Test
    fun `tapping a permission switch opens its phone settings screen`() {
        val s = ShizukuConnectionStatus.NOT_INSTALLED
        for (granted in listOf(true, false)) {
            assertEquals(PermissionScreen.ACCESSIBILITY, PermissionSwitches.screen("accessibility", granted, 35, s))
            assertEquals(PermissionScreen.OVERLAY, PermissionSwitches.screen("overlay", granted, 35, s))
            assertEquals(PermissionScreen.USAGE_ACCESS, PermissionSwitches.screen("usage", granted, 35, s))
            assertEquals(PermissionScreen.EXACT_ALARM, PermissionSwitches.screen("alarm", granted, 31, s))
            assertEquals(PermissionScreen.APP_DETAILS, PermissionSwitches.screen("alarm", granted, 30, s))
            assertEquals(PermissionScreen.APP_DETAILS, PermissionSwitches.screen("phone", granted, 35, s))
        }
        assertEquals(PermissionScreen.SHIZUKU_PERMISSION, PermissionSwitches.screen("shizuku", false, 35, ShizukuConnectionStatus.NEED_PERMISSION))
        listOf(ShizukuConnectionStatus.NOT_INSTALLED, ShizukuConnectionStatus.NEED_START, ShizukuConnectionStatus.SHIZUKU_READY).forEach {
            assertEquals(it.name, PermissionScreen.SHIZUKU_APP, PermissionSwitches.screen("shizuku", PermissionSwitches.shizukuOn(it), 35, it))
        }
        assertNull(PermissionSwitches.screen("nope", true, 35, s))
        // The rows come only from the phone's state: a tap never flips a switch by itself.
        val settings = V18Source.read("focusguard/ui/screens/SettingsScreen.kt")
        assertTrue(settings.contains("trailing = RowTrailing.Switch(p.granted) { onPermission(p.key) }"))
        assertFalse("the old 켜기 button is gone", settings.contains("Text(\"켜기\""))
    }

    @Test
    fun `a granted battery exception opens the list where it can be turned off`() {
        val s = ShizukuConnectionStatus.NOT_INSTALLED
        assertEquals(PermissionScreen.BATTERY_LIST, PermissionSwitches.screen("battery", true, 35, s))
        assertEquals(PermissionScreen.BATTERY_REQUEST, PermissionSwitches.screen("battery", false, 35, s))
    }

    @Test
    fun `permission switches carry the settings helper line`() {
        assertEquals("켜거나 끄면 휴대폰 설정 화면이 열려요", PermissionSwitches.HELPER)
        val settings = V18Source.function("focusguard/ui/screens/SettingsScreen.kt", "fun SettingsScreen(")
        assertTrue(settings.contains("PermissionSwitches.HELPER"))
    }
}
