package pony.tothemoon.core.usage

import java.time.LocalDate
import java.time.ZoneId

/** Platform side of usage reading. The Android implementation lives in [UsageRepository]. */
interface UsageSource {
    fun hasAccess(): Boolean
    fun events(startMs: Long, endMs: Long): List<UsageEventRecord>
    /** `ApplicationInfo.category`, or null when unknown. */
    fun systemCategoryOf(packageName: String): Int?
    fun labelOf(packageName: String): String
}

/** Everything the UI needs about today's use. Computed on the device and never uploaded. */
data class UsageSnapshot(
    val dayKey: LocalDate?,
    val accessGranted: Boolean,
    val computedAtMs: Long,
    val totalMs: Long,
    /** 24 local-hour buckets in whole minutes. */
    val hourlyMinutes: List<Int>,
    /** Yesterday from midnight to this same time of day. */
    val yesterdaySameTimeMs: Long,
    val perAppMs: Map<String, Long>,
    val perCategoryMs: Map<UsageCategory, Long>,
    val appLabels: Map<String, String>,
    /** Whole yesterday, for the next-day praise. Null when there is no data. */
    val yesterdayTotalMs: Long?,
    val yesterdayPerAppMs: Map<String, Long>,
) {
    val totalMinutes: Long get() = totalMs / MINUTE_MS
    fun appMinutes(packageName: String): Long = (perAppMs[packageName] ?: 0L) / MINUTE_MS

    companion object {
        fun empty(accessGranted: Boolean, nowMs: Long = 0L, dayKey: LocalDate? = null) = UsageSnapshot(
            dayKey = dayKey,
            accessGranted = accessGranted,
            computedAtMs = nowMs,
            totalMs = 0L,
            hourlyMinutes = List(24) { 0 },
            yesterdaySameTimeMs = 0L,
            perAppMs = emptyMap(),
            perCategoryMs = UsageCategory.entries.associateWith { 0L },
            appLabels = emptyMap(),
            yesterdayTotalMs = null,
            yesterdayPerAppMs = emptyMap(),
        )
    }
}

/**
 * Computes a [UsageSnapshot] and keeps it for at most [minRefreshMs]. Without usage access nothing is
 * queried. A new local day, a clock that went backwards or `force = true` always recompute.
 */
class UsageSnapshotCache(
    private val source: UsageSource,
    private val clock: () -> Long,
    private val zone: () -> ZoneId,
    private val ownPackage: String,
    private val minRefreshMs: Long = DEFAULT_MIN_REFRESH_MS,
) {
    private var cached: UsageSnapshot? = null

    @Synchronized
    fun get(force: Boolean = false): UsageSnapshot {
        val now = clock()
        val zoneId = zone()
        val today = DayBoundary.dayKey(now, zoneId)
        if (!source.hasAccess()) {
            cached = null
            return UsageSnapshot.empty(accessGranted = false, nowMs = now, dayKey = today)
        }
        cached?.let { c ->
            val fresh = now >= c.computedAtMs && now - c.computedAtMs < minRefreshMs && c.dayKey == today
            if (!force && fresh) return c
        }
        return compute(now, zoneId, today).also { cached = it }
    }

    private fun compute(now: Long, zone: ZoneId, today: LocalDate): UsageSnapshot {
        val dayStart = DayBoundary.startOfDayMs(today, zone)
        val excluded = setOf(ownPackage)
        val todayAgg = UsageAggregator.aggregate(
            source.events(dayStart - UsageAggregator.SEED_LOOKBACK_MS, now), dayStart, now, zone, excluded,
        )

        val (yStart, yEndSame) = DayBoundary.yesterdaySameTime(now, zone)
        val yEvents = source.events(yStart - UsageAggregator.SEED_LOOKBACK_MS, dayStart)
        val yFull = UsageAggregator.aggregate(yEvents, yStart, dayStart, zone, excluded)
        val ySame = UsageAggregator.aggregate(yEvents, yStart, yEndSame, zone, excluded)

        val categories = UsageCategories.sumByCategory(todayAgg.perAppMs) {
            UsageCategories.classify(it, source.systemCategoryOf(it))
        }
        return UsageSnapshot(
            dayKey = today,
            accessGranted = true,
            computedAtMs = now,
            totalMs = todayAgg.totalMs,
            hourlyMinutes = todayAgg.hourlyMinutes,
            yesterdaySameTimeMs = ySame.totalMs,
            perAppMs = todayAgg.perAppMs,
            perCategoryMs = categories,
            appLabels = (todayAgg.perAppMs.keys + yFull.perAppMs.keys).associateWith { source.labelOf(it) },
            yesterdayTotalMs = yFull.totalMs.takeIf { it > 0L },
            yesterdayPerAppMs = yFull.perAppMs,
        )
    }

    companion object {
        const val DEFAULT_MIN_REFRESH_MS = 60_000L
    }
}
