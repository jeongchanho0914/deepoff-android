package pony.tothemoon.focusguard.ui.theme

import pony.tothemoon.focusguard.ui.theme.ColorMath.mix
import pony.tothemoon.focusguard.ui.theme.ColorMath.rgb
import pony.tothemoon.focusguard.ui.theme.ColorMath.withAlpha

/** The three approved palettes (DESIGN.md v8 + v13 additions). Vermillion is the default. */
enum class PaletteId(val key: String, val label: String) {
    VERMILLION("vermillion", "버밀리언"),
    PURPLE("purple", "딥 퍼플"),
    BLUE("blue", "블루"),
    ;

    companion object {
        fun fromKey(key: String?): PaletteId? = entries.firstOrNull { it.key == key }
    }
}

/** 화면 모드. With nothing saved the app opens light (v18); 시스템 follows the phone. */
enum class ThemeMode(val key: String, val label: String) {
    SYSTEM("system", "시스템"),
    DARK("dark", "어둡게"),
    LIGHT("light", "밝게"),
    ;

    fun resolveDark(systemDark: Boolean): Boolean = when (this) {
        SYSTEM -> systemDark
        DARK -> true
        LIGHT -> false
    }

    companion object {
        fun fromKey(key: String?): ThemeMode? = entries.firstOrNull { it.key == key }
    }
}

/** 설정 › 화면 › 잠그기 카드 모양 (DESIGN.md v10 §2): 1 한 줄 막대 · 2 하루 타임라인 · 3 두 막대. */
enum class HomeCardShape(val number: Int, val label: String) {
    BAR(1, "한 줄 막대"),
    TIMELINE(2, "하루 타임라인"),
    TWO_BARS(3, "두 막대"),
    ;

    companion object {
        fun fromNumber(n: Int?): HomeCardShape? = entries.firstOrNull { it.number == n }
    }
}

/**
 * The raw palette channels from the mockup's `app.css` (`--ivory --black --verm --wash --sr --gs --gsl --gr --glr --shr`).
 * Everything else in [DeepOffTokens] is derived from these by alpha or `color-mix`, as in the mockup.
 */
data class PaletteSpec(
    val id: PaletteId,
    /** Light colour: text on dark, ground in light mode. */
    val ivory: Int,
    /** Dark colour: ground in dark mode, text in light mode. */
    val black: Int,
    /** The one signature colour (buttons, switches, today ring, hold fill). */
    val accent: Int,
    /** Colour of the backdrop wash and hero gradients (= accent except purple). */
    val wash: Int,
    /** Wash alpha multiplier (`--wk`): dark / light. Purple's wash is dark, so it is boosted. */
    val washBoostDark: Float,
    val washBoostLight: Float,
    /** Top-right blob tint (`--sr`). */
    val sparkle: Int,
    val glassSolidDark: Int,
    val glassSolidLight: Int,
    val shadowTint: Int,
    val accentTextDark: Int,
    val accentTextLight: Int,
    val onAccent: Int,
    val blobCAlphaDark: Float,
    val blobCAlphaLight: Float,
    /** Light-mode top-right blob (`--blob-b`). */
    val blobBLight: Int,
    /** Character body gradient in light mode (`--eb1`, `--eb2`). */
    val bodyLight: Pair<Int, Int>,
    /** Data mixes (`--d-violet`, `--d-yellow`): salmon and peach. */
    val salmon: Int,
    val peach: Int,
)

object Palettes {
    private val WHITE = rgb(0xFFFFFF)

    val Vermillion: PaletteSpec = run {
        val ivory = rgb(0xF4EDE8)
        val black = rgb(0x0B0501)
        val verm = rgb(0xFD340F)
        PaletteSpec(
            id = PaletteId.VERMILLION,
            ivory = ivory, black = black, accent = verm, wash = verm,
            washBoostDark = 1f, washBoostLight = 1f,
            sparkle = rgb(0xF9A58D),
            glassSolidDark = rgb(0x1E1512), glassSolidLight = rgb(0xFAF6F3),
            shadowTint = rgb(0x782814),
            accentTextDark = verm, accentTextLight = mix(verm, 0.72f, black),
            onAccent = black,
            blobCAlphaDark = 0.30f, blobCAlphaLight = 0.22f,
            blobBLight = withAlpha(WHITE, 0.7f),
            bodyLight = mix(black, 0.82f, ivory) to black,
            salmon = mix(verm, 0.62f, ivory), peach = mix(verm, 0.32f, ivory),
        )
    }

