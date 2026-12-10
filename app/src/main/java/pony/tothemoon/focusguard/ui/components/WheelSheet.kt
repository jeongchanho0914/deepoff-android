package pony.tothemoon.focusguard.ui.components

import android.view.HapticFeedbackConstants
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import pony.tothemoon.focusguard.ui.theme.DeepOff
import pony.tothemoon.focusguard.ui.theme.DeepOffShapes
import pony.tothemoon.focusguard.ui.theme.glass
import pony.tothemoon.focusguard.ui.theme.glassStyle
import pony.tothemoon.focusguard.ui.theme.tabular
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

// Geometry of version B (DESIGN.md "Wheel picker sheet" → Geometry, Centre row).
private val ITEM_PITCH = 54.dp
private val WHEEL_HEIGHT = 236.dp
private val COLUMN_WIDTH = 150.dp
private val ITEM_WIDTH = 100.dp
private val LABEL_X = 102.dp
/** Unit label box centre below the row centre: its bottom sits 22.9 dp low (the digits' baseline), 17 sp tall. */
private val LABEL_Y = 14.4.dp
private const val PERSPECTIVE_DP = 520f
private const val HIDE_DEGREES = 84f
private val EaseOutCubic = CubicBezierEasing(0.33f, 1f, 0.68f, 1f)
private val PulseEasing = CubicBezierEasing(0.2f, 0.8f, 0.2f, 1f)

/**
 * One wheel of the picker: items on a drum (22° apart, perspective 520), drag 1:1, fling + snap, tap a
 * neighbour to jump, ↑/↓ ±1 and PgUp/PgDn ±5 (Home/End on a non-looping wheel), a tick (pulse + light
 * haptic) per step. Reduce motion: no fling and no pulse, release snaps to the nearest item.
 * TalkBack: an adjustable node ("2시간"), swipe up/down = one item.
 *
 * [value] is controlled: [onAim] hands over the item the wheel heads to the moment it aims (so a chip or
 * 완료 during a fling acts on it), [onValueChange] reports the item under the centre while moving (live
 * text only; never feed it back as [value], see [WheelGoal]). After each aim and on every new [value] the
 * wheel goes to [value]: an outside change (a chip, the 24-hour fix) or the owner's correction of an aim.
 */
