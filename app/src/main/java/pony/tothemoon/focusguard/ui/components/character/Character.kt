package pony.tothemoon.focusguard.ui.components.character

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import pony.tothemoon.focusguard.ui.components.PreviewSurface
import pony.tothemoon.focusguard.ui.theme.DeepOff
import pony.tothemoon.focusguard.ui.theme.PaletteId
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.tanh
import kotlin.random.Random

/**
 * The cube character: a rounded cube in the palette with two eyes — eyes only, never a mouth
 * (DESIGN.md §5 "Character + eyes", "Anger stages").
 *
 * - [live] = true runs the eye spring, blink, idle look-around and the stage motion; eyes follow the
 *   phone's tilt ([followTilt]) and, for 2.5 s after a touch on the character, the finger. The loop
 *   runs only while the lifecycle is RESUMED; the tilt sensor only while visible with the screen on.
 * - [live] = false draws one still pose (avatars, notification faces): no loop, no sensor.
 * - Reduce motion: eyes centred, no blink, no tremble/steam/bang; colour, eye shape and the still
 *   폭발 pose stay.
 * - Everything (accessories, steam, flames, vein, glow) is drawn and clipped inside the bounds.
 */
@Composable
fun Character(
    variant: Int,
    modifier: Modifier = Modifier,
    size: Dp = 120.dp,
    stage: Int = MoodStages.CALM,
    live: Boolean = true,
    sleeping: Boolean = false,
    praise: Boolean = false,
    /** Look point (−1..1) that overrides everything, e.g. glancing at the hold-to-unlock button. */
    glance: Offset? = null,
    followTilt: Boolean = true,
) {
    val v = CharacterCatalog.variant(variant)
    val tokens = DeepOff.colors.tokens
    val colours = remember(v, tokens) { CharacterColourResolver.resolve(v, tokens) }
    val reduce = DeepOff.motion.reduceMotion
    val animate = live && !reduce
    val tilt by rememberDeviceTilt(enabled = animate && followTilt && !sleeping && glance == null)
    val anim = remember { CharacterAnim(stage) }
    val frame = remember { mutableLongStateOf(0L) }
    val currentStage by rememberUpdatedState(stage)
    val currentSleeping by rememberUpdatedState(sleeping)
    val currentGlance by rememberUpdatedState(glance)
    val currentTilt by rememberUpdatedState(tilt)
    val lifecycle = LocalLifecycleOwner.current.lifecycle

    if (animate) {
        LaunchedEffect(Unit) {
            lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
                anim.prevNanos = 0L
                while (true) {
                    withFrameNanos { now ->
                        anim.step(now, currentStage, currentSleeping, currentGlance, currentTilt)
                        frame.longValue = now
                    }
                }
            }
        }
    }

    val name = v.name + if (stage > 0) ", " + MoodStages.NAMES[stage.coerceIn(0, 4)] else ""
    Canvas(
        modifier
            .size(size)
            .clipToBounds()
            .semantics { contentDescription = name }
            .then(
                if (animate) {
                    Modifier.pointerInput(Unit) {
                        awaitPointerEventScope {
                            while (true) {
                                val e = awaitPointerEvent(PointerEventPass.Initial)
                                val p = e.changes.firstOrNull()?.position ?: continue
                                val dx = p.x - this.size.width / 2f
                                val dy = p.y - this.size.height / 2f
                                val d = max(1f, hypot(dx, dy))
                                val reach = max(60f, min(this.size.width, this.size.height) * 0.28f)
                                val far = min(0.85f, tanh(d / reach) * 0.6f * 1.5f)
                                anim.aimPointer(dx / d * far, dy / d * far, anim.lastNanos)
                            }
                        }
                    }
                } else {
                    Modifier
                },
            ),
    ) {
        frame.longValue // read so every frame redraws (draw phase only)
        val pose = if (animate) anim.pose(stage, sleeping) else CharacterAnim.stillPose(stage, sleeping, glance)
        drawCharacter(v, colours, pose, EmotionVisuals.forStage(stage, reduceMotion = !animate), tokens.isDark, tokens.palette, tokens.text, praise && stage == 0, animate)
    }
}

/** What one frame draws. */
internal data class Pose(
    val lookX: Float,
    val lookY: Float,
    val mood: Float,
    val lid: Float,
    val sleep: Float,
    val timeMs: Long,
    /** 0..1 progress of the 620 ms stage-up pop, or −1. */
    val pop: Float,
)

/** Mutable animation state driven by the frame clock (not snapshot state: the Canvas redraws per frame). */
private class CharacterAnim(initialStage: Int) {
    var prevNanos = 0L
    var lastNanos = 0L
    private var startNanos = 0L
    private var x = 0f
    private var y = 0f
    private var vx = 0f
    private var vy = 0f
    private var tx = 0f
    private var ty = 0f
    private var mood = initialStage.toFloat()
    private var lastStage = initialStage
    private var sleepAmt = 0f
    private var blinkAt = Long.MIN_VALUE / 2
    private var nextBlink = 2_200_000_000L
    private var autoNext = 0L
    private var pointerUntil = 0L
    private var popAt = Long.MIN_VALUE / 2

