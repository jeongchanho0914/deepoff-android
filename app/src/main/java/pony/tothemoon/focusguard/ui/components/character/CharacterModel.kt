package pony.tothemoon.focusguard.ui.components.character

import pony.tothemoon.focusguard.ui.theme.ColorMath.mix
import pony.tothemoon.focusguard.ui.theme.DeepOffTokens
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/** Eye shape in the 100×100 character box, before the ×1.3 legibility scale: width, height, corner, tilt°. */
data class EyeShape(val width: Float, val height: Float, val corner: Float, val tiltDeg: Float = 0f) {
    companion object {
        val PILL = EyeShape(9f, 15f, 4.5f)
        val ROUND = EyeShape(11.5f, 11.5f, 5.75f)
        val TALL = EyeShape(7f, 18f, 3.5f)
        val WIDE = EyeShape(15f, 9f, 4.5f)
        val SQUARE = EyeShape(11f, 11f, 3f)
        val DOT = EyeShape(7f, 7f, 3.5f)
        val SOFT = EyeShape(9f, 15f, 4.5f, -13f)
        val PROUD = EyeShape(10f, 13f, 5f, 12f)
        val COOL = EyeShape(14f, 5.5f, 2.75f, 16f)
        val SLEEPY = EyeShape(14f, 6f, 3f, -10f)
    }
}

/** Accessories drawn on top (front) or behind the body; all inside the character's own bounds. */
enum class Accessory(val behind: Boolean) {
    NONE(false), ANTENNA(true), BOW(false), CAP(false), HEADPHONES(false),
    HORNS(true), SPROUT(false), CROWN(false), HALO(true),
}

/** Colour roles: the palette's paper (I), ink (K), accent (V), or the default glass body. */
enum class BodyColour { GLASS, ACCENT, PAPER, SALMON, PEACH, ASH, EMBER }
enum class EyeColour { PAPER_EYE, INK, ACCENT, PAPER }

data class CharacterVariant(
    val index: Int,
    val name: String,
    val body: BodyColour,
    val eyeColour: EyeColour,
    val eyes: EyeShape,
    val accessory: Accessory,
)

/** The ten cubes (DESIGN.md §5 "Character + eyes", mockup `UI.CHARS`). Eyes only — no mouth, no blush. */
object CharacterCatalog {
    val all: List<CharacterVariant> = listOf(
        CharacterVariant(0, "까망이", BodyColour.GLASS, EyeColour.PAPER_EYE, EyeShape.PILL, Accessory.NONE),
        CharacterVariant(1, "주홍이", BodyColour.ACCENT, EyeColour.INK, EyeShape.ROUND, Accessory.NONE),
        CharacterVariant(2, "아이보리", BodyColour.PAPER, EyeColour.INK, EyeShape.TALL, Accessory.ANTENNA),
        CharacterVariant(3, "연어", BodyColour.SALMON, EyeColour.INK, EyeShape.SOFT, Accessory.BOW),
        CharacterVariant(4, "복숭아", BodyColour.PEACH, EyeColour.INK, EyeShape.WIDE, Accessory.CAP),
        CharacterVariant(5, "잿빛", BodyColour.ASH, EyeColour.PAPER, EyeShape.SQUARE, Accessory.HEADPHONES),
        CharacterVariant(6, "불꽃", BodyColour.GLASS, EyeColour.ACCENT, EyeShape.COOL, Accessory.HORNS),
        CharacterVariant(7, "새싹", BodyColour.EMBER, EyeColour.PAPER, EyeShape.DOT, Accessory.SPROUT),
        CharacterVariant(8, "왕관", BodyColour.PAPER, EyeColour.ACCENT, EyeShape.PROUD, Accessory.CROWN),
        CharacterVariant(9, "달무리", BodyColour.GLASS, EyeColour.PAPER_EYE, EyeShape.SLEEPY, Accessory.HALO),
    )

    fun variant(index: Int): CharacterVariant = all.getOrElse(index) { all[0] }
}

/** Resolved ARGB colours of one variant in one palette × mode. */
data class CharacterColours(val bodyTop: Int, val bodyBottom: Int, val line: Int, val eye: Int, val paper: Int, val ink: Int, val accent: Int)

object CharacterColourResolver {
    fun resolve(v: CharacterVariant, t: DeepOffTokens): CharacterColours {
        val i = t.ivory
        val k = t.black
        val a = t.accent
        val (top, bottom) = when (v.body) {
            BodyColour.GLASS -> t.bodyTop to t.bodyBottom
            BodyColour.ACCENT -> a to mix(a, 0.66f, k)
            BodyColour.PAPER -> i to mix(i, if (v.accessory == Accessory.CROWN) 0.76f else 0.80f, k)
            BodyColour.SALMON -> mix(a, 0.62f, i) to mix(a, 0.40f, k)
            BodyColour.PEACH -> mix(a, 0.32f, i) to mix(a, 0.26f, k)
            BodyColour.ASH -> mix(i, 0.62f, k) to mix(i, 0.34f, k)
            BodyColour.EMBER -> mix(a, 0.86f, k) to mix(a, 0.40f, k)
        }
        val eye = when (v.eyeColour) {
            EyeColour.PAPER_EYE -> t.eye
            EyeColour.INK -> k
            EyeColour.ACCENT -> a
            EyeColour.PAPER -> i
        }
        return CharacterColours(top, bottom, t.bodyLine, eye, i, k, a)
    }
}

