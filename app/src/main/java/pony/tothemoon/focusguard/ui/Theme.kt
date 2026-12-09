package pony.tothemoon.focusguard.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import pony.tothemoon.focusguard.ui.theme.DeepOffColors
import pony.tothemoon.focusguard.ui.theme.DeepOffTheme
import pony.tothemoon.focusguard.ui.theme.PaletteId
import pony.tothemoon.focusguard.ui.theme.ThemeMode
import pony.tothemoon.focusguard.ui.theme.ThemeSettings

/*
 * Compatibility layer for the pre-redesign screens.
 *
 * The design system now lives in `ui/theme/` (DeepOffTheme, DeepOff.colors, glass, motion, type) and
 * `ui/components/`. The names below keep the existing screens compiling and map them onto the new
 * tokens, so they already show the chosen palette and mode. New code should use `DeepOff.colors`.
 */

@Immutable
data class DeepOffPalette(
    val isDark: Boolean,
    val canvas: Color,
    val surface: Color,
    val surfaceElevated: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val textTertiary: Color,
    val accent: Color,
    val accentSoft: Color,
    val danger: Color,
    val dangerSoft: Color,
    val live: Color,
    val liveSoft: Color,
    val divider: Color,
    val onAccent: Color = Color.White,
)

/** Old palette fields mapped onto the new tokens (three colours per palette: no red/green extras). */
fun legacyPaletteOf(c: DeepOffColors): DeepOffPalette = DeepOffPalette(
    isDark = c.isDark,
    canvas = c.ground,
    surface = c.glassSolid,
    surfaceElevated = c.glass2.compositeOverOpaque(c.glassSolid),
    textPrimary = c.text,
    textSecondary = c.text2.compositeOverOpaque(c.ground),
    textTertiary = c.text3.compositeOverOpaque(c.ground),
    accent = c.accent,
    accentSoft = c.accent.copy(alpha = 0.14f),
    danger = c.accentText,
    dangerSoft = c.accent.copy(alpha = 0.14f),
    live = c.accentText,
    liveSoft = c.accent.copy(alpha = 0.14f),
    divider = c.hairline.compositeOverOpaque(c.ground),
    onAccent = c.onAccent,
)

private fun Color.compositeOverOpaque(bottom: Color): Color {
    val a = alpha
    return Color(
        red = red * a + bottom.red * (1f - a),
        green = green * a + bottom.green * (1f - a),
        blue = blue * a + bottom.blue * (1f - a),
        alpha = 1f,
    )
}

val DarkDeepOffPalette: DeepOffPalette = legacyPaletteOf(DeepOffColors.of(PaletteId.VERMILLION, dark = true))
val LightDeepOffPalette: DeepOffPalette = legacyPaletteOf(DeepOffColors.of(PaletteId.VERMILLION, dark = false))

val LocalDeepOffPalette = staticCompositionLocalOf { DarkDeepOffPalette }

val TabularTextStyle = TextStyle(fontFeatureSettings = "tnum")

/** Static colours for code outside composition; Vermillion dark. Prefer `DeepOff.colors`. */
object FocusColors {
    val BgBlack = DarkDeepOffPalette.canvas
    val CardSurface = DarkDeepOffPalette.surface
    val SurfaceElevated = DarkDeepOffPalette.surfaceElevated
    val Divider = DarkDeepOffPalette.divider

    val TextPrimary = DarkDeepOffPalette.textPrimary
    val TextSecondary = DarkDeepOffPalette.textSecondary
    val TextMuted = DarkDeepOffPalette.textTertiary
    val TextOnWhite = DarkDeepOffPalette.canvas

    val PureWhite = Color(0xFFFFFFFF)
    val SilverGlow = DarkDeepOffPalette.textSecondary
    val AccentBlue = DarkDeepOffPalette.accent
    val AccentSoft = DarkDeepOffPalette.danger
    val DangerSubtle = DarkDeepOffPalette.danger
    val LiveGreen = DarkDeepOffPalette.live

    val SpecularBorderBrush = Brush.linearGradient(
        colors = listOf(Color.Transparent, Color.Transparent),
    )

    val PrimaryCtaBrush = Brush.verticalGradient(
        colors = listOf(DarkDeepOffPalette.accent, DarkDeepOffPalette.accent),
    )
}

@Composable
fun themeAccentColor(): Color = LocalDeepOffPalette.current.accent

/**
 * Legacy entry point. With [settings] it is [DeepOffTheme] with the user's palette, mode and glass;
 * without, it keeps the old `darkTheme` switch (Vermillion).
 */
@Composable
fun FocusGuardProTheme(
    darkTheme: Boolean = true,
    @Suppress("UNUSED_PARAMETER") themeStyle: String = "CLASSIC",
    settings: ThemeSettings? = null,
    content: @Composable () -> Unit,
) {
    DeepOffTheme(
        settings = settings ?: ThemeSettings(mode = if (darkTheme) ThemeMode.DARK else ThemeMode.LIGHT),
        content = content,
    )
}