@Composable
fun WheelColumn(
    value: Int,
    count: Int,
    loop: Boolean,
    unit: String,
    format: (Int) -> String,
    valid: Boolean,
    onValueChange: (Int) -> Unit,
    onAim: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val c = DeepOff.colors
    val density = LocalDensity.current
    val pitchPx = remember(density) { with(density) { ITEM_PITCH.toPx() } }
    val radiusPx = remember(pitchPx) { WheelMath.radius(pitchPx) }
    val motion = DeepOff.motion
    val reduceMotion = motion.reduceMotion
    val view = LocalView.current
    val scope = rememberCoroutineScope()
    val latestChange by rememberUpdatedState(onValueChange)
    val latestAim by rememberUpdatedState(onAim)

    val position = remember { Animatable(value.toFloat()) }
    val pulse = remember { Animatable(1f) }
    val goal = remember(count, loop) { WheelGoal(count, loop, value) }
    var focused by remember { mutableStateOf(false) }
    var dragging by remember { mutableStateOf(false) }
    // Counts drags, so a press can tell whether a drag took it over (a fast fling can end before it returns).
    var drags by remember { mutableIntStateOf(0) }

    fun indexAt(p: Float): Int = WheelMath.wrap(WheelMath.clampIndex(p.roundToInt(), count, loop), count)

    // Aims inside the input event (so an Enter right after ↑ already sees it); only the motion is launched.
    fun settleTo(target: Int, durationMs: Int) {
        val t = goal.aim(target)
        latestAim(WheelMath.wrap(t, count))
        scope.launch { position.animateTo(t.toFloat(), motion.tween(durationMs, EaseOutCubic)) }
    }

    fun moveBy(steps: Int, durationMs: Int = 170) {
        settleTo(goal.target + steps, durationMs)
    }

    fun moveTo(target: Int, seenAims: Int = goal.aims) {
        val delta = goal.stepsTo(target, seenAims)
        if (delta != 0) moveBy(delta, min(900, 260 + abs(delta) * 14))
    }

    // Every new item under the centre: report it live (never as the value), pulse the number and tick.
    LaunchedEffect(count, loop, reduceMotion) {
        var last = indexAt(position.value)
        snapshotFlow { indexAt(position.value) }.collect { v ->
            if (v == last) return@collect
            last = v
            latestChange(v)
            view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
            if (!reduceMotion) {
                launch {
                    pulse.snapTo(1.07f)
                    pulse.animateTo(1f, tween(150, easing = PulseEasing))
                }
            }
        }
    }

    // Re-check [value] on every change and after every aim (read here, so an aim recomposes even when the
    // owner keeps the value, as the 24시간 fix does); a check older than the latest aim does nothing.
    val seenAims = goal.aims
    LaunchedEffect(value, seenAims) {
        if (!dragging) moveTo(value, seenAims)
    }

    // Composition follows the item under the centre only; the drum motion is read in the draw phase.
    val base by remember { derivedStateOf { position.value.roundToInt() } }
    val shown = WheelMath.wrap(WheelMath.clampIndex(base, count, loop), count)
    val digitBold = DeepOff.type.heroNumberLarge
    val digitStyles = remember(digitBold) {
        val d = digitBold.tabular().copy(
            fontSize = 56.sp,
            letterSpacing = (-0.045).em,
            lineHeight = 56.sp,
            lineHeightStyle = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.Both),
        )
        d.copy(fontWeight = FontWeight.Bold) to d.copy(fontWeight = FontWeight.SemiBold)
    }
    val labelBase = DeepOff.type.label
    val labelStyle = remember(labelBase) {
        labelBase.copy(fontSize = 17.sp, fontWeight = FontWeight.SemiBold, letterSpacing = (-0.02).em, lineHeight = 17.sp)
    }
    Box(
        modifier
            .size(COLUMN_WIDTH, WHEEL_HEIGHT)
            .onFocusChanged { focused = it.isFocused }
            .focusable()
            .onKeyEvent { e ->
                if (e.type != KeyEventType.KeyDown) return@onKeyEvent false
                when (e.key) {
                    Key.DirectionUp -> { moveBy(1); true }
                    Key.DirectionDown -> { moveBy(-1); true }
                    Key.PageUp -> { moveBy(5); true }
                    Key.PageDown -> { moveBy(-5); true }
                    Key.MoveHome -> if (loop) false else { moveTo(0); true }
                    Key.MoveEnd -> if (loop) false else { moveTo(count - 1); true }
                    else -> false
                }
            }
            .clearAndSetSemantics {
                contentDescription = unit
                stateDescription = WheelMath.valueText(shown, unit)
                progressBarRangeInfo = ProgressBarRangeInfo(
                    current = shown.toFloat(),
                    range = 0f..(count - 1).toFloat(),
                    steps = WheelMath.accessibilitySteps(count),
                )
                setProgress { target ->
                    val t = target.roundToInt().coerceIn(0, count - 1)
                    if (t == shown) false else { moveTo(t); true }
                }
            }
            .pointerInput(count, loop, reduceMotion) {
                detectTapGestures(
                    // Touching a moving wheel catches it; a tap settles it, and so does a press that ends
                    // without one (the finger slid off the column), unless a drag took over.
                    onPress = {
                        val dragsBefore = drags
                        position.stop()
                        if (!tryAwaitRelease() && drags == dragsBefore) settleTo(position.value.roundToInt(), 160)
                    },
                    onTap = { offset ->
                        val k = WheelMath.tapSteps(offset.y - size.height / 2f, radiusPx)
                        settleTo(position.value.roundToInt() + k, if (k != 0) 240 else 160)
                    },
                )
            }
            .pointerInput(count, loop, reduceMotion) {
                val tracker = VelocityTracker()
                var raw = 0f
                fun release(velocityPxPerSec: Float) {
                    dragging = false
                    val itemsPerMs = -velocityPxPerSec / pitchPx / 1000f
                    val from = position.value
                    val target = WheelMath.snapTarget(from, itemsPerMs, count, loop, reduceMotion)
                    settleTo(target, WheelMath.settleDurationMs(from, target))
                }
                detectVerticalDragGestures(
                    onDragStart = {
                        dragging = true
                        drags++
                        tracker.resetTracking()
                        raw = position.value
                        scope.launch { position.stop() }
                    },
                    onDragEnd = { release(tracker.calculateVelocity().y) },
                    onDragCancel = { release(0f) },
                    onVerticalDrag = { change, dy ->
                        change.consume()
                        tracker.addPosition(change.uptimeMillis, change.position)
                        raw -= dy / pitchPx
                        scope.launch { position.snapTo(WheelMath.rubberBand(raw, count, loop)) }
                    },
                )
            }
            // Top and bottom fade (the mockup's mask).
            .graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
            .drawWithCache {
                val fade = Brush.verticalGradient(0f to Color.Transparent, 0.2f to Color.Black, 0.8f to Color.Black, 1f to Color.Transparent)
                onDrawWithContent {
                    drawContent()
                    drawRect(fade, blendMode = BlendMode.DstIn)
                }
            },
    ) {
        for (j in -3..3) {
            val i = base + j
            if (!loop && (i < 0 || i >= count)) continue
            // round(position) is the centre item, so the centre row is always j == 0.
            val centre = j == 0
            Box(
                Modifier
                    .align(Alignment.CenterStart)
                    .size(ITEM_WIDTH, ITEM_PITCH)
                    .graphicsLayer {
                        val offset = i - position.value
                        val degrees = offset * WheelMath.ITEM_DEGREES
                        translationY = radiusPx * sin(degrees * PI / 180).toFloat()
                        // UNVERIFIED sign/units: CSS rotateX(−a) under perspective 520px; RenderNode camera units are 72 px.
                        rotationX = -degrees
                        cameraDistance = PERSPECTIVE_DP * density.density / 72f
                        val s = WheelMath.itemScale(offset) * (if (centre) pulse.value else 1f)
                        scaleX = s
                        scaleY = s
                        alpha = if (abs(degrees) >= HIDE_DEGREES) 0f else WheelMath.itemAlpha(offset)
                    },
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    format(WheelMath.wrap(i, count)),
                    style = if (centre) digitStyles.first else digitStyles.second,
                    color = when {
                        !centre -> c.text3
                        valid -> c.accentText
                        else -> c.text2
                    },
                    textAlign = TextAlign.Center,
                )
            }
        }
        Text(
            unit,
            style = labelStyle,
            color = if (focused) c.accentText else c.text2,
            modifier = Modifier.align(Alignment.CenterStart).offset(x = LABEL_X, y = LABEL_Y),
        )
    }
}