    val Purple: PaletteSpec = run {
        val ivory = rgb(0xF3ECFA)
        val black = rgb(0x070707)
        val orange = rgb(0xE46701)
        val deepPurple = rgb(0x370B7A)
        val lavender = rgb(0x9662DE)
        PaletteSpec(
            id = PaletteId.PURPLE,
            ivory = ivory, black = black, accent = orange, wash = deepPurple,
            washBoostDark = 2.1f, washBoostLight = 1.1f,
            sparkle = lavender,
            glassSolidDark = rgb(0x1A0F2E), glassSolidLight = rgb(0xF7F3FC),
            shadowTint = deepPurple,
            accentTextDark = orange, accentTextLight = mix(orange, 0.66f, black),
            onAccent = black,
            blobCAlphaDark = 0.34f, blobCAlphaLight = 0.24f,
            blobBLight = withAlpha(lavender, 0.32f),
            bodyLight = rgb(0x2A1B44) to black,
            salmon = mix(deepPurple, 0.80f, ivory), peach = mix(orange, 0.38f, ivory),
        )
    }

    val Blue: PaletteSpec = run {
        val white = rgb(0xFEFEFE)
        val black = rgb(0x000000)
        val blue = rgb(0x0026FC)
        PaletteSpec(
            id = PaletteId.BLUE,
            ivory = white, black = black, accent = blue, wash = blue,
            washBoostDark = 1f, washBoostLight = 1f,
            sparkle = rgb(0x8CA0FF),
            glassSolidDark = rgb(0x0B0F24), glassSolidLight = rgb(0xF8F9FF),
            shadowTint = rgb(0x00148C),
            // Blue on black is 2.7:1, so small accent text on the dark ground uses #667CFD (5.9:1).
            accentTextDark = rgb(0x667CFD), accentTextLight = blue,
            onAccent = white,
            blobCAlphaDark = 0.30f, blobCAlphaLight = 0.22f,
            blobBLight = withAlpha(rgb(0x8CA0FF), 0.3f),
            bodyLight = rgb(0x1A1F33) to black,
            salmon = mix(blue, 0.62f, white), peach = mix(blue, 0.32f, white),
        )
    }

    fun of(id: PaletteId): PaletteSpec = when (id) {
        PaletteId.VERMILLION -> Vermillion
        PaletteId.PURPLE -> Purple
        PaletteId.BLUE -> Blue
    }
}

/**
 * Resolved colour tokens for one palette × mode, as packed ARGB ints (see [ColorMath]).
 * Names follow the mockup's CSS custom properties; the Compose layer wraps them in `Color`.
 */
