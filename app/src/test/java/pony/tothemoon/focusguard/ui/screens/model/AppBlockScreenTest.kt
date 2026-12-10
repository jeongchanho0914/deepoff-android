package pony.tothemoon.focusguard.ui.screens.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneId

class AppBlockScreenTest {
    private val kst = ZoneId.of("Asia/Seoul")
    private fun ms(h: Int, m: Int, s: Int = 0, day: Int = 10) =
        LocalDateTime.of(2026, 12, day, h, m, s).atZone(kst).toInstant().toEpochMilli()

    private fun visibleText(m: AppBlockScreenModel) = listOf(m.chip, m.title, m.line, m.action) + m.alwaysOpen.map { it.label }

    @Test
    fun `앱 잠금 차단 화면은 패키지 이름 대신 앱 이름을 보여준다`() {
        val m = AppBlockScreen.model("com.android.chrome", "크롬", endLine = null)
        assertEquals("크롬은 지금 잠겨 있어요", m.title)
        assertEquals("크롬", m.appLabel)
        assertEquals("com.android.chrome", m.iconPackage)
        assertEquals("앱 잠금 중", m.chip)
        visibleText(m).forEach { assertFalse(it, it.contains("com.")) }
        assertEquals("YouTube는 지금 잠겨 있어요", AppBlockScreen.model("com.google.android.youtube", "YouTube", null).title)
    }

    @Test
    fun `앱 이름을 모르면 패키지 이름 대신 이 앱이라고 쓴다`() {
        for (label in listOf(null, "", "  ", "com.android.chrome")) {
            val m = AppBlockScreen.model("com.android.chrome", label, endLine = null)
            assertEquals("이 앱은 지금 잠겨 있어요", m.title)
            assertEquals("이 앱", m.appLabel)
            visibleText(m).forEach { assertFalse(it, it.contains("com.")) }
        }
    }

    @Test
    fun `앱 잠금 차단 화면에도 긴급전화와 전화와 알람이 항상 있다`() {
        val m = AppBlockScreen.model("com.android.chrome", "크롬", endLine = null)
        assertEquals(listOf(AlwaysOpen.EMERGENCY_CALL, AlwaysOpen.PHONE, AlwaysOpen.ALARM), m.alwaysOpen)
        assertEquals("확인", m.action)
    }

    @Test
    fun `앱이 다시 만들어지거나 최근 앱에서 열리면 지난 차단 화면을 다시 띄우지 않는다`() {
        assertEquals(true, AppBlockScreen.showFromLaunch(restored = false, launchedFromHistory = false))
        assertEquals(false, AppBlockScreen.showFromLaunch(restored = true, launchedFromHistory = false))
        assertEquals(false, AppBlockScreen.showFromLaunch(restored = false, launchedFromHistory = true))
        assertEquals(false, AppBlockScreen.showFromLaunch(restored = true, launchedFromHistory = true))
    }

    @Test
    fun `앱 잠금 차단 화면은 잠금이 끝나는 시각을 보여준다`() {
        val today = AppBlockScreen.endLine(nowMs = ms(16, 30), endMs = ms(16, 41), zone = kst)
        assertEquals("오후 4:41에 잠금이 끝나요", today)
        assertEquals(today, AppBlockScreen.model("com.android.chrome", "크롬", today).line)
        assertEquals("내일 오전 12:10에 잠금이 끝나요", AppBlockScreen.endLine(nowMs = ms(23, 50), endMs = ms(0, 10, day = 11), zone = kst))
        assertEquals("집중 잠금이 끝나면 다시 열 수 있어요", AppBlockScreen.model("com.android.chrome", "크롬", null).line)
        assertEquals(null, AppBlockScreen.endLine(nowMs = ms(16, 30), endMs = ms(16, 30), zone = kst))
    }
}
