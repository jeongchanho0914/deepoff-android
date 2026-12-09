package pony.tothemoon.core.safety

object ForegroundServiceStartSafety {
    inline fun startSafely(start: () -> Unit): Boolean = try {
        start()
        true
    } catch (_: RuntimeException) {
        false
    }
}
