package pony.tothemoon.focusguard.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import kotlinx.coroutines.launch
import pony.tothemoon.focusguard.ui.theme.DeepOff
import pony.tothemoon.focusguard.ui.theme.DeepOffShapes
import pony.tothemoon.focusguard.ui.theme.MotionTokens
import pony.tothemoon.focusguard.ui.theme.glass
import pony.tothemoon.focusguard.ui.theme.glassStyle

/** Hoisted order of a [CardStack]; `order.first()` is the front card. */
@Stable
class CardStackState<T>(initial: List<T>) {
    var order: List<T> by mutableStateOf(initial)
        private set

    val front: T? get() = order.firstOrNull()

    fun swap() {
        order = CardStackMath.swap(order)
    }

    fun bringToFront(item: T) {
        order = CardStackMath.bringToFront(order, item)
    }

    /** Keep the order when the item list changes; new items join at the back. */
    internal fun sync(items: List<T>) {
        val kept = order.filter { it in items }
        val added = items.filter { it !in kept }
        if (kept + added != order) order = kept + added
    }
}

@Composable
fun <T> rememberCardStackState(items: List<T>): CardStackState<T> = remember { CardStackState(items) }

/**
 * Front-facing 3D card stack (DESIGN.md §5 "Card stack", mockup v12 `UI.CardSwap`).
 * Slot k sits 16k lower and 56k deeper (perspective 900, origin bottom centre), 14 % darker per
 * step; slots beyond 2 fade out. Dragging the front card tilts it ≤ 8° and pulls the cards behind
 * one step forward; release swaps (tap, long drag or quick fling) or springs back. A cancelled
 * gesture always settles back. The front card has a solid glass base so the next card never shows
 * through, and only the front card is in the accessibility tree (custom action "다음 카드").
 */
