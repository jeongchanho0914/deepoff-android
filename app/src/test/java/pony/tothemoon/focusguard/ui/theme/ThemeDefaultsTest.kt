package pony.tothemoon.focusguard.ui.theme

import org.junit.Assert.assertEquals
import org.junit.Test

class ThemeDefaultsTest {
    private fun stored(palette: String? = null, mode: String? = null, legacyDark: Boolean? = null) =
        StoredThemeSettings(palette = palette, mode = mode, homeCardShape = null, reduceTransparency = null, legacyDarkTheme = legacyDark)

    @Test
    fun `a fresh install opens in light mode with the deep purple theme`() {
        val t = ThemeSettingsCodec.decode(stored())
        assertEquals(PaletteId.PURPLE, t.palette)
        assertEquals(ThemeMode.LIGHT, t.mode)
        assertEquals(ThemeSettings(), t)
        assertEquals("밝게", t.mode.label)
        assertEquals("딥 퍼플", t.palette.label)
    }

    @Test
    fun `a saved theme and mode are kept`() {
        val a = ThemeSettingsCodec.decode(stored("vermillion", "system"))
        assertEquals(PaletteId.VERMILLION, a.palette)
        assertEquals(ThemeMode.SYSTEM, a.mode)
        val b = ThemeSettings(palette = PaletteId.BLUE, mode = ThemeMode.DARK, homeCardShape = HomeCardShape.TIMELINE, reduceTransparency = true)
        assertEquals(b, ThemeSettingsCodec.decode(ThemeSettingsCodec.encode(b)))
        val v = ThemeSettings(palette = PaletteId.VERMILLION, mode = ThemeMode.SYSTEM)
        assertEquals(v, ThemeSettingsCodec.decode(ThemeSettingsCodec.encode(v)))
        // Only the part never saved falls back.
        assertEquals(ThemeMode.LIGHT, ThemeSettingsCodec.decode(stored(palette = "blue")).mode)
        assertEquals(PaletteId.PURPLE, ThemeSettingsCodec.decode(stored(mode = "dark")).palette)
    }

    @Test
    fun `the old dark switch still decides the mode when no mode was saved`() {
        assertEquals(ThemeMode.DARK, ThemeSettingsCodec.decode(stored(legacyDark = true)).mode)
        assertEquals(ThemeMode.LIGHT, ThemeSettingsCodec.decode(stored(legacyDark = false)).mode)
        assertEquals(PaletteId.PURPLE, ThemeSettingsCodec.decode(stored(legacyDark = true)).palette)
        assertEquals(ThemeMode.SYSTEM, ThemeSettingsCodec.decode(stored(mode = "system", legacyDark = true)).mode)
    }
}
