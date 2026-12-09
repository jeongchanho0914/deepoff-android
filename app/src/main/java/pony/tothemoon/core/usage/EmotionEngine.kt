package pony.tothemoon.core.usage

/** 0 평온 · 1 눈치 · 2 언짢음 · 3 화남 · 4 폭발. */
enum class EmotionStage(val level: Int) {
    CALM(0), WARY(1), PEEVED(2), ANGRY(3), EXPLODED(4);

    companion object {
        fun of(level: Int): EmotionStage = entries.first { it.level == level.coerceIn(0, 4) }
    }
}

/** An app that has used [usedMs] of a [goalMinutes] goal. */
data class AppOverage(val packageName: String, val usedMs: Long, val goalMinutes: Int) {
    val overMinutes: Long get() = ((usedMs - goalMinutes * MINUTE_MS) / MINUTE_MS).coerceAtLeast(0L)
}

data class EmotionState(
    val stage: EmotionStage,
    val totalStage: EmotionStage,
    val appStage: EmotionStage,
    /** The app furthest over its goal (null when none is over). */
    val worstApp: AppOverage?,
    /** One line for the character card, in 해요체. Null when calm or no goal. */
    val line: String?,
    /** The day after a kept goal: calm plus a hop. */
    val praise: Boolean,
) {
    companion object {
        val CALM = EmotionState(EmotionStage.CALM, EmotionStage.CALM, EmotionStage.CALM, null, null, false)
    }
}

/** Pure emotion rules. All thresholds use whole milliseconds, so the boundaries are exact. */
object EmotionEngine {
    private const val WARY_PERCENT = 80L
    private const val ANGRY_OVER_MS = 30L * MINUTE_MS
    private const val EXPLODED_OVER_MS = 60L * MINUTE_MS
    private const val EXPLODED_APPS_OVER = 2

    /** Stage of one goal: <80% calm, ≥80% wary, ≥100% peeved, +30 min angry, +60 min exploded. */
    fun stageFor(usedMs: Long, goalMinutes: Int): EmotionStage {
        if (goalMinutes <= 0) return EmotionStage.CALM
        val goalMs = goalMinutes * MINUTE_MS
        val over = usedMs - goalMs
        return when {
            over >= EXPLODED_OVER_MS -> EmotionStage.EXPLODED
            over >= ANGRY_OVER_MS -> EmotionStage.ANGRY
            usedMs >= goalMs -> EmotionStage.PEEVED
            usedMs * 100L >= goalMs * WARY_PERCENT -> EmotionStage.WARY
            else -> EmotionStage.CALM
        }
    }

    fun evaluate(
        totalMs: Long,
        perAppMs: Map<String, Long>,
        goals: UsageGoals,
        labelOf: (String) -> String = { it },
        praise: Boolean = false,
    ): EmotionState {
        val goals = goals.sanitized()
        val totalStage = goals.dailyTotalMinutes?.let { stageFor(totalMs, it) } ?: EmotionStage.CALM

        val appStatuses = goals.perAppMinutes.map { (pkg, goal) ->
            AppOverage(pkg, perAppMs[pkg] ?: 0L, goal)
        }
        var appStage = appStatuses.maxOfOrNull { stageFor(it.usedMs, it.goalMinutes).level }
            ?.let(EmotionStage::of) ?: EmotionStage.CALM
        val exceeded = appStatuses.count { it.usedMs > it.goalMinutes * MINUTE_MS }
        if (exceeded >= EXPLODED_APPS_OVER) appStage = EmotionStage.EXPLODED

        val stage = EmotionStage.of(maxOf(totalStage.level, appStage.level))
        val worst = appStatuses.filter { it.usedMs > it.goalMinutes * MINUTE_MS }
            .maxByOrNull { it.overMinutes }
        val line = lineFor(stage, totalStage, appStage, totalMs, goals, worst, appStatuses, labelOf)
        return EmotionState(stage, totalStage, appStage, worst, line, praise && stage == EmotionStage.CALM)
    }

    private fun lineFor(
        stage: EmotionStage,
        totalStage: EmotionStage,
        appStage: EmotionStage,
        totalMs: Long,
        goals: UsageGoals,
        worst: AppOverage?,
        apps: List<AppOverage>,
        labelOf: (String) -> String,
    ): String? {
        if (stage == EmotionStage.CALM) return null
        val dailyGoal = goals.dailyTotalMinutes
        // The goal that drives the stage speaks; on a tie the app does (it names what to put down).
        if (worst != null && appStage.level >= totalStage.level) {
            return "${labelOf(worst.packageName)} 목표 ${formatMinutes(worst.goalMinutes.toLong())}을 " +
                "${formatMinutes(worst.overMinutes)} 넘었어요"
        }
        if (dailyGoal != null && totalMs > dailyGoal * MINUTE_MS) {
            val over = (totalMs - dailyGoal * MINUTE_MS) / MINUTE_MS
            return "하루 목표 ${formatMinutes(dailyGoal.toLong())}을 ${formatMinutes(over)} 넘었어요"
        }
        // Wary, or exactly at the goal: say how much is left on the closest goal at this stage.
        val closest = buildList {
            if (dailyGoal != null && totalStage == stage) add(Triple("하루", dailyGoal, totalMs))
            apps.filter { appStage == stage && stageFor(it.usedMs, it.goalMinutes) == stage }
                .forEach { add(Triple(labelOf(it.packageName), it.goalMinutes, it.usedMs)) }
        }.minByOrNull { (_, goal, used) -> goal * MINUTE_MS - used } ?: return null
        val left = ((closest.second * MINUTE_MS - closest.third) / MINUTE_MS).coerceAtLeast(0L)
        return if (left == 0L) "${closest.first} 목표에 닿았어요" else "${closest.first} 목표까지 ${formatMinutes(left)} 남았어요"
    }

    /** 17 → "17분", 60 → "1시간", 90 → "1시간 30분". */
    fun formatMinutes(minutes: Long): String {
        val h = minutes / 60
        val m = minutes % 60
        return when {
            h == 0L -> "${m}분"
            m == 0L -> "${h}시간"
            else -> "${h}시간 ${m}분"
        }
    }

    /**
     * The day after a kept goal: yesterday had data and total and every app stayed at or under its goal.
     * [yesterdayTotalMs] is null when there is no data (no permission, new install): no praise then.
     */
    fun keptYesterday(yesterdayTotalMs: Long?, yesterdayPerAppMs: Map<String, Long>, goals: UsageGoals): Boolean {
        if (yesterdayTotalMs == null || yesterdayTotalMs <= 0L) return false
        val goals = goals.sanitized()
        if (goals.dailyTotalMinutes == null && goals.perAppMinutes.isEmpty()) return false
        val totalOk = goals.dailyTotalMinutes?.let { yesterdayTotalMs <= it * MINUTE_MS } ?: true
        val appsOk = goals.perAppMinutes.all { (pkg, goal) -> (yesterdayPerAppMs[pkg] ?: 0L) <= goal * MINUTE_MS }
        return totalOk && appsOk
    }
}
