package pony.tothemoon.core.usage

import java.time.LocalDate
import java.time.ZoneId

/** What was already sent today. Saved on the device between evaluations. */
data class GoalNotifyState(
    val dayKey: LocalDate? = null,
    /** Highest stage already notified today (0 = none). */
    val highestNotified: Int = 0,
    val lastNotifiedAtMs: Long = 0L,
)

data class GoalNotifyDecision(val notify: Boolean, val state: GoalNotifyState)

/**
 * When to tell the user the stage went up: only when it rises above what was already sent today, at most
 * once per [MIN_GAP_MS], never while a lock is active, never for calm. A held-back notification is not
 * recorded, so the next evaluation sends it once the gap or the lock is over.
 */
object GoalNotificationPolicy {
    const val MIN_GAP_MS = 15L * MINUTE_MS

    fun decide(
        state: GoalNotifyState,
        stage: EmotionStage,
        nowMs: Long,
        zone: ZoneId,
        lockActive: Boolean,
    ): GoalNotifyDecision {
        val today = DayBoundary.dayKey(nowMs, zone)
        val current = if (state.dayKey == today) state else GoalNotifyState(dayKey = today)
        val gapOk = current.lastNotifiedAtMs == 0L || nowMs < current.lastNotifiedAtMs ||
            nowMs - current.lastNotifiedAtMs >= MIN_GAP_MS
        val rises = stage != EmotionStage.CALM && stage.level > current.highestNotified
        if (!rises || lockActive || !gapOk) return GoalNotifyDecision(false, current)
        return GoalNotifyDecision(true, current.copy(highestNotified = stage.level, lastNotifiedAtMs = nowMs))
    }
}

/** Notification copy: 해요체, firmer with each stage, no insults. Titles follow the approved design. */
object GoalNotificationCopy {
    data class Copy(val title: String, val body: String)

    fun forStage(stage: EmotionStage, line: String?): Copy? {
        val title = when (stage) {
            EmotionStage.CALM -> return null
            EmotionStage.WARY -> "이쯤에서 마무리해 볼까요?"
            EmotionStage.PEEVED -> "이제 그만 잠가 주세요."
            EmotionStage.ANGRY -> "지금 바로 내려놓아요."
            EmotionStage.EXPLODED -> "더는 안 돼요. 지금 잠그기를 눌러요."
        }
        val fallback = when (stage) {
            EmotionStage.WARY -> "오늘 목표의 80%에 가까워졌어요"
            EmotionStage.PEEVED -> "오늘 목표에 닿았어요"
            EmotionStage.ANGRY -> "오늘 목표를 많이 넘었어요"
            else -> "오늘 목표를 크게 넘었어요"
        }
        return Copy(title, line ?: fallback)
    }

    const val PRAISE_TITLE = "개운하게 일어났어요"
    const val LOCK_NOW_ACTION = "지금 잠그기"
}
