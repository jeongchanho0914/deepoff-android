package pony.tothemoon.core.usage

import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/**
 * Single Source of Truth (SSOT) for Android app usage calculation across DeepOff.
 *
 * Uses [UsageStatsManager.queryEvents] as primary source (tracking ACTIVITY_RESUMED /
 * MOVE_TO_FOREGROUND and ACTIVITY_PAUSED / MOVE_TO_BACKGROUND / ACTIVITY_STOPPED) and
 * adds the live foreground session delta (`nowMs - activeStart`) so blocking thresholds
 * and UI usage displays always match 100%.
 *
 * Falls back to [UsageStatsManager.queryUsageStats] only when `queryEvents` returns empty.
 */
object AppUsageCalculator {

    fun getTodayUsageMsMap(
        context: Context,
        nowMs: Long = System.currentTimeMillis(),
    ): Map<String, Long> {
        val zone = ZoneId.systemDefault()
        val startOfToday = LocalDate.now(zone).atStartOfDay(zone).toInstant().toEpochMilli()
        return getUsageMapForRange(context, startOfToday, nowMs)
    }

    fun getTodayAppUsageMs(
        context: Context,
        packageName: String,
        nowMs: Long = System.currentTimeMillis(),
    ): Long = getTodayUsageMsMap(context, nowMs)[packageName] ?: 0L

    @Suppress("DEPRECATION")
    fun getUsageMapForRange(
        context: Context,
        startMs: Long,
        endMs: Long,
    ): Map<String, Long> {
        if (endMs <= startMs) return emptyMap()
        val usm = context.getSystemService(Context.USAGE_STATS_SERVICE) as? UsageStatsManager
            ?: return emptyMap()

        val totals = mutableMapOf<String, Long>()
        val events = runCatching { usm.queryEvents(startMs, endMs) }.getOrNull()
        if (events != null) {
            val activeStart = mutableMapOf<String, Long>()
            val ev = UsageEvents.Event()
            while (events.hasNextEvent()) {
                events.getNextEvent(ev)
                val ts = ev.timeStamp.coerceIn(startMs, endMs)
                val type = ev.eventType
                if (type == UsageEvents.Event.SCREEN_NON_INTERACTIVE ||
                    type == UsageEvents.Event.KEYGUARD_SHOWN ||
                    type == UsageEvents.Event.DEVICE_SHUTDOWN
                ) {
                    for ((openPkg, st) in activeStart) {
                        if (ts > st) {
                            totals[openPkg] = (totals[openPkg] ?: 0L) + (ts - st)
                        }
                    }
                    activeStart.clear()
                    continue
                }
                val pkg = ev.packageName ?: continue
                if (type == UsageEvents.Event.ACTIVITY_RESUMED ||
                    type == UsageEvents.Event.MOVE_TO_FOREGROUND
                ) {
                    val existing = activeStart[pkg]
                    if (existing == null) {
                        activeStart[pkg] = ts
                    } else if (ts > existing) {
                        totals[pkg] = (totals[pkg] ?: 0L) + (ts - existing)
                        activeStart[pkg] = ts
                    }
                } else if (type == UsageEvents.Event.ACTIVITY_PAUSED ||
                    type == UsageEvents.Event.MOVE_TO_BACKGROUND ||
                    type == UsageEvents.Event.ACTIVITY_STOPPED
                ) {
                    val st = activeStart.remove(pkg)
                    if (st != null && ts > st) {
                        totals[pkg] = (totals[pkg] ?: 0L) + (ts - st)
                    }
                }
            }
            // Add live active foreground session delta so UI and blocker never diverge
            for ((pkg, st) in activeStart) {
                if (endMs > st) {
                    totals[pkg] = (totals[pkg] ?: 0L) + (endMs - st)
                }
            }
        }

        if (totals.isEmpty()) {
            val stats = runCatching {
                usm.queryUsageStats(UsageStatsManager.INTERVAL_DAILY, startMs, endMs)
            }.getOrNull().orEmpty()
            for (s in stats) {
                if (s.totalTimeInForeground > 0L) {
                    totals[s.packageName] = (totals[s.packageName] ?: 0L) + s.totalTimeInForeground
                }
            }
        }

        return totals
    }

