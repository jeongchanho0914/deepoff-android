package pony.tothemoon.focusguard.ui.theme

import android.content.Context
import android.database.ContentObserver
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext

/** Curves from DESIGN.md §4. */
object DeepOffEasing {
    val Out: Easing = MotionTokens.OUT.let { CubicBezierEasing(it[0], it[1], it[2], it[3]) }
    val Bounce: Easing = MotionTokens.BOUNCE.let { CubicBezierEasing(it[0], it[1], it[2], it[3]) }
    val Exit: Easing = MotionTokens.EXIT.let { CubicBezierEasing(it[0], it[1], it[2], it[3]) }
}

/**
 * Compose animation specs for the motion tokens. Compose already applies the system animator
 * duration scale to its own animations, so durations here are the base values; under reduce motion
 * (animator scale 0) every spec snaps and components skip their idle loops.
 */
@Immutable
class DeepOffMotion(val policy: MotionPolicy) {
    val reduceMotion: Boolean get() = policy.reduceMotion

    fun <T> tween(ms: Int, easing: Easing = DeepOffEasing.Out, delayMs: Int = 0): FiniteAnimationSpec<T> =
        if (reduceMotion) snap() else tween(durationMillis = ms, delayMillis = delayMs, easing = easing)

    fun <T> press(): FiniteAnimationSpec<T> = tween(MotionTokens.PRESS_MS)
    fun <T> colour(): FiniteAnimationSpec<T> = tween(MotionTokens.COLOUR_MS)
    fun <T> switch(): FiniteAnimationSpec<T> = tween(MotionTokens.SWITCH_MS, DeepOffEasing.Bounce)
    fun <T> fold(): FiniteAnimationSpec<T> = tween(MotionTokens.FOLD_MS)
    fun <T> enter(index: Int = 0): FiniteAnimationSpec<T> =
        tween(MotionTokens.ENTRANCE_MS, delayMs = index * MotionTokens.ENTRANCE_STAGGER_MS)
    fun <T> cardSwap(): FiniteAnimationSpec<T> = tween(MotionTokens.CARD_SWAP_MS)
    fun <T> stageUp(): FiniteAnimationSpec<T> = tween(MotionTokens.STAGE_UP_MS, DeepOffEasing.Bounce)
    fun <T> toastExit(): FiniteAnimationSpec<T> = tween(MotionTokens.TOAST_DISMISS_MS, DeepOffEasing.Exit)

    /** The single toast spring: stiffness 380, damping 34, mass 1. */
    fun <T> toastSpring(): FiniteAnimationSpec<T> =
        if (reduceMotion) snap() else spring(dampingRatio = MotionTokens.TOAST_DAMPING_RATIO, stiffness = MotionTokens.TOAST_STIFFNESS)

    companion object {
        val Default = DeepOffMotion(MotionPolicy.Default)
        val Reduced = DeepOffMotion(MotionPolicy.Reduced)
    }
}

private fun readAnimatorScale(context: Context): Float =
    runCatching { Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) }
        .getOrDefault(1f)

/** The system animator duration scale, kept current while composed ("Remove animations" → 0). */
@Composable
fun rememberSystemMotionPolicy(): MotionPolicy {
    val context = LocalContext.current
    var scale by remember { mutableFloatStateOf(readAnimatorScale(context)) }
    DisposableEffect(context) {
        val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) {
                scale = readAnimatorScale(context)
            }
        }
        val uri = Settings.Global.getUriFor(Settings.Global.ANIMATOR_DURATION_SCALE)
        runCatching { context.contentResolver.registerContentObserver(uri, false, observer) }
        onDispose { runCatching { context.contentResolver.unregisterContentObserver(observer) } }
    }
    return MotionPolicy(scale)
}
