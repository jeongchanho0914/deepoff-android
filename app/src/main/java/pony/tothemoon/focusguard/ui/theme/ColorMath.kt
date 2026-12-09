package pony.tothemoon.focusguard.ui.theme

import kotlin.math.pow
import kotlin.math.roundToInt

/**
 * Pure ARGB colour helpers (no Android, no Compose) so the design tokens and their
 * contrast guarantees can be checked in JVM unit tests.
 *
 * Colours are packed `0xAARRGGBB` ints, the same layout as `android.graphics.Color`
 * and `androidx.compose.ui.graphics.Color(Int)`.
 */
object ColorMath {
    fun rgb(hex: Long): Int = (0xFF000000L or (hex and 0xFFFFFFL)).toInt()

    fun alpha(c: Int): Int = (c ushr 24) and 0xFF
    fun red(c: Int): Int = (c shr 16) and 0xFF
    fun green(c: Int): Int = (c shr 8) and 0xFF
    fun blue(c: Int): Int = c and 0xFF

    fun argb(a: Int, r: Int, g: Int, b: Int): Int =
        (a.coerceIn(0, 255) shl 24) or (r.coerceIn(0, 255) shl 16) or (g.coerceIn(0, 255) shl 8) or b.coerceIn(0, 255)

    /** The same colour with alpha [a] (0..1), like CSS `rgba(r,g,b,a)`. */
    fun withAlpha(c: Int, a: Float): Int = argb((a.coerceIn(0f, 1f) * 255f).roundToInt(), red(c), green(c), blue(c))

    /** CSS `color-mix(in srgb, a p%, b)`: per-channel interpolation in sRGB, opaque result. */
    fun mix(a: Int, fractionOfA: Float, b: Int): Int {
        val p = fractionOfA.coerceIn(0f, 1f)
        fun ch(x: Int, y: Int) = (x * p + y * (1f - p)).roundToInt()
        return argb(255, ch(red(a), red(b)), ch(green(a), green(b)), ch(blue(a), blue(b)))
    }

    /** Source-over compositing of [top] on [bottom]; the result is opaque when [bottom] is. */
    fun over(top: Int, bottom: Int): Int {
        val ta = alpha(top) / 255f
        val ba = alpha(bottom) / 255f
        val outA = ta + ba * (1f - ta)
        if (outA <= 0f) return 0
        fun ch(t: Int, b: Int) = ((t * ta + b * ba * (1f - ta)) / outA).roundToInt()
        return argb((outA * 255f).roundToInt(), ch(red(top), red(bottom)), ch(green(top), green(bottom)), ch(blue(top), blue(bottom)))
    }

    /** WCAG 2.x relative luminance of the opaque colour. */
    fun luminance(c: Int): Double {
        fun lin(v: Int): Double {
            val s = v / 255.0
            return if (s <= 0.03928) s / 12.92 else ((s + 0.055) / 1.055).pow(2.4)
        }
        return 0.2126 * lin(red(c)) + 0.7152 * lin(green(c)) + 0.0722 * lin(blue(c))
    }

    /** WCAG contrast ratio of two opaque colours (1..21). */
    fun contrast(a: Int, b: Int): Double {
        val la = luminance(a)
        val lb = luminance(b)
        val hi = maxOf(la, lb)
        val lo = minOf(la, lb)
        return (hi + 0.05) / (lo + 0.05)
    }

    /** Contrast of a possibly translucent [fg] drawn over an opaque [bg]. */
    fun contrastOver(fg: Int, bg: Int): Double = contrast(over(fg, bg), bg)
}
