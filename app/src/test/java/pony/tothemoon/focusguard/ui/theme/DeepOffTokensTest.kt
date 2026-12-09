package pony.tothemoon.focusguard.ui.theme

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import pony.tothemoon.focusguard.ui.theme.ColorMath.contrast
import pony.tothemoon.focusguard.ui.theme.ColorMath.contrastOver
import pony.tothemoon.focusguard.ui.theme.ColorMath.rgb

class DeepOffTokensTest {

    private fun hex(c: Int) = String.format("#%06X", c and 0xFFFFFF)
    private val all = PaletteId.entries.flatMap { p -> listOf(true, false).map { DeepOffTokens.of(p, it) } }

    @Test
    fun `each palette uses exactly its three brand colours`() {
        val expected = mapOf(
            PaletteId.VERMILLION to Triple("#0B0501", "#F4EDE8", "#FD340F"),
            PaletteId.PURPLE to Triple("#070707", "#F3ECFA", "#E46701"),
            PaletteId.BLUE to Triple("#000000", "#FEFEFE", "#0026FC"),
        )
        for ((id, colours) in expected) {
            val t = DeepOffTokens.of(id, dark = true)
            assertEquals("$id ground", colours.first, hex(t.ground))
            assertEquals("$id text", colours.second, hex(t.text))
            assertEquals("$id accent", colours.third, hex(t.accent))
            assertEquals("$id ground is opaque", 0xFF, ColorMath.alpha(t.ground))
        }
        assertEquals("purple wash is deep purple", "#370B7A", hex(DeepOffTokens.of(PaletteId.PURPLE, true).wash))
    }

    @Test
    fun `light mode swaps ground and text`() {
        for (id in PaletteId.entries) {
            val dark = DeepOffTokens.of(id, dark = true)
            val light = DeepOffTokens.of(id, dark = false)
            assertFalse(light.isDark)
            assertEquals("$id light ground", hex(dark.text), hex(light.ground))
            assertEquals("$id light text", hex(dark.ground), hex(light.text))
            assertEquals("$id accent unchanged", hex(dark.accent), hex(light.accent))
        }
    }

    @Test
    fun `text on accent is black for vermillion and purple and white for blue`() {
        for (dark in listOf(true, false)) {
            assertEquals("#0B0501", hex(DeepOffTokens.of(PaletteId.VERMILLION, dark).onAccent))
            assertEquals("#070707", hex(DeepOffTokens.of(PaletteId.PURPLE, dark).onAccent))
            assertEquals("#FEFEFE", hex(DeepOffTokens.of(PaletteId.BLUE, dark).onAccent))
        }
    }

    @Test
    fun `accent as small text stays above 4 point 5 to 1 in every palette and mode`() {
        for (t in all) {
            val ratio = contrastOver(t.accentText, t.ground)
            assertTrue("${t.palette} dark=${t.isDark} accent text $ratio", ratio >= 4.5)
        }
        assertEquals("#667CFD", hex(DeepOffTokens.of(PaletteId.BLUE, dark = true).accentText))
        // The raw blue would fail on black: this is why the token exists.
        assertTrue(contrast(rgb(0x0026FC), rgb(0x000000)) < 4.5)
    }

    @Test
    fun `primary and secondary text pass AA over the ground in every palette and mode`() {
        for (t in all) {
            val label = "${t.palette} dark=${t.isDark}"
            assertTrue("$label text", contrastOver(t.text, t.ground) >= 7.0)
            assertTrue("$label text2", contrastOver(t.text2, t.ground) >= 4.5)
            assertTrue("$label text3", contrastOver(t.text3, t.ground) >= 4.5)
            assertTrue("$label settings sub ≥7 on solid glass", contrastOver(t.textSettings, t.glassSolid) >= 7.0)
        }
    }

    @Test
    fun `button text on the accent passes AA in every palette`() {
        for (t in all) {
            val ratio = contrast(t.onAccent, t.accent)
            assertTrue("${t.palette} on-accent $ratio", ratio >= 4.5)
        }
    }

    @Test
    fun `system mode follows the system dark flag`() {
        assertTrue(ThemeMode.SYSTEM.resolveDark(systemDark = true))
        assertFalse(ThemeMode.SYSTEM.resolveDark(systemDark = false))
        assertTrue(ThemeMode.DARK.resolveDark(systemDark = false))
        assertFalse(ThemeMode.LIGHT.resolveDark(systemDark = true))
    }
}
