package pony.tothemoon.focusguard.ui.screens.model

import pony.tothemoon.core.usage.UsageGoals
import pony.tothemoon.focusguard.ui.components.formatDuration

data class AppGoalRow(val packageName: String, val label: String, val usedMinutes: Int, val goalMinutes: Int) {
    val over: Boolean get() = usedMinutes > goalMinutes
    val overMinutes: Int get() = (usedMinutes - goalMinutes).coerceAtLeast(0)
}

data class UsageCardModel(
    val usedMinutes: Int,
    val goalMinutes: Int?,
    val status: String,
    val over: Boolean,
    val overMinutes: Int,
    val apps: List<AppGoalRow>,
)

/** 홈 › 사용 card (mockup v13 `UI.useCard`): today against the daily goal, then up to three goal apps. */
object UsageCards {
    /** The 사용 card lists at most this many apps. */
    const val MAX_APPS = 3

    private const val MINUTE = 60_000L

    fun build(totalMs: Long, perAppMs: Map<String, Long>, labels: Map<String, String>, goals: UsageGoals): UsageCardModel {
        val g = goals.sanitized()
        val used = (totalMs / MINUTE).toInt()
        val goal = g.dailyTotalMinutes
        val diff = if (goal == null) 0 else used - goal
        val status = when {
            goal == null -> "목표 없음"
            diff > 0 -> "${formatDuration(diff)} 넘었어요"
            diff == 0 -> "딱 다 썼어요"
            else -> "${formatDuration(-diff)} 남았어요"
        }
        val apps = g.perAppMinutes.map { (pkg, goalMin) ->
            AppGoalRow(pkg, labels[pkg] ?: pkg, ((perAppMs[pkg] ?: 0L) / MINUTE).toInt(), goalMin)
        }.sortedByDescending { it.usedMinutes }.take(MAX_APPS)
        return UsageCardModel(used, goal, status, diff > 0 && goal != null, diff.coerceAtLeast(0), apps)
    }
}
