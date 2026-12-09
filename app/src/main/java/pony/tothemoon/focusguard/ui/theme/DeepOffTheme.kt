package pony.tothemoon.focusguard.ui.theme

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Build
import android.os.PowerManager
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.core.content.ContextCompat
import pony.tothemoon.focusguard.ui.LocalDeepOffPalette
import pony.tothemoon.focusguard.ui.legacyPaletteOf

/** [DeepOffTokens] as Compose colours. Names follow the mockup's CSS tokens. */
@Immutable
class DeepOffColors(val tokens: DeepOffTokens) {
    val isDark: Boolean get() = tokens.isDark
    val palette: PaletteId get() = tokens.palette
    val ground = Color(tokens.ground)
    val text = Color(tokens.text)
    val text2 = Color(tokens.text2)
    val text3 = Color(tokens.text3)
    val textSettings = Color(tokens.textSettings)
    val hairline = Color(tokens.hairline)
    val tile = Color(tokens.tile)
    val tile2 = Color(tokens.tile2)
    val glass = Color(tokens.glass)
    val glass2 = Color(tokens.glass2)
    val glassSolid = Color(tokens.glassSolid)
    val sheet = Color(tokens.sheet)
    val shadow = Color(tokens.shadow)
    val accent = Color(tokens.accent)
    val onAccent = Color(tokens.onAccent)
    val accentText = Color(tokens.accentText)
    val wash = Color(tokens.wash)
    val blobA = Color(tokens.blobA)
    val blobB = Color(tokens.blobB)
    val blobC = Color(tokens.blobC)
    val rim = listOf(Color(tokens.rimStart), Color(tokens.rimMid), Color(tokens.rimLow), Color(tokens.rimEnd))
    val dataSalmon = Color(tokens.dataSalmon)
    val dataPeach = Color(tokens.dataPeach)
    val dataIvory = Color(tokens.dataIvory)
    val dataAsh = Color(tokens.dataAsh)
    val paper = Color(tokens.ivory)
    val ink = Color(tokens.black)

    companion object {
        fun of(palette: PaletteId, dark: Boolean) = DeepOffColors(DeepOffTokens.of(palette, dark))
    }
}

val LocalDeepOffColors = staticCompositionLocalOf { DeepOffColors.of(PaletteId.VERMILLION, dark = true) }
val LocalThemeSettings = staticCompositionLocalOf { ThemeSettings() }
val LocalGlassMode = staticCompositionLocalOf { GlassMode.SOLID }
val LocalDeepOffMotion = staticCompositionLocalOf { DeepOffMotion.Default }
val LocalDeepOffType = staticCompositionLocalOf { DeepOffType.Default }

/** `DeepOff.colors`, `DeepOff.type` … like `MaterialTheme`. */
object DeepOff {
    val colors: DeepOffColors @Composable @ReadOnlyComposable get() = LocalDeepOffColors.current
    val type: DeepOffType @Composable @ReadOnlyComposable get() = LocalDeepOffType.current
    val motion: DeepOffMotion @Composable @ReadOnlyComposable get() = LocalDeepOffMotion.current
    val glassMode: GlassMode @Composable @ReadOnlyComposable get() = LocalGlassMode.current
    val settings: ThemeSettings @Composable @ReadOnlyComposable get() = LocalThemeSettings.current
}

private fun Context.isPowerSave(): Boolean =
    (getSystemService(Context.POWER_SERVICE) as? PowerManager)?.isPowerSaveMode == true

/** Battery saver on/off, kept current while composed. */
@Composable
fun rememberPowerSaveMode(): Boolean {
    val context = LocalContext.current
    if (LocalInspectionMode.current) return false
    var powerSave by remember { mutableStateOf(context.isPowerSave()) }
    DisposableEffect(context) {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(c: Context, intent: Intent) {
                powerSave = c.isPowerSave()
            }
        }
        ContextCompat.registerReceiver(
            context,
            receiver,
            IntentFilter(PowerManager.ACTION_POWER_SAVE_MODE_CHANGED),
            ContextCompat.RECEIVER_NOT_EXPORTED,
        )
        onDispose { runCatching { context.unregisterReceiver(receiver) } }
    }
    return powerSave
}

fun materialSchemeOf(c: DeepOffColors): ColorScheme {
    val base = if (c.isDark) darkColorScheme() else lightColorScheme()
    return base.copy(
        primary = c.accent,
        onPrimary = c.onAccent,
        secondary = c.text2,
        onSecondary = c.ground,
        background = c.ground,
        onBackground = c.text,
        surface = c.glassSolid,
        onSurface = c.text,
        surfaceVariant = c.glassSolid,
        onSurfaceVariant = c.text2,
        outline = c.hairline,
        outlineVariant = c.hairline,
        error = c.accentText,
        onError = c.onAccent,
    )
}

/**
 * The DeepOff theme: palette × mode from [settings] (mode SYSTEM follows the system), glass mode from
 * the API level, reduce transparency and battery saver, motion from the system animator scale.
 * Also provides the legacy `LocalDeepOffPalette` so pre-redesign screens pick up the new colours.
 */
@Composable
fun DeepOffTheme(
    settings: ThemeSettings = ThemeSettings(),
    systemDark: Boolean = isSystemInDarkTheme(),
    motionPolicy: MotionPolicy = rememberSystemMotionPolicy(),
    powerSave: Boolean = rememberPowerSaveMode(),
    sdkInt: Int = Build.VERSION.SDK_INT,
    content: @Composable () -> Unit,
) {
    val dark = settings.mode.resolveDark(systemDark)
    val colors = remember(settings.palette, dark) { DeepOffColors.of(settings.palette, dark) }
    val glassMode = GlassPolicy.modeFor(sdkInt, settings.reduceTransparency, powerSave)
    val motion = remember(motionPolicy) { DeepOffMotion(motionPolicy) }
    CompositionLocalProvider(
        LocalThemeSettings provides settings,
        LocalDeepOffColors provides colors,
        LocalGlassMode provides glassMode,
        LocalDeepOffMotion provides motion,
        LocalDeepOffType provides DeepOffType.Default,
        LocalDeepOffPalette provides remember(colors) { legacyPaletteOf(colors) },
    ) {
        MaterialTheme(colorScheme = remember(colors) { materialSchemeOf(colors) }, content = content)
    }
}