/** Anger stages 0 평온 · 1 눈치 · 2 언짢음 · 3 화남 · 4 폭발 (DESIGN.md §5 "Anger stages", §8 stage rule). */
object EmotionStage {
    const val CALM = 0
    const val MAX = 4
    val NAMES = listOf("평온", "눈치", "언짢음", "화남", "폭발")

    /** `UI.MOOD_SHAPE`: eye [width ×, height ×, inner-corner tilt °] per stage. */
    private val MOOD_SHAPE = arrayOf(
        floatArrayOf(1f, 1f, 0f),
        floatArrayOf(1.08f, 0.72f, 6f),
        floatArrayOf(1.26f, 0.5f, 13f),
        floatArrayOf(1.5f, 0.33f, 26f),
        floatArrayOf(1.58f, 0.3f, 31f),
    )

    fun fromUsage(usedMinutes: Int, goalMinutes: Int, appGoalsOver: Int): Int {
        val over = usedMinutes - goalMinutes
        return when {
            over >= 60 || appGoalsOver >= 2 -> 4
            over >= 30 -> 3
            over >= 0 -> 2
            usedMinutes >= goalMinutes * 0.8f -> 1
            else -> 0
        }
    }

    /** Eye shape for a possibly fractional stage, so the eyes ease from one stage to the next. */
    fun moodShape(stage: Float): FloatArray {
        val a = stage.coerceIn(0f, MAX.toFloat())
        val i = min(MAX - 1, floor(a).toInt())
        val f = a - i
        val lo = MOOD_SHAPE[i]
        val hi = MOOD_SHAPE[i + 1]
        return FloatArray(3) { lo[it] + (hi[it] - lo[it]) * f }
    }
}

enum class VeinSize { NONE, SMALL, BIG }

/** Everything the character needs to draw one stage; values from the mockup's `[data-mood]` CSS. */
data class EmotionVisuals(
    val stage: Int,
    val eyeWidthScale: Float,
    val eyeHeightScale: Float,
    val eyeTiltDeg: Float,
    /** Accent ("anger colour") laid over the body. */
    val warmAlpha: Float,
    val breathPeriodMs: Int,
    /** Peak scale of breathing; 1 = no breathing. */
    val breathAmplitude: Float,
    /** A short side shake every N ms (stage 2); 0 = none. */
    val shakeEveryMs: Int,
    val trembleAmplitudeDp: Float,
    val tremblePeriodMs: Int,
    val steam: Boolean,
    val vein: VeinSize,
    val flames: Boolean,
    val heatHaze: Boolean,
    val glow: Boolean,
    /** Swell → bang squash-stretch period (stage 4); 0 = none. */
    val bangPeriodMs: Int,
    val whiteEyes: Boolean,
    val blinks: Boolean,
    val blinkMinMs: Int,
    val blinkSpreadMs: Int,
    /** Still pose scale under reduce motion (폭발 shows a held swell). */
    val staticScaleX: Float = 1f,
    val staticScaleY: Float = 1f,
) {
    companion object {
        private val BLINK = arrayOf(intArrayOf(2600, 3200), intArrayOf(1700, 1600), intArrayOf(1000, 1100), intArrayOf(4200, 2600))

        fun forStage(stage: Int, reduceMotion: Boolean): EmotionVisuals {
            val s = stage.coerceIn(0, EmotionStage.MAX)
            val shape = EmotionStage.moodShape(s.toFloat())
            val live = EmotionVisuals(
                stage = s,
                eyeWidthScale = shape[0],
                eyeHeightScale = shape[1],
                eyeTiltDeg = shape[2],
                warmAlpha = floatArrayOf(0f, 0.16f, 0.34f, 0.82f, 0.95f)[s],
                breathPeriodMs = intArrayOf(4200, 3200, 2200, 1000, 720)[s],
                breathAmplitude = floatArrayOf(1.018f, 1.024f, 1.032f, 1.05f, 1.06f)[s],
                shakeEveryMs = if (s == 2) 3400 else 0,
                trembleAmplitudeDp = floatArrayOf(0f, 0f, 0f, 1.3f, 2f)[s],
                tremblePeriodMs = intArrayOf(0, 0, 0, 95, 80)[s],
                steam = s == 3,
                vein = when (s) { 3 -> VeinSize.SMALL; 4 -> VeinSize.BIG; else -> VeinSize.NONE },
                flames = s == 4,
                heatHaze = s == 4,
                glow = s == 4,
                bangPeriodMs = if (s == 4) 1100 else 0,
                whiteEyes = s == 4,
                blinks = s < 4,
                blinkMinMs = if (s < 4) BLINK[s][0] else 0,
                blinkSpreadMs = if (s < 4) BLINK[s][1] else 0,
            )
            if (!reduceMotion) return live
            // Reduce motion: colour and eye shape only; 폭발 keeps a still pose (white eyes, vein, flames, glow).
            return live.copy(
                breathAmplitude = 1f,
                shakeEveryMs = 0,
                trembleAmplitudeDp = 0f,
                tremblePeriodMs = 0,
                steam = false,
                heatHaze = false,
                bangPeriodMs = 0,
                blinks = false,
                staticScaleX = if (s == 4) 1.1f else 1f,
                staticScaleY = if (s == 4) 1.04f else 1f,
            )
        }
    }
}

