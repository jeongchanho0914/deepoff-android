package pony.tothemoon.focusguard.ui.components

/**
 * Google-Clock-style duration entry (DESIGN.md §5 "Keypad sheet", mockup `UI.DurSheet`).
 *
 * Digits fill `h:mm` from the right: `1 → 0:01`, `12 → 0:12`, `125 → 1:25`. The last two digits are
 * minutes and may exceed 59 (`90 → 1시간 30분`). The keypad opens at the current value; the first key
 * replaces it ([fresh]). At most four digits are kept; leading zeros are dropped.
 * Values outside [minMinutes]..[maxMinutes] are shown with the reason and 완료 is disabled
 * (visible validation, no silent clamp).
 */
data class DurationKeypadState(
    val digits: String,
    val fresh: Boolean,
    val minMinutes: Int = DEFAULT_MIN,
    val maxMinutes: Int = DEFAULT_MAX,
) {
    val totalMinutes: Int
        get() {
            val d = digits.trimStart('0')
            if (d.isEmpty()) return 0
            val hours = if (d.length > 2) d.dropLast(2).toInt() else 0
            val minutes = d.takeLast(2).toInt()
            return hours * 60 + minutes
        }

    val hours: Int get() = totalMinutes / 60
    val minutes: Int get() = totalMinutes % 60

    /** The reason the value cannot be confirmed, in the app's voice, or null when it is valid. */
    val error: String?
        get() = when {
            totalMinutes < minMinutes -> "${formatDuration(minMinutes)} 이상으로 정해 주세요"
            totalMinutes > maxMinutes -> "${formatDuration(maxMinutes)}까지만 정할 수 있어요"
            else -> null
        }

    val canConfirm: Boolean get() = error == null

    /** A digit key `0`–`9` or the `00` key. Anything else is ignored. */
    fun press(key: String): DurationKeypadState {
        if (key.isEmpty() || key.length > 2 || !key.all { it.isDigit() }) return this
        val base = if (fresh) "" else digits
        val next = (base + key).replace(LEADING_ZEROS, "").take(MAX_DIGITS)
        return copy(digits = next, fresh = false)
    }

    fun backspace(): DurationKeypadState =
        copy(digits = if (fresh) "" else digits.dropLast(1), fresh = false)

    /** A quick chip (15분 · 45분 · 90분 · 3시간 …) sets the value; the next digit appends to it. */
    fun chip(minutes: Int): DurationKeypadState = copy(digits = digitsFor(minutes), fresh = false)

    companion object {
        const val DEFAULT_MIN = 1
        const val DEFAULT_MAX = 720
        const val MAX_DIGITS = 4
        val DEFAULT_CHIPS = listOf(15, 45, 90, 180)
        private val LEADING_ZEROS = Regex("^0+(?=\\d)")

        fun open(valueMinutes: Int, minMinutes: Int = DEFAULT_MIN, maxMinutes: Int = DEFAULT_MAX): DurationKeypadState =
            DurationKeypadState(digitsFor(valueMinutes), fresh = true, minMinutes = minMinutes, maxMinutes = maxMinutes)

        fun digitsFor(minutes: Int): String {
            val m = minutes.coerceAtLeast(0)
            return ((m / 60) * 100 + m % 60).toString()
        }
    }
}

/** `UI.dur`: 45 → "45분", 60 → "1시간", 90 → "1시간 30분". */
fun formatDuration(minutes: Int): String {
    val h = minutes / 60
    val r = minutes % 60
    return when {
        h == 0 -> "${minutes}분"
        r == 0 -> "${h}시간"
        else -> "${h}시간 ${r}분"
    }
}