@Composable
fun <T> CardStack(
    items: List<T>,
    modifier: Modifier = Modifier,
    state: CardStackState<T> = rememberCardStackState(items),
    cardHeight: (T) -> Dp = { 236.dp },
    onFrontChange: (T) -> Unit = {},
    content: @Composable (item: T, isFront: Boolean) -> Unit,
) {
    LaunchedEffect(items) { state.sync(items) }
    val order = state.order
    val front = order.firstOrNull() ?: return
    val motion = DeepOff.motion
    val density = LocalDensity.current
    val slop = LocalViewConfiguration.current.touchSlop
    val scope = rememberCoroutineScope()
    val dragX = remember { Animatable(0f) }
    val dragY = remember { Animatable(0f) }
    var dragging by remember { mutableStateOf(false) }

    val frontHeight by animateDpAsState(cardHeight(front), motion.tween(MotionTokens.STAGE_HEIGHT_MS), label = "stage")
    val pose = with(density) { CardStackMath.drag(dragX.value.toDp().value, dragY.value.toDp().value) }

    fun settle(swap: Boolean) {
        dragging = false
        if (swap) {
            state.swap()
            state.front?.let(onFrontChange)
        }
        scope.launch { dragX.animateTo(0f, motion.cardSwap()) }
        scope.launch { dragY.animateTo(0f, motion.cardSwap()) }
    }

    Box(
        modifier
            .fillMaxWidth()
            .height(frontHeight + (CardStackMath.STEP_Y * 2).dp + 4.dp),
    ) {
        order.forEachIndexed { k, item ->
            key(item) {
                val depth by animateFloatAsState(k.toFloat(), motion.cardSwap(), label = "depth")
                val isFront = k == 0
                val shown = if (isFront) 0f else (depth - pose.progress).coerceAtLeast(0f)
                val slot = CardStackMath.slot(shown)
                val contentAlpha = when {
                    isFront -> 1f
                    k == 1 -> pose.progress
                    else -> 0f
                }
                Box(
                    Modifier
                        .zIndex((order.size - k).toFloat())
                        .fillMaxWidth()
                        .height(frontHeight)
                        .graphicsLayer {
                            transformOrigin = TransformOrigin(0.5f, 1f)
                            cameraDistance = CardStackMath.PERSPECTIVE * density.density
                            alpha = slot.alpha
                            translationY = (slot.y).dp.toPx()
                            scaleX = slot.scale
                            scaleY = slot.scale
                            if (isFront) {
                                translationX = pose.x.dp.toPx()
                                translationY += pose.y.dp.toPx()
                                rotationX = pose.rotationX
                                rotationY = pose.rotationY
                                scaleX *= pose.scale
                                scaleY *= pose.scale
                            }
                        }
                        .glass(glassStyle(hero = true, solid = true), DeepOffShapes.StackCard)
                        .then(
                            if (isFront) {
                                Modifier
                                    .semantics {
                                        customActions = listOf(CustomAccessibilityAction("다음 카드") { settle(swap = true); true })
                                    }
                                    .pointerInput(item) {
                                        awaitEachGesture {
                                            val down = awaitFirstDown(requireUnconsumed = false)
                                            val start = down.uptimeMillis
                                            var dx = 0f
                                            var dy = 0f
                                            var cancelled = false
                                            var released = false
                                            var childScrolled = false
                                            while (!released) {
                                                val event = awaitPointerEvent(PointerEventPass.Main)
                                                val change = event.changes.firstOrNull { it.id == down.id }
                                                if (change == null) {
                                                    cancelled = true
                                                    break
                                                }
                                                if (!change.pressed) {
                                                    // A child (button) that consumed the up keeps its own click; a
                                                    // drag the card's own scroll took is not a swipe either.
                                                    cancelled = CardStackMath.gestureCancelled(change.isConsumed, childScrolled)
                                                    released = true
                                                    if (!cancelled) {
                                                        val ms = change.uptimeMillis - start
                                                        val decision = with(density) {
                                                            CardStackMath.release(dx.toDp().value, dy.toDp().value, ms, cancelled = false)
                                                        }
                                                        settle(swap = decision == CardStackMath.Release.SWAP)
                                                    }
                                                    break
                                                }
                                                if (change.isConsumed) childScrolled = true
                                                val delta = change.positionChange()
                                                dx += delta.x
                                                dy += delta.y
                                                if (dragging || kotlin.math.hypot(dx, dy) > slop) {
                                                    dragging = true
                                                    change.consume()
                                                    scope.launch {
                                                        dragX.snapTo(dx)
                                                        dragY.snapTo(dy)
                                                    }
                                                }
                                            }
                                            if (cancelled) settle(swap = false)
                                        }
                                    }
                            } else {
                                Modifier.clearAndSetSemantics { }
                            },
                        ),
                ) {
                    Box(Modifier.fillMaxSize().graphicsLayer { alpha = contentAlpha }) { content(item, isFront) }
                    // Light falloff: back cards darken step by step.
                    if (slot.brightness < 1f) {
                        Box(
                            Modifier
                                .fillMaxSize()
                                .clip(DeepOffShapes.StackCard)
                                .background(Color.Black.copy(alpha = 1f - slot.brightness)),
                        )
                    }
                }
            }
        }
    }
}

@Preview(name = "Card stack", widthDp = 390, heightDp = 420)
@Composable
private fun CardStackPreview() = PreviewSurface {
    val cards = listOf("잠그기", "사용", "기록", "까망이")
    val state = rememberCardStackState(cards)
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        CardStack(cards, state = state, cardHeight = { 220.dp }) { name, _ ->
            Column(Modifier.padding(24.dp)) {
                Text(name, style = DeepOff.type.h2, color = DeepOff.colors.text)
                Text("1시간", style = DeepOff.type.heroNumberLarge, color = DeepOff.colors.text)
                Text("오후 9:55에 끝나요", style = DeepOff.type.body, color = DeepOff.colors.text2)
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            cards.forEach { DeepOffChip(it, state.front == it, { state.bringToFront(it) }) }
        }
    }
}
