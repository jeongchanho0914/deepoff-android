package pony.tothemoon.focusguard.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import pony.tothemoon.focusguard.ui.theme.GlassBackdrop
import pony.tothemoon.focusguard.ui.theme.glass
import pony.tothemoon.focusguard.ui.theme.glassStyle

/*
 * Retired: the pre-redesign "liquid glass" API, kept as thin adapters over the design system
 * (`ui/theme/Glass.kt`: GlassBackdrop, GlassSurface, Modifier.glass) so existing screens keep
 * compiling and already draw the new glass. New code uses `ui/theme` and `ui/components` directly.
 */

/** 호환성 유지용 경량 더미 백드롭 */
@Stable
class LayerBackdrop

@Composable
fun rememberLayerBackdrop(): LayerBackdrop = remember { LayerBackdrop() }

fun Modifier.layerBackdrop(@Suppress("UNUSED_PARAMETER") backdrop: LayerBackdrop): Modifier = this

val LocalContentBackdrop = compositionLocalOf<LayerBackdrop?> { null }
val LocalIsLandscapeLayout = compositionLocalOf { false }

@Composable
fun LiquidGlassBackdrop(
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit,
) {
    GlassBackdrop(modifier = modifier.fillMaxSize(), content = content)
}

@Composable
fun LiquidGlassCard(
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 16.dp,
    @Suppress("UNUSED_PARAMETER") intensity: Float = 1.0f,
    @Suppress("UNUSED_PARAMETER") blurRadius: Dp = 0.dp,
    @Suppress("UNUSED_PARAMETER") refractionHeight: Dp = 0.dp,
    @Suppress("UNUSED_PARAMETER") refractionAmount: Dp = 0.dp,
    @Suppress("UNUSED_PARAMETER") rimIntensity: Float = 0f,
    @Suppress("UNUSED_PARAMETER") useContentBackdrop: Boolean = false,
    onClick: (() -> Unit)? = null,
    content: @Composable BoxScope.() -> Unit,
) {
    val shape = RoundedCornerShape(cornerRadius)
    val baseMod = modifier
        .glass(glassStyle(), shape)
        .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)

    Box(modifier = baseMod, content = content)
}

@Composable
fun SlidingLiquidGlassDroplet(
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 12.dp,
    @Suppress("UNUSED_PARAMETER") motionFactor: Float = 0f,
    bounceScale: Float = 1f,
    @Suppress("UNUSED_PARAMETER") customBackdrop: LayerBackdrop? = null,
    @Suppress("UNUSED_PARAMETER") useContentBackdrop: Boolean = false,
) {
    val shape = RoundedCornerShape(cornerRadius)
    Box(
        modifier = modifier
            .graphicsLayer {
                scaleX = bounceScale
                scaleY = bounceScale
            }
            .glass(glassStyle(raised = true), shape, shadow = false),
    )
}

@Composable
fun LiquidGlassPill(
    modifier: Modifier = Modifier,
    active: Boolean = false,
    @Suppress("UNUSED_PARAMETER") useContentBackdrop: Boolean = false,
    @Suppress("UNUSED_PARAMETER") customBackdrop: LayerBackdrop? = null,
    onClick: (() -> Unit)? = null,
    content: @Composable BoxScope.() -> Unit,
) {
    val palette = LocalDeepOffPalette.current
    val shape = RoundedCornerShape(999.dp)
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val pressScale by animateFloatAsState(
        targetValue = if (isPressed) 0.96f else 1f,
        animationSpec = spring(dampingRatio = 0.55f, stiffness = Spring.StiffnessMedium),
        label = "pill_press_scale",
    )

    val mod = modifier
        .graphicsLayer {
            scaleX = pressScale
            scaleY = pressScale
        }
        .then(if (active) Modifier.clip(shape).background(palette.accent) else Modifier.glass(glassStyle(raised = true), shape, shadow = false))
        .then(
            if (onClick != null) {
                Modifier.clickable(
                    interactionSource = interactionSource,
                    indication = null,
                    onClick = onClick,
                )
            } else {
                Modifier
            },
        )

    Box(modifier = mod, content = content)
}

@Composable
fun SlidingLiquidSegmentedControl(
    items: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = LocalDeepOffPalette.current
    val safeSelectedIndex = selectedIndex.coerceIn(0, (items.size - 1).coerceAtLeast(0))
    val dropletBounce = remember { Animatable(1f) }
    LaunchedEffect(safeSelectedIndex) {
        dropletBounce.snapTo(1.03f)
        dropletBounce.animateTo(
            targetValue = 1f,
            animationSpec = spring(dampingRatio = 0.6f, stiffness = Spring.StiffnessMediumLow),
        )
    }

    LiquidGlassCard(
        modifier = modifier
            .fillMaxWidth()
            .height(44.dp),
        cornerRadius = 14.dp,
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .padding(4.dp),
        ) {
            if (items.isEmpty()) return@BoxWithConstraints
            val itemWidth = maxWidth / items.size
            val maxOffset = (maxWidth - itemWidth).coerceAtLeast(0.dp)
            val targetOffset = (itemWidth * safeSelectedIndex).coerceIn(0.dp, maxOffset)
            val indicatorOffset by animateDpAsState(
                targetValue = targetOffset,
                animationSpec = spring(
                    dampingRatio = 0.72f,
                    stiffness = Spring.StiffnessMediumLow,
                ),
                label = "segment_slide",
            )
            val clampedOffset = indicatorOffset.coerceIn(0.dp, maxOffset)

            SlidingLiquidGlassDroplet(
                modifier = Modifier
                    .offset(x = clampedOffset)
                    .width(itemWidth)
                    .fillMaxHeight(),
                cornerRadius = 10.dp,
                bounceScale = dropletBounce.value,
            )

            Row(modifier = Modifier.fillMaxSize()) {
                items.forEachIndexed { idx, label ->
                    val isSelected = idx == safeSelectedIndex
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .clickable(
                                indication = null,
                                interactionSource = remember { MutableInteractionSource() },
                            ) { onSelect(idx) },
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = label,
                            fontSize = 13.sp,
                            fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                            color = if (isSelected) palette.textPrimary else palette.textSecondary,
                        )
                    }
                }
            }
        }
    }
}