    fun aimPointer(ax: Float, ay: Float, now: Long) {
        tx = ax
        ty = ay
        pointerUntil = now + 2_500_000_000L
    }

    fun step(now: Long, stage: Int, sleeping: Boolean, glance: Offset?, tilt: TiltMapper.Look?) {
        if (startNanos == 0L) {
            startNanos = now
            nextBlink = now + 2_200_000_000L
        }
        lastNanos = now
        val dt = if (prevNanos == 0L) 1f else min(2.5f, (now - prevNanos) / 16_666_667f)
        prevNanos = now
        if (stage > lastStage) popAt = now
        lastStage = stage

        when {
            glance != null -> { tx = glance.x; ty = glance.y }
            sleeping -> { tx = 0f; ty = 0.16f }
            now < pointerUntil -> Unit
            tilt != null -> { tx = tilt.x * 0.8f; ty = tilt.y * 0.8f }
            now > autoNext -> {
                val an = Random.nextFloat() * 2f * PI.toFloat()
                val rr = if (Random.nextFloat() < 0.3f) 0f else 0.18f + Random.nextFloat() * 0.32f
                tx = cos(an) * rr
                ty = sin(an) * rr * 0.6f
                autoNext = now + 1_600_000_000L + (Random.nextFloat() * 2_800_000_000L).toLong()
            }
        }
        // One spring on the look point: k .06, damping .34 − bounce(30)/100·.22.
        val k = 0.06f
        val d = 0.34f - 0.3f * 0.22f
        vx += ((tx - x) * k - vx * d) * dt
        vy += ((ty - y) * k - vy * d) * dt
        x += vx * dt
        y += vy * dt
        sleepAmt += ((if (sleeping) 1f else 0f) - sleepAmt) * min(1f, 0.07f * dt)
        mood += (stage - mood) * min(1f, 0.12f * dt)

        val visuals = EmotionVisuals.forStage(stage, reduceMotion = false)
        if (visuals.blinks && !sleeping && now > nextBlink) {
            blinkAt = now
            nextBlink = now + (visuals.blinkMinMs + Random.nextFloat() * visuals.blinkSpreadMs).toLong() * 1_000_000L
        }
    }

    fun pose(stage: Int, sleeping: Boolean): Pose {
        val since = (lastNanos - blinkAt) / 1_000_000L
        val lid = EyeMath.blinkLid(since) * (1f - 0.96f * sleepAmt)
        val popMs = (lastNanos - popAt) / 1_000_000L
        return Pose(
            lookX = x, lookY = y, mood = mood, lid = lid, sleep = sleepAmt,
            timeMs = (lastNanos - startNanos) / 1_000_000L,
            pop = if (popMs in 0..620) popMs / 620f else -1f,
        )
    }

    companion object {
        fun stillPose(stage: Int, sleeping: Boolean, glance: Offset?) = Pose(
            lookX = glance?.x ?: 0f,
            lookY = glance?.y ?: if (sleeping) 0.16f else 0f,
            mood = stage.toFloat(),
            lid = if (sleeping) 0.04f else 1f,
            sleep = if (sleeping) 1f else 0f,
            timeMs = 0L,
            pop = -1f,
        )
    }
}

// ── previews ────────────────────────────────────────────────────────────────────────────────────

@Preview(name = "Characters · 10 variants", widthDp = 420)
@Composable
private fun CharacterVariantsPreview() = PreviewSurface {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        for (row in CharacterCatalog.all.chunked(5)) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEach {
                    Column {
                        Character(it.index, size = 72.dp, live = false)
                        Text(it.name, style = DeepOff.type.caption, color = DeepOff.colors.text2)
                    }
                }
            }
        }
    }
}

@Preview(name = "Character · anger stages", widthDp = 420)
@Composable
private fun CharacterStagesPreview() = PreviewSurface {
    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        for (s in 0..4) Character(0, size = 76.dp, stage = s, live = false)
    }
}

@Preview(name = "Character · sleeping, light purple", widthDp = 200)
@Composable
private fun CharacterSleepPreview() = PreviewSurface(palette = PaletteId.PURPLE, dark = false) {
    Character(9, size = 140.dp, sleeping = true, live = false, modifier = Modifier.padding(8.dp))
}

/**
 * On 폭발 (stage 4) the card that holds the character shakes briefly on each bang, inside the card
 * only (mockup `mcardshake`, 1.1 s). Apply to the card's content; does nothing below stage 4 or
 * under reduce motion.
 */
@Composable
fun Modifier.angerShake(stage: Int): Modifier {
    if (stage < 4 || DeepOff.motion.reduceMotion) return this
    val transition = rememberInfiniteTransition(label = "angerShake")
    val p by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            tween(1100, easing = LinearEasing),
        ),
        label = "angerShakePhase",
    )
    return this.then(
        Modifier.graphicsLayer {
            translationX = frames(p, 0f to 0f, 0.5f to 0f, 0.53f to -5f, 0.57f to 5f, 0.61f to -3f, 0.65f to 2f, 0.72f to 0f).dp.toPx()
            translationY = frames(p, 0f to 0f, 0.5f to 0f, 0.53f to 2f, 0.57f to -2f, 0.61f to 1f, 0.65f to 0f).dp.toPx()
        },
    )
}
