package pony.tothemoon.focusguard.ui.theme

import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * Motion values from DESIGN.md §4 "Motion" and the quoted bencho blocks, independent of Compose.
 * The Compose `AnimationSpec`s live in `Motion.kt`.
 */
object MotionTokens {
    const val PRESS_MS = 160
    const val COLOUR_MS = 200
    const val SWITCH_MS = 260
    const val FOLD_MS = 320
    const val STAGE_UP_MS = 620
    const val ENTRANCE_MS = 550
    const val ENTRANCE_STAGGER_MS = 70
    const val ENTRANCE_RISE_DP = 8f
    const val PRESS_SCALE = 0.97f
    const val HOLD_TO_UNLOCK_MS = 1200
    const val CARD_SWAP_MS = 600
    const val TOAST_DISMISS_MS = 220
    const val STAGE_HEIGHT_MS = 450

    /** `cubic-bezier(.22,1,.36,1)` */
    val OUT = floatArrayOf(0.22f, 1f, 0.36f, 1f)

    /** `cubic-bezier(.24,1.34,.38,1)` — tab highlight, switches. */
    val BOUNCE = floatArrayOf(0.24f, 1.34f, 0.38f, 1f)

    /** `cubic-bezier(.4,0,1,1)` — toast dismiss. */
    val EXIT = floatArrayOf(0.4f, 0f, 1f, 1f)

    /** bencho toast-stack spring: stiffness 380, damping 34, mass 1. */
    const val TOAST_STIFFNESS = 380f
    const val TOAST_DAMPING = 34f
    const val TOAST_MASS = 1f

    /** Compose `spring(dampingRatio, stiffness)` takes a ratio: ζ = c / (2·√(k·m)). */
    fun dampingRatio(stiffness: Float, damping: Float, mass: Float): Float =
        damping / (2f * sqrt(stiffness * mass))

    val TOAST_DAMPING_RATIO: Float = dampingRatio(TOAST_STIFFNESS, TOAST_DAMPING, TOAST_MASS)
}

/**
 * The user's system motion setting. Android exposes it as `Settings.Global.ANIMATOR_DURATION_SCALE`
 * (0 when "Remove animations" / animations off is chosen in accessibility or developer options).
 */
data class MotionPolicy(val animatorScale: Float = 1f) {
    /** Reduce motion: no breathing, trembling, springs or parallax; poses snap. */
    val reduceMotion: Boolean get() = animatorScale <= 0f

    fun duration(baseMs: Int): Int = if (reduceMotion) 0 else (baseMs * animatorScale).roundToInt()

    companion object {
        val Default = MotionPolicy(1f)
        val Reduced = MotionPolicy(0f)
    }
}
