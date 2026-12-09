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
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.withTransform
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
import pony.tothemoon.focusguard.ui.theme.ColorMath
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
    stage: Int = EmotionStage.CALM,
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

    val name = v.name + if (stage > 0) ", " + EmotionStage.NAMES[stage.coerceIn(0, 4)] else ""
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
private data class Pose(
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

// ── drawing ─────────────────────────────────────────────────────────────────────────────────────
// The 100×100 character box sits inside a 150-unit viewport (x −25..125, y −38..112) so the
// accessories, steam, flames, vein and glow all fit inside the composable's bounds.

private const val VIEW = 150f
private const val OX = 25f
private const val OY = 38f

private fun lerp(a: Float, b: Float, t: Float) = a + (b - a) * t

/** Piecewise-linear keyframes: pairs of (phase 0..1, value). */
private fun frames(phase: Float, vararg kf: Pair<Float, Float>): Float {
    if (phase <= kf.first().first) return kf.first().second
    for (i in 1 until kf.size) {
        val (p1, v1) = kf[i]
        val (p0, v0) = kf[i - 1]
        if (phase <= p1) return lerp(v0, v1, if (p1 == p0) 1f else (phase - p0) / (p1 - p0))
    }
    return kf.last().second
}

private fun phase(t: Long, period: Int, delay: Int = 0): Float =
    if (period <= 0) 0f else (((t - delay) % period + period) % period) / period.toFloat()

private fun DrawScope.drawCharacter(
    v: CharacterVariant,
    c: CharacterColours,
    pose: Pose,
    vis: EmotionVisuals,
    dark: Boolean,
    palette: PaletteId,
    textColour: Int,
    praise: Boolean,
    animated: Boolean,
) {
    val s = size.minDimension / VIEW
    val t = pose.timeMs
    val accent = Color(c.accent)
    val stageFloor = pose.mood.toInt().coerceIn(0, 4)
    val stageCeil = (stageFloor + 1).coerceAtMost(4)
    val warmLive = lerp(
        EmotionVisuals.forStage(stageFloor, false).warmAlpha,
        EmotionVisuals.forStage(stageCeil, false).warmAlpha,
        pose.mood - stageFloor,
    )
    val deep = if (palette == PaletteId.BLUE) ColorMath.rgb(0x000018) else ColorMath.rgb(0x4A0000)
    val warmColour = when {
        vis.stage == 4 && vis.bangPeriodMs > 0 -> {
            val p = phase(t, 1100)
            val k = frames(p, 0f to 0f, 0.52f to 1f, 1f to 0f)
            Color(ColorMath.mix(c.accent, 1f - 0.4f * k, if (palette == PaletteId.BLUE) deep else ColorMath.rgb(0x3A0000)))
        }
        vis.stage >= 3 -> Color(ColorMath.mix(c.accent, if (palette == PaletteId.BLUE) 0.80f else 0.82f, deep))
        else -> accent
    }

    // Body transform: breathing, shake (2), tremble (3–4), bang (4), stage-up pop, praise hop, still pose.
    var sx = vis.staticScaleX
    var sy = vis.staticScaleY
    var dxDp = 0f
    var dyDp = 0f
    var rot = 0f
    if (vis.breathAmplitude > 1f && vis.bangPeriodMs == 0) {
        val b = 1f + (vis.breathAmplitude - 1f) * (0.5f - 0.5f * cos(2f * PI.toFloat() * phase(t, vis.breathPeriodMs)))
        sx *= b; sy *= b
    }
    if (vis.bangPeriodMs > 0) {
        val p = phase(t, vis.bangPeriodMs)
        sx *= frames(p, 0f to 1f, 0.42f to 1.13f, 0.52f to 1.26f, 0.62f to 0.88f, 0.74f to 1.06f, 0.86f to 1f)
        sy *= frames(p, 0f to 1f, 0.42f to 1.1f, 0.52f to 0.78f, 0.62f to 1.16f, 0.74f to 0.95f, 0.86f to 1f)
    }
    if (vis.shakeEveryMs > 0) {
        val p = phase(t, vis.shakeEveryMs)
        dxDp += frames(p, 0f to 0f, 0.84f to 0f, 0.87f to -3f, 0.90f to 3f, 0.93f to -2f, 0.96f to 1f, 1f to 0f)
        rot += frames(p, 0f to 0f, 0.84f to 0f, 0.87f to -2f, 0.90f to 2f, 0.93f to -1f, 0.96f to 0f)
    }
    if (vis.trembleAmplitudeDp > 0f) {
        val a = vis.trembleAmplitudeDp
        val p = phase(t, vis.tremblePeriodMs)
        dxDp += frames(p, 0f to 0f, 0.25f to -a, 0.5f to 0.92f * a, 0.75f to -0.5f * a, 1f to 0f)
        dyDp += frames(p, 0f to 0f, 0.25f to 0.4f * a, 0.5f to -0.4f * a, 0.75f to -0.6f * a, 1f to 0f)
    }
    if (pose.pop >= 0f) {
        val k = frames(pose.pop, 0f to 1f, 0.35f to 1.12f, 0.7f to 0.97f, 1f to 1f)
        sx *= k; sy *= k
    }
    if (pose.sleep > 0f && vis.breathAmplitude > 1f) {
        val b = 1f + 0.03f * pose.sleep * (0.5f - 0.5f * cos(2f * PI.toFloat() * phase(t, 4200)))
        sx *= b; sy *= b
    }
    // 칭찬 (the day after a kept goal): a hop and three sparkles, repeating every 2.4 s.
    val praisePhase = if (praise && animated) phase(t, 2400) else 0.3f
    if (praise && animated) dyDp -= 10f * frames(praisePhase, 0f to 0f, 0.12f to 1f, 0.26f to 0f, 1f to 0f)
    val unitPerPx = 1f / s
    val dx = dxDp * density * unitPerPx
    val dy = dyDp * density * unitPerPx

    withTransform({
        translate(OX * s, OY * s)
        scale(s, s, pivot = Offset.Zero)
    }) {
        if (vis.glow) {
            val p = phase(t, 1100)
            val g = if (vis.bangPeriodMs > 0) frames(p, 0f to 0.9f, 0.52f to 1.15f, 1f to 0.9f) else 1f
            val a = if (vis.bangPeriodMs > 0) frames(p, 0f to 0.75f, 0.52f to 1f, 1f to 0.75f) else 0.9f
            val r = 74f * g
            drawCircle(
                Brush.radialGradient(
                    0f to accent.copy(alpha = 0.62f * a), 0.45f to accent.copy(alpha = 0.18f * a), 0.68f to accent.copy(alpha = 0f),
                    center = Offset(50f, 50f), radius = r,
                ),
                radius = r, center = Offset(50f, 50f),
            )
        }
        if (vis.stage == 4 && (vis.heatHaze || vis.bangPeriodMs == 0)) {
            val p = if (vis.heatHaze) phase(t, 1400) else 0f
            val sway = if (vis.heatHaze) sin(p * 2f * PI.toFloat()) else 0f
            drawOval(
                Brush.radialGradient(
                    listOf(accent.copy(alpha = 0.28f), accent.copy(alpha = 0f)),
                    center = Offset(50f, 6f - 4f * sway), radius = 56f,
                ),
                topLeft = Offset(-6f - 4f * sway, -36f - 4f * sway),
                size = Size(112f + 8f * sway, 44f),
            )
        }
        withTransform({
            translate(dx, dy)
            rotate(rot, pivot = Offset(50f, 50f))
            scale(sx, sy, pivot = Offset(50f, 50f))
        }) {
            drawAccessory(v.accessory, behind = true, c)
            val body = CornerRadius(24f, 24f)
            drawRoundRect(
                Brush.verticalGradient(listOf(Color(c.bodyTop), Color(c.bodyBottom)), startY = 6f, endY = 94f),
                topLeft = Offset(6f, 6f), size = Size(88f, 88f), cornerRadius = body,
            )
            drawRoundRect(Color(c.line), Offset(6f, 6f), Size(88f, 88f), body, style = Stroke(width = max(0.6f, 1f / s * density)))
            if (warmLive > 0f) drawRoundRect(warmColour.copy(alpha = warmLive), Offset(6f, 6f), Size(88f, 88f), body)

            val eyes = EyeMath.eyes(pose.lookX, pose.lookY, v.eyes, pose.mood, pose.lid)
            val flash = if (vis.whiteEyes && vis.bangPeriodMs > 0) {
                val p = phase(t, 1100)
                if (p in 0.52f..0.60f) 0.35f else 1f
            } else {
                1f
            }
            val eyeColour = if (vis.whiteEyes) Color.White else Color(c.eye)
            for (e in eyes) {
                if (!e.visible) continue
                rotate(e.rotationDeg, pivot = Offset(e.cx, e.cy)) {
                    if (vis.whiteEyes) {
                        drawRoundRect(
                            Color(0xFFFFECC8).copy(alpha = 0.45f * flash),
                            Offset(e.cx - e.width / 2f - 2.5f, e.cy - e.height / 2f - 2.5f),
                            Size(e.width + 5f, e.height + 5f),
                            CornerRadius(e.corner + 2.5f),
                        )
                    }
                    drawRoundRect(
                        eyeColour.copy(alpha = flash),
                        Offset(e.cx - e.width / 2f, e.cy - e.height / 2f),
                        Size(e.width, e.height),
                        CornerRadius(e.corner),
                    )
                }
            }
            drawAccessory(v.accessory, behind = false, c)
        }
        if (vis.steam) drawSteam(t, Color(textColour))
        if (vis.flames) drawFlames(t, animated = vis.bangPeriodMs > 0, c.accent)
        if (vis.vein != VeinSize.NONE) drawVein(vis.vein, t, vis.bangPeriodMs > 0 || vis.steam, Color(if (dark) c.accent else ColorMath.mix(c.accent, 0.8f, ColorMath.rgb(0x5A0000))))
        if (pose.sleep > 0.05f) drawZz(t, pose.sleep, Color(textColour))
        if (praise) drawSparkles(praisePhase, accent)
    }
}

private fun DrawScope.drawSteam(t: Long, colour: Color) {
    val xs = floatArrayOf(18f, 82f, 28f, 72f)
    val delays = intArrayOf(0, 220, 450, 670)
    for (i in 0..3) {
        val p = phase(t, 900, delays[i])
        val y = 14f - 56f * p
        val r = 6f * lerp(0.4f, 1.8f, p)
        val a = frames(p, 0f to 0f, 0.2f to 0.5f, 1f to 0f)
        drawCircle(colour.copy(alpha = a), r, Offset(xs[i] + (if (i % 2 == 0) -6f else 6f) * p, y))
    }
}

private fun DrawScope.drawFlames(t: Long, animated: Boolean, accentArgb: Int) {
    val accent = Color(accentArgb)
    val warm = Color(ColorMath.mix(accentArgb, 0.45f, ColorMath.rgb(0xFFD9A0)))
    data class F(val cx: Float, val top: Float, val w: Float, val delay: Int)
    val flames = listOf(F(15.5f, -6f, 15f, 0), F(84.5f, -6f, 15f, 180), F(36f, -12f, 12f, 320), F(64f, -10f, 12f, 80))
    for (f in flames) {
        val p = if (animated) {
            val raw = phase(t, 1100, f.delay)
            if (raw < 0.5f) raw * 2f else (1f - raw) * 2f
        } else {
            0.6f
        }
        val h = f.w / 0.7f
        val ty = lerp(4f, -10f, p)
        val scx = lerp(0.85f, 1.05f, p)
        val scy = lerp(0.8f, 1.35f, p)
        val rot = lerp(-4f, 5f, p)
        val cy = f.top + h / 2f + ty
        withTransform({
            rotate(rot, Offset(f.cx, cy))
            scale(scx, scy, Offset(f.cx, cy))
        }) {
            val left = f.cx - f.w / 2f
            val top = cy - h / 2f
            val path = Path().apply {
                moveTo(f.cx, top)
                cubicTo(f.cx + f.w * 0.15f, top + h * 0.3f, left + f.w, top + h * 0.45f, left + f.w, top + h * 0.68f)
                cubicTo(left + f.w, top + h * 0.9f, f.cx + f.w * 0.25f, top + h, f.cx, top + h)
                cubicTo(f.cx - f.w * 0.25f, top + h, left, top + h * 0.9f, left, top + h * 0.68f)
                cubicTo(left, top + h * 0.45f, f.cx - f.w * 0.15f, top + h * 0.3f, f.cx, top)
                close()
            }
            drawPath(
                path,
                Brush.verticalGradient(
                    0f to Color(0x00FFF0C8), 0.3f to warm, 1f to accent,
                    startY = top, endY = top + h,
                ),
                alpha = 0.95f,
            )
        }
    }
}

private fun DrawScope.drawVein(size: VeinSize, t: Long, animated: Boolean, colour: Color) {
    val big = size == VeinSize.BIG
    val w = if (big) 42f else 34f
    val cx = (if (big) 120f else 114f) - w / 2f
    val cy = (if (big) -20f else -12f) + w / 2f
    val (scale, rot) = when {
        !animated -> (if (big) 0.85f else 0.72f) to (if (big) 6f else 0f)
        big -> {
            val p = phase(t, 1100)
            frames(p, 0f to 0.55f, 0.4f to 0.55f, 0.54f to 1.15f, 0.7f to 0.85f, 1f to 0.85f) to
                frames(p, 0f to 0f, 0.4f to 0f, 0.54f to 14f, 0.7f to 6f, 1f to 6f)
        }
        else -> {
            val p = phase(t, 1000)
            frames(p, 0f to 0.72f, 0.4f to 0.95f, 1f to 0.72f) to frames(p, 0f to 0f, 0.4f to 8f, 1f to 0f)
        }
    }
    withTransform({
        rotate(rot, Offset(cx, cy))
        scale(scale, scale, Offset(cx, cy))
    }) {
        val stroke = Stroke(width = w * 0.11f, cap = StrokeCap.Round)
        for (qx in listOf(-1f, 1f)) for (qy in listOf(-1f, 1f)) {
            val path = Path().apply {
                moveTo(cx + qx * w * 0.10f, cy + qy * w * 0.42f)
                quadraticTo(cx + qx * w * 0.16f, cy + qy * w * 0.16f, cx + qx * w * 0.42f, cy + qy * w * 0.10f)
            }
            drawPath(path, colour, style = stroke)
        }
    }
}

private fun DrawScope.drawSparkles(p: Float, colour: Color) {
    val spots = listOf(Offset(4f, 2f) to 0f, Offset(98f, -6f) to 0.15f, Offset(108f, 34f) to 0.3f)
    for ((o, delay) in spots) {
        val a = frames(((p - delay) + 1f) % 1f, 0f to 0f, 0.1f to 1f, 0.45f to 0f, 1f to 0f)
        val r = 6f
        val star = Path().apply {
            moveTo(o.x, o.y - r)
            quadraticTo(o.x, o.y, o.x + r, o.y)
            quadraticTo(o.x, o.y, o.x, o.y + r)
            quadraticTo(o.x, o.y, o.x - r, o.y)
            quadraticTo(o.x, o.y, o.x, o.y - r)
            close()
        }
        drawPath(star, colour.copy(alpha = a))
    }
}

private fun DrawScope.drawZz(t: Long, amount: Float, colour: Color) {
    val p = phase(t, 2400)
    val stroke = Stroke(width = 2.2f, cap = StrokeCap.Round, join = StrokeJoin.Round)
    fun z(x: Float, y: Float, s: Float, a: Float) {
        val path = Path().apply {
            moveTo(x, y); lineTo(x + s, y); lineTo(x, y + s); lineTo(x + s, y + s)
        }
        drawPath(path, colour.copy(alpha = a * amount), style = stroke)
    }
    z(96f, 4f - 8f * p, 9f, 1f - p * 0.6f)
    z(110f, -12f - 8f * p, 7f, 0.7f - p * 0.5f)
}

private fun DrawScope.drawAccessory(a: Accessory, behind: Boolean, c: CharacterColours) {
    if (a == Accessory.NONE || a.behind != behind) return
    val paper = Color(c.paper)
    val ink = Color(c.ink)
    val accent = Color(c.accent)
    when (a) {
        Accessory.ANTENNA -> {
            drawLine(ink, Offset(50f, 7f), Offset(50f, -5f), strokeWidth = 3f, cap = StrokeCap.Round)
            drawCircle(accent, 5.5f, Offset(50f, -9f))
        }
        Accessory.BOW -> {
            drawPath(Path().apply { moveTo(56f, 9f); lineTo(68f, -1f); lineTo(68f, 19f); close() }, accent)
            drawPath(Path().apply { moveTo(68f, 9f); lineTo(80f, -1f); lineTo(80f, 19f); close() }, accent)
            drawCircle(paper, 4f, Offset(62f, 9f))
        }
        Accessory.CAP -> {
            drawPath(Path().apply { moveTo(17f, 20f); quadraticTo(50f, -14f, 83f, 20f); close() }, accent)
            drawRoundRect(paper.copy(alpha = 0.92f), Offset(15f, 17f), Size(70f, 7f), CornerRadius(3.5f))
            drawCircle(paper, 5.5f, Offset(50f, -3f))
        }
        Accessory.HEADPHONES -> {
            val band = Path().apply {
                moveTo(12f, 46f); lineTo(12f, 34f)
                quadraticTo(12f, 4f, 50f, 4f)
                quadraticTo(88f, 4f, 88f, 34f)
                lineTo(88f, 46f)
            }
            drawPath(band, ink, style = Stroke(width = 5f, cap = StrokeCap.Round))
            drawRoundRect(ink, Offset(5f, 40f), Size(11f, 24f), CornerRadius(5.5f))
            drawRoundRect(ink, Offset(84f, 40f), Size(11f, 24f), CornerRadius(5.5f))
        }
        Accessory.HORNS -> {
            val horns = Path().apply {
                moveTo(14f, 24f); lineTo(12f, -6f); lineTo(38f, 8f); close()
                moveTo(86f, 24f); lineTo(88f, -6f); lineTo(62f, 8f); close()
            }
            drawPath(horns, ink)
            drawPath(horns, accent, style = Stroke(width = 1.6f, join = StrokeJoin.Round))
        }
        Accessory.SPROUT -> {
            drawLine(paper, Offset(50f, 7f), Offset(50f, -4f), strokeWidth = 3f, cap = StrokeCap.Round)
            val leaves = Path().apply {
                moveTo(50f, -3f); cubicTo(38f, -4f, 34f, -12f, 36f, -16f); cubicTo(44f, -17f, 50f, -11f, 50f, -3f); close()
                moveTo(50f, -3f); cubicTo(62f, -4f, 66f, -12f, 64f, -16f); cubicTo(56f, -17f, 50f, -11f, 50f, -3f); close()
            }
            drawPath(leaves, paper)
        }
        Accessory.CROWN -> {
            val crown = Path().apply {
                moveTo(28f, 10f); lineTo(24f, -8f); lineTo(38f, 2f); lineTo(50f, -12f)
                lineTo(62f, 2f); lineTo(76f, -8f); lineTo(72f, 10f); close()
            }
            drawPath(crown, accent)
            drawPath(crown, ink.copy(alpha = 0.25f), style = Stroke(width = 1f, join = StrokeJoin.Round))
        }
        Accessory.HALO -> drawOval(
            paper.copy(alpha = 0.9f),
            topLeft = Offset(31f, -11.5f),
            size = Size(38f, 11f),
            style = Stroke(width = 3f),
        )
        Accessory.NONE -> Unit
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
