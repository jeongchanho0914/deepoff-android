package pony.tothemoon.focusguard.ui.components

/**
 * The timing of a press-and-hold button, apart from Compose so it can be tested with plain numbers.
 * A press completes exactly [holdMs] after it went down, counted from the event times, not from frames.
 * The finger may wander anywhere inside the button plus [slopPx] around it; only leaving that area
 * cancels. Releasing at or after [holdMs] completes even if no frame ran in between.
 */
class HoldGesture(holdMs: Long, private val slopPx: Float) {
    private val holdMs = holdMs.coerceAtLeast(1L)
    enum class Phase { IDLE, HOLDING, DONE, CANCELED }

    var phase: Phase = Phase.IDLE
        private set
    private var downMs = 0L
    private var width = 0f
    private var height = 0f

    /** A new press always starts from zero; a finished hold stays finished. */
    fun press(atMs: Long, x: Float, y: Float, width: Float, height: Float): Phase {
        if (phase == Phase.DONE) return phase
        this.width = width
        this.height = height
        downMs = atMs
        phase = if (inside(x, y)) Phase.HOLDING else Phase.CANCELED
        return phase
    }

    fun move(atMs: Long, x: Float, y: Float): Phase {
        if (phase != Phase.HOLDING) return phase
        if (!inside(x, y)) {
            phase = Phase.CANCELED
            return phase
        }
        return frame(atMs)
    }

    fun frame(atMs: Long): Phase {
        if (phase == Phase.HOLDING && held(atMs)) phase = Phase.DONE
        return phase
    }

    fun release(atMs: Long): Phase {
        if (phase != Phase.HOLDING) return phase
        phase = if (held(atMs)) Phase.DONE else Phase.CANCELED
        return phase
    }

    /** The system took the pointer away (or the gesture was reset): never a completed hold. */
    fun cancel(): Phase {
        if (phase == Phase.HOLDING) phase = Phase.CANCELED
        return phase
    }

    private fun held(atMs: Long): Boolean = atMs - downMs >= holdMs

    /** 0..1 of the fill at [atMs]: proportional while holding, full once done, empty otherwise. */
    fun progress(atMs: Long): Float = when (phase) {
        Phase.DONE -> 1f
        Phase.HOLDING -> ((atMs - downMs).toFloat() / holdMs).coerceIn(0f, 1f)
        else -> 0f
    }

    private fun inside(x: Float, y: Float): Boolean =
        x >= -slopPx && x <= width + slopPx && y >= -slopPx && y <= height + slopPx
}
