package pony.tothemoon.focusguard.ui.theme

/**
 * How frosted layers are drawn (DESIGN.md "Light and colour refraction › Android").
 * - [BLUR]: translucent glass fill over a RenderEffect-blurred backdrop (API 31+).
 * - [SOLID]: opaque tinted fill (`--glass-solid`) with the same rim, gradient and shadow.
 */
enum class GlassMode { BLUR, SOLID }

object GlassPolicy {
    /** `RenderEffect.createBlurEffect` / `Modifier.blur` are available from Android 12 (API 31). */
    const val MIN_BLUR_SDK = 31

    /** At most this many glass layers should be on screen at once (performance budget). */
    const val MAX_LAYERS = 3

    fun modeFor(sdkInt: Int, reduceTransparency: Boolean, powerSave: Boolean): GlassMode =
        if (sdkInt >= MIN_BLUR_SDK && !reduceTransparency && !powerSave) GlassMode.BLUR else GlassMode.SOLID
}