data class DeepOffTokens(
    val palette: PaletteId,
    val isDark: Boolean,
    /** `--bg`: the screen ground. */
    val ground: Int,
    /** `--ink`, `--ink-2` (78/76 %), `--ink-3` (58/60 %). */
    val text: Int,
    val text2: Int,
    val text3: Int,
    /** Settings screen secondary text (80 %, DESIGN.md v7 §4). */
    val textSettings: Int,
    val hairline: Int,
    /** `--tile`, `--tile-2`: quiet fills inside glass. */
    val tile: Int,
    val tile2: Int,
    /** `--glass`, `--glass-2`: translucent glass fills (blur mode). */
    val glass: Int,
    val glass2: Int,
    /** `--glass-solid`: opaque glass for API < 31, reduce transparency and battery saver. */
    val glassSolid: Int,
    /** Bottom sheet fill: solid glass at 62 % (dark) / 72 % (light), blurred 22. */
    val sheet: Int,
    val shadow: Int,
    val accent: Int,
    val onAccent: Int,
    /** `--vt`: the accent when used as small text or a thin mark, contrast-safe on [ground]. */
    val accentText: Int,
    val wash: Int,
    /** Backdrop blobs (`--blob-a/b/c`). */
    val blobA: Int,
    val blobB: Int,
    val blobC: Int,
    /** Rim light stops (`--rim`): top-left highlight → fade → bottom-right accent trace. */
    val rimStart: Int,
    val rimMid: Int,
    val rimLow: Int,
    val rimEnd: Int,
    /** Data mixes: salmon, peach, ivory, ash. */
    val dataSalmon: Int,
    val dataPeach: Int,
    val dataIvory: Int,
    val dataAsh: Int,
    /** Character defaults (`--eb1`, `--eb2`, `--eb-line`, `--eye`). */
    val bodyTop: Int,
    val bodyBottom: Int,
    val bodyLine: Int,
    val eye: Int,
    /** Palette channels, for characters and accessories that mix them. */
    val ivory: Int,
    val black: Int,
) {
    companion object {
        private val WHITE = ColorMath.rgb(0xFFFFFF)
        private val PURE_BLACK = ColorMath.rgb(0x000000)

        fun of(id: PaletteId, dark: Boolean): DeepOffTokens = of(Palettes.of(id), dark)

        fun of(p: PaletteSpec, dark: Boolean): DeepOffTokens = if (dark) {
            DeepOffTokens(
                palette = p.id, isDark = true,
                ground = p.black,
                text = p.ivory,
                text2 = withAlpha(p.ivory, 0.78f),
                text3 = withAlpha(p.ivory, 0.58f),
                textSettings = withAlpha(p.ivory, 0.80f),
                hairline = withAlpha(p.ivory, 0.09f),
                tile = withAlpha(p.ivory, 0.06f),
                tile2 = withAlpha(p.ivory, 0.11f),
                glass = withAlpha(p.ivory, 0.075f),
                glass2 = withAlpha(p.ivory, 0.13f),
                glassSolid = p.glassSolidDark,
                sheet = withAlpha(p.glassSolidDark, 0.62f),
                shadow = withAlpha(PURE_BLACK, 0.40f),
                accent = p.accent,
                onAccent = p.onAccent,
                accentText = p.accentTextDark,
                wash = p.wash,
                blobA = withAlpha(p.wash, (0.62f * p.washBoostDark).coerceAtMost(1f)),
                blobB = withAlpha(p.sparkle, 0.36f),
                blobC = withAlpha(p.accent, p.blobCAlphaDark),
                rimStart = withAlpha(p.ivory, 0.62f),
                rimMid = withAlpha(p.ivory, 0.10f),
                rimLow = withAlpha(p.ivory, 0.03f),
                rimEnd = withAlpha(p.accent, 0.42f),
                dataSalmon = p.salmon,
                dataPeach = p.peach,
                dataIvory = p.ivory,
                dataAsh = mix(p.ivory, 0.62f, p.black),
                bodyTop = withAlpha(p.ivory, 0.26f),
                bodyBottom = withAlpha(p.ivory, 0.07f),
                bodyLine = withAlpha(p.ivory, 0.28f),
                eye = p.ivory,
                ivory = p.ivory,
                black = p.black,
            )
        } else {
            DeepOffTokens(
                palette = p.id, isDark = false,
                ground = p.ivory,
                text = p.black,
                text2 = withAlpha(p.black, 0.76f),
                text3 = withAlpha(p.black, 0.60f),
                textSettings = withAlpha(p.black, 0.80f),
                hairline = withAlpha(p.black, 0.09f),
                tile = withAlpha(WHITE, 0.5f),
                tile2 = withAlpha(WHITE, 0.72f),
                glass = withAlpha(WHITE, 0.42f),
                glass2 = withAlpha(WHITE, 0.66f),
                glassSolid = p.glassSolidLight,
                sheet = withAlpha(p.glassSolidLight, 0.72f),
                shadow = withAlpha(p.shadowTint, 0.16f),
                accent = p.accent,
                onAccent = p.onAccent,
                accentText = p.accentTextLight,
                wash = p.wash,
                blobA = withAlpha(p.wash, (0.5f * p.washBoostLight).coerceAtMost(1f)),
                blobB = p.blobBLight,
                blobC = withAlpha(p.accent, p.blobCAlphaLight),
                rimStart = withAlpha(WHITE, 0.95f),
                rimMid = withAlpha(WHITE, 0.30f),
                rimLow = withAlpha(p.black, 0.04f),
                rimEnd = withAlpha(p.accent, 0.38f),
                dataSalmon = p.salmon,
                dataPeach = p.peach,
                dataIvory = p.ivory,
                dataAsh = mix(p.ivory, 0.62f, p.black),
                bodyTop = p.bodyLight.first,
                bodyBottom = p.bodyLight.second,
                bodyLine = withAlpha(p.black, 0.20f),
                eye = p.ivory,
                ivory = p.ivory,
                black = p.black,
            )
        }
    }
}
