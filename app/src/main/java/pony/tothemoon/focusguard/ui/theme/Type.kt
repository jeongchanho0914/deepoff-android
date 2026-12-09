package pony.tothemoon.focusguard.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import pony.tothemoon.focusguard.R

/**
 * Fonts (DESIGN.md §2). Both are variable TrueType files in `res/font` (OFL, licences in
 * `assets/licenses/`); weights are selected with `FontVariation` (API 26+, minSdk is 28).
 *
 * Compose cannot chain two font families per glyph the way the CSS stack
 * `"Inter Tight","Pretendard Variable"` does, so:
 * - [DeepOffFonts.Text] = Pretendard Variable for all UI text (its Latin is drawn from Inter, so
 *   Latin and Korean already match),
 * - [DeepOffFonts.Numeric] = Inter Tight for numbers, timers and Latin display text.
 */
@OptIn(ExperimentalTextApi::class)
object DeepOffFonts {
    private val weights = listOf(400, 500, 600, 700, 800)

    private fun variable(resId: Int): FontFamily = FontFamily(
        weights.map { w ->
            Font(resId, FontWeight(w), variationSettings = FontVariation.Settings(FontVariation.weight(w)))
        },
    )

    val Text: FontFamily = variable(R.font.pretendard_variable)
    val Numeric: FontFamily = variable(R.font.inter_tight_variable)
}

/** Type scale (DESIGN.md §2). Body 15/1.45, tracking −0.012em; tabular figures for timers. */
@Immutable
data class DeepOffType(
    val h1: TextStyle,
    val h2: TextStyle,
    val groupTitle: TextStyle,
    val heroNumber: TextStyle,
    val heroNumberLarge: TextStyle,
    val timer: TextStyle,
    val title: TextStyle,
    val rowTitle: TextStyle,
    val body: TextStyle,
    val rowSub: TextStyle,
    val value: TextStyle,
    val caption: TextStyle,
    val label: TextStyle,
) {
    companion object {
        private val Trim = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.None)

        private fun style(
            family: FontFamily,
            size: Int,
            weight: Int,
            tracking: TextUnit,
            lineHeight: Float = 1.25f,
            features: String? = null,
        ) = TextStyle(
            fontFamily = family,
            fontSize = size.sp,
            fontWeight = FontWeight(weight),
            letterSpacing = tracking,
            lineHeight = (size * lineHeight).sp,
            fontFeatureSettings = features,
            lineHeightStyle = Trim,
            platformStyle = PlatformTextStyle(includeFontPadding = false),
        )

        const val TABULAR = "tnum"

        val Default = DeepOffType(
            h1 = style(DeepOffFonts.Text, 34, 700, (-0.04).em, 1.15f),
            h2 = style(DeepOffFonts.Text, 24, 700, (-0.035).em, 1.2f),
            groupTitle = style(DeepOffFonts.Text, 21, 700, (-0.04).em, 1.2f),
            heroNumber = style(DeepOffFonts.Numeric, 40, 700, (-0.05).em, 1.05f),
            heroNumberLarge = style(DeepOffFonts.Numeric, 64, 600, (-0.05).em, 1.0f),
            timer = style(DeepOffFonts.Numeric, 64, 600, (-0.05).em, 1.0f, TABULAR),
            title = style(DeepOffFonts.Text, 17, 700, (-0.02).em, 1.3f),
            rowTitle = style(DeepOffFonts.Text, 16, 600, (-0.012).em, 1.3f),
            body = style(DeepOffFonts.Text, 15, 400, (-0.012).em, 1.45f),
            rowSub = style(DeepOffFonts.Text, 13, 500, (-0.01).em, 1.35f),
            value = style(DeepOffFonts.Text, 15, 600, (-0.012).em, 1.3f),
            caption = style(DeepOffFonts.Text, 12, 500, (-0.005).em, 1.35f),
            label = style(DeepOffFonts.Text, 13, 600, (-0.01).em, 1.3f),
        )
    }
}

/** Use on any style that shows a timer or a count that changes in place. */
fun TextStyle.tabular(): TextStyle = copy(fontFeatureSettings = DeepOffType.TABULAR)
