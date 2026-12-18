package pony.tothemoon.focusguard.ui.theme

/**
 * What the user chose in 설정 › 화면. Stored in the app-settings DataStore
 * (see `AppSettingPreference.themeSettingsFlow`) and provided to Compose through
 * [LocalThemeSettings].
 */
data class ThemeSettings(
    /** v18: with nothing saved the app opens light with the deep purple theme; a saved choice wins. */
    val palette: PaletteId = PaletteId.PURPLE,
    val mode: ThemeMode = ThemeMode.LIGHT,
    val homeCardShape: HomeCardShape = HomeCardShape.BAR,
    /** Solid glass instead of blur, independent of the API level (accessibility / preference). */
    val reduceTransparency: Boolean = false,
)

/** The stored form of [ThemeSettings]: plain strings/ints/booleans, one DataStore key each. */
data class StoredThemeSettings(
    val palette: String?,
    val mode: String?,
    val homeCardShape: Int?,
    val reduceTransparency: Boolean?,
    /** The pre-redesign `dark_theme_enabled` switch, used only when no [mode] was stored yet. */
    val legacyDarkTheme: Boolean? = null,
)

object ThemeSettingsCodec {
    fun decode(stored: StoredThemeSettings): ThemeSettings {
        val defaults = ThemeSettings()
        val mode = ThemeMode.fromKey(stored.mode)
            ?: when (stored.legacyDarkTheme) {
                true -> ThemeMode.DARK
                false -> ThemeMode.LIGHT
                null -> defaults.mode
            }
        return ThemeSettings(
            palette = PaletteId.fromKey(stored.palette) ?: defaults.palette,
            mode = mode,
            homeCardShape = HomeCardShape.fromNumber(stored.homeCardShape) ?: defaults.homeCardShape,
            reduceTransparency = stored.reduceTransparency ?: defaults.reduceTransparency,
        )
    }

    fun encode(settings: ThemeSettings): StoredThemeSettings = StoredThemeSettings(
        palette = settings.palette.key,
        mode = settings.mode.key,
        homeCardShape = settings.homeCardShape.number,
        reduceTransparency = settings.reduceTransparency,
    )
}
