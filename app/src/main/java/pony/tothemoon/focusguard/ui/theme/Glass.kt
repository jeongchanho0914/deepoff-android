package pony.tothemoon.focusguard.ui.theme

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.max

/** Corner radii from DESIGN.md §3. */
object DeepOffShapes {
    val Pill = RoundedCornerShape(percent = 50)
    val ListGroup = RoundedCornerShape(32.dp)
    val HeroCard = RoundedCornerShape(36.dp)
    val StackCard = RoundedCornerShape(34.dp)
    val Sheet = RoundedCornerShape(40.dp)
    val PickerCard = RoundedCornerShape(24.dp)
    val IconTile = RoundedCornerShape(14.dp)
}

/** How one glass layer is painted; resolve it with [glassStyle]. */
@Immutable
data class GlassStyle(
    val fill: Color,
    val rim: List<Color>,
    val shadowColor: Color,
    val elevation: Dp,
    /** Hero gradient (`wash .30 → paper .075 → transparent`), or null for plain glass. */
    val heroWash: List<Color>?,
)

/**
 * Resolve the glass for the current theme. In [GlassMode.BLUR] the fill is translucent and the
 * blurred [GlassBackdrop] shows through; in [GlassMode.SOLID] (API < 31, reduce transparency,
 * battery saver) it is the opaque `--glass-solid`. [solid] forces the opaque base, e.g. for the
 * dragged front card ("never blur moving content").
 */
@Composable
fun glassStyle(raised: Boolean = false, hero: Boolean = false, solid: Boolean = false): GlassStyle {
    val c = DeepOff.colors
    val mode = DeepOff.glassMode
    val fill = when {
        solid || mode == GlassMode.SOLID -> c.glassSolid
        raised -> c.glass2
        else -> c.glass
    }
    return GlassStyle(
        fill = fill,
        rim = c.rim,
        shadowColor = c.shadow,
        elevation = if (c.isDark) 18.dp else 14.dp,
        heroWash = if (hero) listOf(c.wash.copy(alpha = 0.30f), c.paper.copy(alpha = 0.075f), Color.Transparent) else null,
    )
}

/**
 * A frosted layer: soft shadow, fill, optional hero wash, and the 1 dp rim light (135°: paper/white
 * highlight top-left → fade → accent trace bottom-right) drawn on the inside edge.
 */
fun Modifier.glass(style: GlassStyle, shape: Shape, shadow: Boolean = true): Modifier {
    var m: Modifier = this
    if (shadow) m = m.shadow(style.elevation, shape, clip = false, ambientColor = style.shadowColor, spotColor = style.shadowColor)
    m = m.clip(shape).background(style.fill, shape)
    style.heroWash?.let { m = m.background(Brush.linearGradient(it, start = Offset.Zero, end = Offset(0f, Float.POSITIVE_INFINITY)), shape) }
    return m.border(
        width = 1.dp,
        brush = Brush.linearGradient(
            0f to style.rim[0], 0.38f to style.rim[1], 0.62f to style.rim[2], 1f to style.rim[3],
            start = Offset.Zero,
            end = Offset.Infinite,
        ),
        shape = shape,
    )
}

/** A glass container. */
@Composable
fun GlassSurface(
    modifier: Modifier = Modifier,
    shape: Shape = DeepOffShapes.ListGroup,
    raised: Boolean = false,
    hero: Boolean = false,
    solid: Boolean = false,
    content: @Composable BoxScope.() -> Unit,
) {
    Box(modifier.glass(glassStyle(raised, hero, solid), shape), content = content)
}

/**
 * The screen ground with the colour wash behind the glass: wash at the top-left, a soft paper/tint
 * at the top-right, the accent glowing on the right edge, the rest melting into the ground.
 * In [GlassMode.BLUR] the wash is blurred with a RenderEffect (API 31+); it is static, so the
 * blurred layer is cached and costs nothing per frame. In [GlassMode.SOLID] the same gradients are
 * drawn unblurred (radial gradients are already soft).
 */
@Composable
fun GlassBackdrop(modifier: Modifier = Modifier, content: @Composable BoxScope.() -> Unit) {
    val c = DeepOff.colors
    val blur = DeepOff.glassMode == GlassMode.BLUR
    Box(modifier.background(c.ground)) {
        val blobs = remember(c) { listOf(c.blobA, c.blobB, c.blobC) }
        Canvas(
            Modifier
                .fillMaxSize()
                .then(if (blur) Modifier.blur(48.dp, BlurredEdgeTreatment.Unbounded) else Modifier),
        ) { drawWash(blobs) }
        content()
    }
}

private fun DrawScope.drawWash(blobs: List<Color>) {
    val w = size.width
    val h = size.height
    val r = max(w, h * 0.6f)
    fun blob(color: Color, cx: Float, cy: Float, radius: Float) = drawCircle(
        brush = Brush.radialGradient(listOf(color, color.copy(alpha = 0f)), center = Offset(cx, cy), radius = radius),
        radius = radius,
        center = Offset(cx, cy),
    )
    blob(blobs[0], w * 0.12f, h * 0.02f, r * 0.85f)
    blob(blobs[1], w * 0.92f, h * 0.04f, r * 0.55f)
    blob(blobs[2], w * 1.02f, h * 0.42f, r * 0.45f)
    blob(blobs[0].copy(alpha = blobs[0].alpha * 0.35f), w * 0.2f, h * 0.75f, r * 0.5f)
}