/**
 * The 시간/분 wheel content (DESIGN.md "Wheel picker sheet"): title, quick chips, the two wheels, a live
 * line (the caller's [note] for the numbers under the centre, or why they are invalid), 취소 / 완료.
 * [state] holds where the wheels are heading (never a number passed on the way), so 완료 and the chips act
 * on that even mid-fling.
 * Enter commits when valid, Esc cancels, ↑/↓ on the sheet move the hours wheel.
 */
@Composable
fun DurationWheel(
    state: DurationWheelState,
    /** Applies a change to the current state; two wheels can report in the same frame, so never a stale copy. */
    onUpdate: ((DurationWheelState) -> DurationWheelState) -> Unit,
    onCancel: () -> Unit,
    onConfirm: (Int) -> Unit,
    note: (Int) -> String,
    title: String,
    chips: List<Int>,
    modifier: Modifier = Modifier,
) {
    val c = DeepOff.colors
    val t = DeepOff.type
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
    val confirm = { if (state.canConfirm) onConfirm(state.totalMinutes) }
    // The numbers under the centre while a wheel moves: the end line follows them, the state only takes settles.
    var liveHours by remember { mutableIntStateOf(state.hours) }
    var liveMinutes by remember { mutableIntStateOf(state.minutes) }
    val live = state.copy(hours = liveHours, minutes = liveMinutes)
    val error = live.error
    Column(
        modifier
            .focusRequester(focus)
            .focusable()
            .onKeyEvent { e ->
                if (e.type != KeyEventType.KeyDown) return@onKeyEvent false
                when (e.key) {
                    Key.Enter, Key.NumPadEnter -> { confirm(); true }
                    Key.Escape -> { onCancel(); true }
                    Key.DirectionUp -> { onUpdate { it.withHours(it.hours + 1).settled() }; true }
                    Key.DirectionDown -> { onUpdate { it.withHours(it.hours - 1).settled() }; true }
                    else -> false
                }
            }
            .padding(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(title, style = t.label, color = c.text2)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            chips.forEach { m ->
                DeepOffChip(DurationWheelState.chipLabel(m), selected = state.isChipSelected(m), onClick = { onUpdate { it.chip(m) } })
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterHorizontally), modifier = Modifier.fillMaxWidth()) {
            WheelColumn(
                value = state.hours,
                count = state.hourCount,
                loop = false,
                unit = "시간",
                format = { it.toString() },
                valid = error == null,
                onValueChange = { liveHours = it },
                onAim = { h -> onUpdate { it.withHours(h).settled() } },
            )
            WheelColumn(
                value = state.minutes,
                count = DurationWheelState.MINUTE_COUNT,
                loop = true,
                unit = "분",
                format = { it.toString().padStart(2, '0') },
                valid = error == null,
                onValueChange = { liveMinutes = it },
                onAim = { m -> onUpdate { it.withMinutes(m).settled() } },
            )
        }
        Text(
            error ?: note(live.totalMinutes),
            style = t.rowSub,
            color = if (error != null) c.accentText else c.text2,
            textAlign = TextAlign.Center,
            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
        )
        // `.drow`: 취소 as text, 완료 twice as wide.
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            TextActionButton("취소", onCancel, Modifier.weight(1f))
            PrimaryButton("완료", confirm, Modifier.weight(2f), enabled = state.canConfirm)
        }
    }
}

