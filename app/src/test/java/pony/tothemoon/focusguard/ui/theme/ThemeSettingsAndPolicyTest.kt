package pony.tothemoon.focusguard.ui.theme

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.sqrt

class ThemeSettingsAndPolicyTest {

    private val empty = StoredThemeSettings(null, null, null, null, null)

    @Test
    fun `theme settings default to vermillion, system mode and card shape 1`() {
        val s = ThemeSettingsCodec.decode(empty)
        assertEquals(PaletteId.VERMILLION, s.palette)
        assertEquals(ThemeMode.SYSTEM, s.mode)
        assertEquals(1, s.homeCardShape.number)
        assertFalse(s.reduceTransparency)
    }

    @Test
    fun `the legacy dark-theme switch migrates to an explicit mode`() {
        assertEquals(ThemeMode.LIGHT, ThemeSettingsCodec.decode(empty.copy(legacyDarkTheme = false)).mode)
        assertEquals(ThemeMode.DARK, ThemeSettingsCodec.decode(empty.copy(legacyDarkTheme = true)).mode)
        // A stored new mode wins over the legacy switch.
        assertEquals(
            ThemeMode.SYSTEM,
            ThemeSettingsCodec.decode(empty.copy(mode = "system", legacyDarkTheme = false)).mode,
        )
    }

    @Test
    fun `unknown stored values fall back to defaults`() {
        val s = ThemeSettingsCodec.decode(StoredThemeSettings("neon", "sepia", 9, null))
        assertEquals(PaletteId.VERMILLION, s.palette)
        assertEquals(ThemeMode.SYSTEM, s.mode)
        assertEquals(HomeCardShape.BAR, s.homeCardShape)
    }

    @Test
    fun `theme settings round-trip through their stored form`() {
        for (p in PaletteId.entries) for (m in ThemeMode.entries) for (c in HomeCardShape.entries) for (r in listOf(true, false)) {
            val s = ThemeSettings(p, m, c, r)
            assertEquals(s, ThemeSettingsCodec.decode(ThemeSettingsCodec.encode(s)))
        }
    }

    @Test
    fun `glass blurs only on API 31 and up without reduce transparency or battery saver`() {
        assertEquals(GlassMode.BLUR, GlassPolicy.modeFor(31, reduceTransparency = false, powerSave = false))
        assertEquals(GlassMode.BLUR, GlassPolicy.modeFor(35, reduceTransparency = false, powerSave = false))
        assertEquals(GlassMode.SOLID, GlassPolicy.modeFor(30, reduceTransparency = false, powerSave = false))
        assertEquals(GlassMode.SOLID, GlassPolicy.modeFor(28, reduceTransparency = false, powerSave = false))
        assertEquals(GlassMode.SOLID, GlassPolicy.modeFor(34, reduceTransparency = true, powerSave = false))
        assertEquals(GlassMode.SOLID, GlassPolicy.modeFor(34, reduceTransparency = false, powerSave = true))
    }

    @Test
    fun `motion durations scale with the system animator scale and drop to zero when animations are off`() {
        val bases = listOf(MotionTokens.PRESS_MS, MotionTokens.COLOUR_MS, MotionTokens.SWITCH_MS, MotionTokens.ENTRANCE_MS)
        assertEquals(listOf(160, 200, 260, 550), bases)
        assertEquals(bases, bases.map { MotionPolicy(1f).duration(it) })
        assertEquals(listOf(80, 100, 130, 275), bases.map { MotionPolicy(0.5f).duration(it) })
        assertEquals(listOf(0, 0, 0, 0), bases.map { MotionPolicy(0f).duration(it) })
        assertTrue(MotionPolicy(0f).reduceMotion)
        assertFalse(MotionPolicy(0.5f).reduceMotion)
    }

    @Test
    fun `the toast spring matches stiffness 380 damping 34 mass 1`() {
        assertEquals(34f / (2f * sqrt(380f)), MotionTokens.TOAST_DAMPING_RATIO, 1e-6f)
        assertEquals(0.872f, MotionTokens.TOAST_DAMPING_RATIO, 0.001f)
        assertEquals(380f, MotionTokens.TOAST_STIFFNESS)
    }
}
