package pony.tothemoon.focusguard.ui.screens.model

import java.time.Instant
import java.time.LocalTime
import java.time.ZoneId

/** Small Korean text helpers shared by the screens (pure, JVM-testable). */
object KoreanText {
    /** "오후 9:40" — 12-hour clock with 오전/오후, as in the mockup. */
    fun clock(time: LocalTime): String {
        val h = time.hour
        val h12 = if (h % 12 == 0) 12 else h % 12
        return (if (h < 12) "오전 " else "오후 ") + h12 + ":" + time.minute.toString().padStart(2, '0')
    }

    /** The end of a [minutes]-long span starting at [now]: "오후 9:40", or "내일 오후 1:58" past midnight. */
    fun endAt(now: LocalTime, minutes: Int): String = endAfter(now, minutes * 60L)

    /** The end of a running lock with [seconds] left at [now] (lock screen, home card), "내일" past midnight. */
    fun endAfter(now: LocalTime, seconds: Long): String {
        val crossesMidnight = now.toSecondOfDay() + seconds >= SECONDS_PER_DAY
        return (if (crossesMidnight) "내일 " else "") + clock(now.plusSeconds(seconds))
    }

    /**
     * The clock of the instant [endMs] seen at [nowMs] in [zone], "내일" when it falls on a later day. Both are
     * whole instants, so nothing is rounded away (a lock ending at 4:41:00.5 reads 4:41 at 4:40:00.7).
     */
    fun endAtMs(nowMs: Long, endMs: Long, zone: ZoneId): String {
        val now = Instant.ofEpochMilli(nowMs).atZone(zone)
        val end = Instant.ofEpochMilli(endMs).atZone(zone)
        return (if (end.toLocalDate().isAfter(now.toLocalDate())) "내일 " else "") + clock(end.toLocalTime())
    }

    /** A running lock's end: [remainingMs] read at [nowMs] (lock screen, home card). */
    fun lockEnd(nowMs: Long, remainingMs: Long, zone: ZoneId): String = endAtMs(nowMs, nowMs + remainingMs, zone)

    private const val SECONDS_PER_DAY = 24 * 60 * 60

    /** True when the last syllable of [word] has a final consonant (받침); non-Hangul counts as none. */
    fun hasFinalConsonant(word: String): Boolean {
        val last = word.trimEnd().lastOrNull() ?: return false
        if (last !in '가'..'힣') return false
        return (last - '가') % 28 != 0
    }

    /** 을/를 after [word]. */
    fun objectParticle(word: String): String = if (hasFinalConsonant(word)) "을" else "를"

    /** 은/는 after [word]. */
    fun topicParticle(word: String): String = if (hasFinalConsonant(word)) "은" else "는"

    /** 이/가 after [word]. */
    fun subjectParticle(word: String): String = if (hasFinalConsonant(word)) "이" else "가"
}
