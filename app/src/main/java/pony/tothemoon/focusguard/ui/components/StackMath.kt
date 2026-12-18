package pony.tothemoon.focusguard.ui.components

import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.tanh

/**
 * Card stack geometry (DESIGN.md §5 "Card stack", mockup `UI.CardSwap` v12). Units are dp.
 * All cards face front; slot k sits 16k lower and 56k deeper (perspective 900 from the bottom edge),
 * 14 % darker per step, and slots beyond 2 fade out.
 */
object CardStackMath {
    const val STEP_Y = 16f
    const val STEP_Z = 56f
    const val PERSPECTIVE = 900f
    const val DARKEN_PER_STEP = 0.14f
    const val MAX_TILT_DEG = 8f
    const val MAX_DRAG_X = 26f
    const val MAX_DRAG_Y = 40f
    const val FULL_PROGRESS_DISTANCE = 130f
    const val TAP_DISTANCE = 6f
    const val SWAP_DISTANCE = 70f
    const val FLING_DISTANCE = 24f
    const val FLING_SPEED = 0.6f // dp per ms

    data class Slot(val y: Float, val scale: Float, val brightness: Float, val alpha: Float)

    data class DragPose(
        val x: Float,
        val y: Float,
        val rotationX: Float,
        val rotationY: Float,
        val scale: Float,
        /** 0..1: how far the cards behind have moved one step forward. */
        val progress: Float,
    )

    enum class Release { SWAP, SPRING_BACK }

    fun <T> swap(order: List<T>): List<T> = if (order.size < 2) order else order.drop(1) + order.first()

    fun <T> bringToFront(order: List<T>, item: T): List<T> {
        val i = order.indexOf(item)
        return if (i <= 0) order else order.drop(i) + order.take(i)
    }

    /** Pose of the card at (possibly fractional, while dragging) depth [depth]. */
    fun slot(depth: Float): Slot {
        val k = depth.coerceIn(0f, 3f)
        val z = STEP_Z * k
        return Slot(
            y = STEP_Y * k,
            // translateZ(−56k) under perspective 900 ≈ uniform scale P / (P + z).
            scale = PERSPECTIVE / (PERSPECTIVE + z),
            brightness = 1f - DARKEN_PER_STEP * k,
            alpha = if (depth > 2f) max(0f, 3f - depth) else 1f,
        )
    }

    /** The front card follows the finger a little (rubber band) and tilts at most 8°. */
    fun drag(dx: Float, dy: Float): DragPose {
        val far = hypot(dx, dy)
        val p = min(1f, far / FULL_PROGRESS_DISTANCE)
        return DragPose(
            x = MAX_DRAG_X * tanh(dx / 100f),
            y = MAX_DRAG_Y * tanh(dy / 100f),
            rotationX = (-dy * 0.05f).coerceIn(-MAX_TILT_DEG, MAX_TILT_DEG),
            rotationY = (dx * 0.06f).coerceIn(-MAX_TILT_DEG, MAX_TILT_DEG),
            scale = 1f - 0.04f * p,
            progress = p,
        )
    }

    /**
     * A card gesture is cancelled when a child took the release (a button's click) or took a move first
     * (the card's own scroll when a large font makes the face taller than the stage).
     */
    fun gestureCancelled(upConsumed: Boolean, childScrolled: Boolean): Boolean = upConsumed || childScrolled

    /** Tap (< 6), long drag (> 70) or quick fling (> 0.6 dp/ms and > 24) swaps; a cancelled gesture never does. */
    fun release(dx: Float, dy: Float, durationMs: Long, cancelled: Boolean): Release {
        if (cancelled) return Release.SPRING_BACK
        val far = hypot(dx, dy)
        val quick = far / max(1L, durationMs).toFloat() > FLING_SPEED
        return if (far < TAP_DISTANCE || far > SWAP_DISTANCE || (quick && far > FLING_DISTANCE)) Release.SWAP else Release.SPRING_BACK
    }
}

/**
 * Toast stack geometry (bencho toast-stack, DESIGN.md §5 "Toast stack"). k = 0 is the newest, in front.
 * Collapsed: `y = (N−1−k)·peek`, scale `1 − 0.05k`, three shown. Open: `y = (N−1−k)·(64 + gap)`.
 */
object ToastStackMath {
    const val HEIGHT = 64f
    const val PEEK = 14f
    const val GAP = 10f
    const val SHOWN = 3
    const val EMPTY_HEIGHT = 56f

    data class Place(val y: Float, val scale: Float, val alpha: Float)

    fun place(k: Int, n: Int, open: Boolean): Place {
        val alpha = if (!open && k >= SHOWN) 0f else 1f
        if (open) return Place(y = (n - 1 - k) * (HEIGHT + GAP), scale = 1f, alpha = 1f)
        val shown = min(n, SHOWN)
        val d = min(k, shown - 1).coerceAtLeast(0)
        return Place(y = (shown - 1 - d) * PEEK, scale = 1f - d * 0.05f, alpha = alpha)
    }

    fun height(n: Int, open: Boolean): Float = when {
        n <= 0 -> EMPTY_HEIGHT
        open -> n * HEIGHT + (n - 1) * GAP
        else -> HEIGHT + (min(n, SHOWN) - 1) * PEEK
    }
}