/**
 * The wheel picker as a bottom sheet: radius 40, 8 dp inset from the screen edges, sheet glass.
 * Used for the lock length (1분–24시간), the emergency wait (5분–3시간), the daily and app goals (≤12시간)
 * and the friend-alarm time of day.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WheelSheet(
    initialMinutes: Int,
    onDismiss: () -> Unit,
    onConfirm: (Int) -> Unit,
    note: (Int) -> String,
    title: String,
    minMinutes: Int,
    maxMinutes: Int,
    chips: List<Int>,
) {
    var state by remember { mutableStateOf(DurationWheelState.open(initialMinutes, minMinutes, maxMinutes)) }
    val sheet = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheet,
        containerColor = Color.Transparent,
        contentColor = DeepOff.colors.text,
        tonalElevation = 0.dp,
        shape = DeepOffShapes.Sheet,
        dragHandle = null,
    ) {
        Box(
            Modifier
                .padding(horizontal = 8.dp)
                .navigationBarsPadding()
                .padding(bottom = 8.dp)
                .glass(glassStyle(solid = true), DeepOffShapes.Sheet),
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Box(Modifier.padding(top = 10.dp).size(40.dp, 5.dp).clip(DeepOffShapes.Pill).background(DeepOff.colors.text3))
                DurationWheel(
                    state = state,
                    onUpdate = { f -> state = f(state) },
                    onCancel = onDismiss,
                    onConfirm = onConfirm,
                    note = note,
                    title = title,
                    chips = chips,
                )
            }
        }
    }
}

@Preview(name = "Wheel · lock 1시간 25분", widthDp = 400, heightDp = 560)
@Composable
private fun WheelPreview() = PreviewSurface {
    var s by remember { mutableStateOf(DurationWheelState.open(85)) }
    Box(Modifier.glass(glassStyle(solid = true), DeepOffShapes.Sheet)) {
        DurationWheel(s, { f -> s = f(s) }, onCancel = {}, onConfirm = {}, note = { "오후 9:40까지" }, title = "직접 정하기", chips = DurationWheelState.LOCK_CHIPS)
    }
}

@Preview(name = "Wheel · 0분 (invalid)", widthDp = 400, heightDp = 560)
@Composable
private fun WheelInvalidPreview() = PreviewSurface(dark = false) {
    Box(Modifier.glass(glassStyle(solid = true), DeepOffShapes.Sheet).height(520.dp)) {
        DurationWheel(DurationWheelState(0, 0), {}, onCancel = {}, onConfirm = {}, note = { "" }, title = "직접 정하기", chips = DurationWheelState.LOCK_CHIPS)
    }
}