/** One eye in the 100×100 box: centre, size, corner radius, rotation (°), visible. */
data class EyeGeometry(val cx: Float, val cy: Float, val width: Float, val height: Float, val corner: Float, val rotationDeg: Float, val visible: Boolean)

/**
 * bencho eye-tracker: each eye is a point on a sphere (radius 50, gap ±0.19) turned by yaw/pitch
 * from the look point (x, y ∈ −1..1). Nearer eyes are larger; the pair tilts by `64·x·y`.
 */
object EyeMath {
    const val GAP = 0.19f
    const val RADIUS = 50f
    const val PAIR_TILT = 64f
    const val SCALE = 1.3f

    fun eyes(lookX: Float, lookY: Float, shape: EyeShape, moodStage: Float, lid: Float, scale: Float = SCALE): List<EyeGeometry> {
        val x = lookX.coerceIn(-1f, 1f)
        val y = lookY.coerceIn(-1f, 1f)
        val yaw = asin(x.coerceIn(-0.92f, 0.92f))
        val pitch = -asin(y.coerceIn(-0.92f, 0.92f))
        val cy = cos(yaw)
        val sy = sin(yaw)
        val cp = cos(pitch)
        val sp = sin(pitch)
        val tilt = PAIR_TILT * x * y
        val mm = EmotionStage.moodShape(moodStage)
        return listOf(-GAP, GAP).mapIndexed { i, x0 ->
            val z0 = sqrt(1f - x0 * x0)
            val x1 = x0 * cy + z0 * sy
            val z1 = -x0 * sy + z0 * cy
            val y2 = -z1 * sp
            val z2 = z1 * cp
            val near = z2.coerceIn(0f, 1f)
            val k = 0.45f + 0.55f * near
            val sx = k * (0.7f + 0.3f * near)
            val w = shape.width * scale * sx * mm[0]
            val h = max(0.6f, shape.height * scale * k * lid.coerceIn(0f, 1f) * mm[1])
            val inner = shape.tiltDeg + mm[2]
            EyeGeometry(
                cx = 50f + x1 * RADIUS,
                cy = 50f + y2 * RADIUS,
                width = w,
                height = h,
                corner = minOf(shape.corner * scale, w / 2f, h / 2f),
                rotationDeg = tilt + if (i == 0) inner else -inner,
                visible = z2 >= 0.05f,
            )
        }
    }

    /** Blink lid: 160 ms, `1 − 0.9·sin(π·t/160)`. */
    fun blinkLid(msSinceBlink: Long): Float =
        if (msSinceBlink in 0 until 160) 1f - 0.9f * sin(msSinceBlink / 160f * Math.PI.toFloat()) else 1f
}

/**
 * Device tilt → look point (DESIGN.md §5 Tilt, §8): neutral pitch 40°, ±28° = full look, low-pass 0.35,
 * readings that change less than 0.5° are skipped (no redraw).
 */
object TiltMapper {
    const val NEUTRAL_PITCH = 40f
    const val FULL_LOOK_DEG = 28f
    const val SMOOTHING = 0.35f
    const val MIN_CHANGE_DEG = 0.5f

    data class Look(val x: Float, val y: Float)

    fun map(pitchDeg: Float, rollDeg: Float): Look = Look(
        x = (rollDeg / FULL_LOOK_DEG).coerceIn(-1f, 1f),
        y = ((pitchDeg - NEUTRAL_PITCH) / FULL_LOOK_DEG).coerceIn(-1f, 1f),
    )

    fun shouldApply(lastPitch: Float?, lastRoll: Float?, pitch: Float, roll: Float): Boolean {
        if (lastPitch == null || lastRoll == null) return true
        return kotlin.math.abs(pitch - lastPitch) >= MIN_CHANGE_DEG || kotlin.math.abs(roll - lastRoll) >= MIN_CHANGE_DEG
    }

    fun smooth(previous: Look, target: Look): Look = Look(
        x = previous.x + (target.x - previous.x) * SMOOTHING,
        y = previous.y + (target.y - previous.y) * SMOOTHING,
    )
}
