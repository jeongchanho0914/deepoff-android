package pony.tothemoon.focusguard.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import pony.tothemoon.focusguard.ui.theme.DeepOffTheme
import pony.tothemoon.focusguard.ui.theme.GlassBackdrop
import pony.tothemoon.focusguard.ui.theme.MotionPolicy
import pony.tothemoon.focusguard.ui.theme.PaletteId
import pony.tothemoon.focusguard.ui.theme.ThemeMode
import pony.tothemoon.focusguard.ui.theme.ThemeSettings

/** Theme + wash for `@Preview`s and the debug gallery (no system lookups, so previews render). */
@Composable
internal fun PreviewSurface(
    palette: PaletteId = PaletteId.VERMILLION,
    dark: Boolean = true,
    content: @Composable () -> Unit,
) {
    DeepOffTheme(
        settings = ThemeSettings(palette = palette, mode = if (dark) ThemeMode.DARK else ThemeMode.LIGHT),
        systemDark = dark,
        motionPolicy = MotionPolicy.Default,
        powerSave = false,
    ) {
        GlassBackdrop {
            Box(Modifier.padding(16.dp)) { content() }
        }
    }
}