    /**
     * Returns the most recently resumed foreground package within the last [lookbackMs] milliseconds.
     */
    @Suppress("DEPRECATION")
    fun queryForegroundPackage(
        context: Context,
        lookbackMs: Long = 4_000L,
        nowMs: Long = System.currentTimeMillis(),
    ): String? {
        val usm = context.getSystemService(Context.USAGE_STATS_SERVICE) as? UsageStatsManager
            ?: return null
        val begin = (nowMs - lookbackMs).coerceAtLeast(0L)
        val events = runCatching { usm.queryEvents(begin, nowMs) }.getOrNull() ?: return null
        val ev = UsageEvents.Event()
        var lastPkg: String? = null
        while (events.hasNextEvent()) {
            events.getNextEvent(ev)
            if (ev.eventType == UsageEvents.Event.ACTIVITY_RESUMED ||
                ev.eventType == UsageEvents.Event.MOVE_TO_FOREGROUND
            ) {
                lastPkg = ev.packageName
            }
        }
        return lastPkg
    }

    /**
     * Returns a 24-element array (hours 0..23) of screen usage minutes for today.
     */
    @Suppress("DEPRECATION")
    fun getHourlyFocusMinutesToday(
        context: Context,
        nowMs: Long = System.currentTimeMillis(),
        excludePackages: Set<String> = emptySet(),
    ): IntArray {
        val resultMs = LongArray(24)
        val usm = context.getSystemService(Context.USAGE_STATS_SERVICE) as? UsageStatsManager
            ?: return IntArray(24)

        val zone = ZoneId.systemDefault()
        val startOfToday = LocalDate.now(zone).atStartOfDay(zone).toInstant().toEpochMilli()
        if (nowMs <= startOfToday) return IntArray(24)

        fun distributeSession(sessionStart: Long, sessionEnd: Long) {
            var cursor = sessionStart.coerceAtLeast(startOfToday)
            val limit = sessionEnd.coerceAtMost(nowMs)
            while (cursor < limit) {
                val zdt = Instant.ofEpochMilli(cursor).atZone(zone)
                val hour = zdt.hour.coerceIn(0, 23)
                val nextHourStart = zdt.truncatedTo(java.time.temporal.ChronoUnit.HOURS)
                    .plusHours(1)
                    .toInstant()
                    .toEpochMilli()
                val segEnd = minOf(limit, nextHourStart)
                if (segEnd > cursor) {
                    resultMs[hour] += (segEnd - cursor)
                }
                cursor = segEnd
            }
        }

        val events = runCatching { usm.queryEvents(startOfToday, nowMs) }.getOrNull()
        if (events != null) {
            val activeStart = mutableMapOf<String, Long>()
            val ev = UsageEvents.Event()
            while (events.hasNextEvent()) {
                events.getNextEvent(ev)
                val ts = ev.timeStamp.coerceIn(startOfToday, nowMs)
                val type = ev.eventType
                if (type == UsageEvents.Event.SCREEN_NON_INTERACTIVE ||
                    type == UsageEvents.Event.KEYGUARD_SHOWN ||
                    type == UsageEvents.Event.DEVICE_SHUTDOWN
                ) {
                    for ((_, st) in activeStart) {
                        if (ts > st) {
                            distributeSession(st, ts)
                        }
                    }
                    activeStart.clear()
                    continue
                }
                val pkg = ev.packageName ?: continue
                if (pkg in excludePackages) continue
                if (type == UsageEvents.Event.ACTIVITY_RESUMED ||
                    type == UsageEvents.Event.MOVE_TO_FOREGROUND
                ) {
                    val existing = activeStart[pkg]
                    if (existing == null) {
                        activeStart[pkg] = ts
                    } else if (ts > existing) {
                        distributeSession(existing, ts)
                        activeStart[pkg] = ts
                    }
                } else if (type == UsageEvents.Event.ACTIVITY_PAUSED ||
                    type == UsageEvents.Event.MOVE_TO_BACKGROUND ||
                    type == UsageEvents.Event.ACTIVITY_STOPPED
                ) {
                    val st = activeStart.remove(pkg)
                    if (st != null && ts > st) {
                        distributeSession(st, ts)
                    }
                }
            }
            for ((_, st) in activeStart) {
                if (nowMs > st) {
                    distributeSession(st, nowMs)
                }
            }
        }

        return IntArray(24) { h -> ((resultMs[h] / 60_000L).toInt()).coerceIn(0, 60) }
    }
}
