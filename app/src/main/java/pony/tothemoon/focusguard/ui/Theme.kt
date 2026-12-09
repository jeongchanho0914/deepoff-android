package pony.tothemoon.focusguard.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle

/**
 * Tactile Obsidian (Dark) & Warm Paper (Light) 3-tier matte design tokens.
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

val DarkDeepOffPalette = DeepOffPalette(
    isDark = true,
    canvas = Color(0xFF090A0D),
    surface = Color(0xFF14161B),
    surfaceElevated = Color(0xFF1E2128),
    textPrimary = Color(0xFFF5F7FA),
    textSecondary = Color(0xFF949BA8),
    textTertiary = Color(0xFF5C6370),
    accent = Color(0xFFFF6B00),
    accentSoft = Color(0x24FF6B00),
    danger = Color(0xFFEF4444),
    dangerSoft = Color(0x24EF4444),
    live = Color(0xFF22C55E),
    liveSoft = Color(0x2422C55E),
    divider = Color(0xFF23262F),
)

val LightDeepOffPalette = DeepOffPalette(
    isDark = false,
    canvas = Color(0xFFF5F6F8),
    surface = Color(0xFFFFFFFF),
    surfaceElevated = Color(0xFFECEEF2),
    textPrimary = Color(0xFF111318),
    textSecondary = Color(0xFF5D6472),
    textTertiary = Color(0xFF8F96A3),
    accent = Color(0xFFF06000),
    accentSoft = Color(0x1AF06000),
    danger = Color(0xFFDC2626),
    dangerSoft = Color(0x1ADC2626),
    live = Color(0xFF16A34A),
    liveSoft = Color(0x1A16A34A),
    divider = Color(0xFFE2E5EC),
)

val LocalDeepOffPalette = staticCompositionLocalOf { DarkDeepOffPalette }

val TabularTextStyle = TextStyle(fontFeatureSettings = "tnum")

/**
 * Backward-compatible color tokens mapped to Tactile Obsidian palette.
 */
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
    val AccentSoft = Color(0xFFFF8C38)
    val DangerSubtle = DarkDeepOffPalette.danger
    val LiveGreen = DarkDeepOffPalette.live

    val SpecularBorderBrush = Brush.linearGradient(
        colors = listOf(Color.Transparent, Color.Transparent),
    )

    val PrimaryCtaBrush = Brush.verticalGradient(
        colors = listOf(Color(0xFFFF6B00), Color(0xFFE55D00)),
    )
}

@Composable
fun themeAccentColor(): Color = LocalDeepOffPalette.current.accent

private val DeepOffDarkScheme = darkColorScheme(
    primary = DarkDeepOffPalette.accent,
    onPrimary = DarkDeepOffPalette.onAccent,
    secondary = DarkDeepOffPalette.textSecondary,
    onSecondary = DarkDeepOffPalette.canvas,
    background = DarkDeepOffPalette.canvas,
    onBackground = DarkDeepOffPalette.textPrimary,
    surface = DarkDeepOffPalette.surface,
    onSurface = DarkDeepOffPalette.textPrimary,
    surfaceVariant = DarkDeepOffPalette.surfaceElevated,
    onSurfaceVariant = DarkDeepOffPalette.textSecondary,
    outline = DarkDeepOffPalette.divider,
    error = DarkDeepOffPalette.danger,
    onError = Color.White,
)

private val DeepOffLightScheme = lightColorScheme(
    primary = LightDeepOffPalette.accent,
    onPrimary = LightDeepOffPalette.onAccent,
    secondary = LightDeepOffPalette.textSecondary,
    onSecondary = LightDeepOffPalette.surface,
    background = LightDeepOffPalette.canvas,
    onBackground = LightDeepOffPalette.textPrimary,
    surface = LightDeepOffPalette.surface,
    onSurface = LightDeepOffPalette.textPrimary,
    surfaceVariant = LightDeepOffPalette.surfaceElevated,
    onSurfaceVariant = LightDeepOffPalette.textSecondary,
    outline = LightDeepOffPalette.divider,
    error = LightDeepOffPalette.danger,
    onError = Color.White,
)

@Composable
fun FocusGuardProTheme(
    darkTheme: Boolean = true,
    @Suppress("UNUSED_PARAMETER") themeStyle: String = "CLASSIC",
    content: @Composable () -> Unit,
) {
    val palette = if (darkTheme) DarkDeepOffPalette else LightDeepOffPalette
    val colorScheme = if (darkTheme) DeepOffDarkScheme else DeepOffLightScheme

    CompositionLocalProvider(LocalDeepOffPalette provides palette) {
        MaterialTheme(
            colorScheme = colorScheme,
            content = content,
        )
    }
}
