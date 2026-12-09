package pony.tothemoon.core.alarm

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import dagger.hilt.android.qualifiers.ApplicationContext
import pony.tothemoon.core.database.ReservedLockDao
import pony.tothemoon.core.database.ReservedLockEntity
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class LockScheduler @Inject constructor(
    @ApplicationContext private val context: Context,
    private val reservedLockDao: ReservedLockDao,
) {
    private val alarmManager: AlarmManager?
        get() = context.getSystemService(AlarmManager::class.java)

    suspend fun resyncAllEnabledLocks() {
        val enabled = reservedLockDao.getEnabled()
        enabled.forEach { scheduleReservedLock(it) }
    }

    fun scheduleReservedLock(lock: ReservedLockEntity) {
        // Always cancel any previous alarm/reminder intents first to prevent ghost alarms
        // when a reservation is disabled, skipped, edited, or has no remaining future triggers.
        cancelReservedLock(lock.id)
        if (!lock.isEnabled) return
        if (!lock.isPomodoro && computeDurationMillis(lock) <= 0L) return

        val nextStartMs = computeNextTriggerMillis(lock) ?: return
        scheduleExact(
            triggerAtMs = nextStartMs,
            requestCode = lock.id * 10 + 1,
            action = AlarmReceiver.ACTION_ALARM_ALERT,
            reservedLockId = lock.id,
            scheduledStartMs = nextStartMs,
        )
        if (lock.hasReminder) {
            val reminderMs = nextStartMs - 10 * 60 * 1000L
            if (reminderMs > System.currentTimeMillis()) {
                scheduleExact(
                    triggerAtMs = reminderMs,
                    requestCode = lock.id * 10 + 2,
                    action = AlarmReceiver.ACTION_REMINDER,
                    reservedLockId = lock.id,
                )
            }
        }
    }

    fun cancelReservedLock(lockId: Int) {
        val am = alarmManager ?: return
        listOf(1 to AlarmReceiver.ACTION_ALARM_ALERT, 2 to AlarmReceiver.ACTION_REMINDER).forEach { (offset, action) ->
            val intent = Intent(context, AlarmReceiver::class.java).apply {
                this.action = action
                putExtra(AlarmReceiver.EXTRA_RESERVED_LOCK_ID, lockId)
            }
            val existing = PendingIntent.getBroadcast(
                context,
                lockId * 10 + offset,
                intent,
                PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE,
            )
            if (existing != null) {
                am.cancel(existing)
                existing.cancel()
            }
        }
    }

    fun scheduleReactivate(delayMinutes: Int) {
        if (delayMinutes <= 0) return
        val triggerAt = System.currentTimeMillis() + delayMinutes * 60 * 1000L
        scheduleExact(
            triggerAtMs = triggerAt,
            requestCode = 99001,
            action = AlarmReceiver.ACTION_REACTIVATE,
            reservedLockId = -1,
        )
    }

    fun schedulePromiseWindowClose(usageId: Int, windowEndAtMs: Long) {
        val am = alarmManager ?: return
        val intent = Intent(context, PromiseWindowReceiver::class.java).apply {
            action = PromiseWindowReceiver.ACTION_CLOSE_PROMISE_WINDOW
            putExtra(PromiseWindowReceiver.EXTRA_USAGE_ID, usageId)
        }
        val pi = PendingIntent.getBroadcast(
            context,
            80000 + usageId,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        setExactSafely(am, windowEndAtMs, pi)
    }

    /**
     * 예약 잠금이 현재 진행 중인지 판정합니다 (자정을 넘기는 23:00~07:00 같은 예약 포함).
     */
    fun isCurrentlyActive(
        lock: ReservedLockEntity,
        now: LocalDateTime = LocalDateTime.now(),
    ): Boolean {
        if (!lock.isEnabled) return false
        val durationMs = computeDurationMillis(lock)
        if (durationMs <= 0L) return false

        val today = now.toLocalDate()
        val candidates = listOf(today.minusDays(1), today)
        for (candidateDate in candidates) {
            if (!isScheduledOn(lock, candidateDate)) continue
            val startDt = candidateDate.atTime(lock.startHour, lock.startMinute)
            val endDt = startDt.plusSeconds(durationMs / 1000L)
            if (!now.isBefore(startDt) && now.isBefore(endDt)) {
                return true
            }
        }
        return false
    }

    fun isEditLocked(
        lock: ReservedLockEntity,
        preventEditMinutesBefore: Int,
        now: LocalDateTime = LocalDateTime.now(),
    ): Boolean {
        if (!lock.isEditable) return true
        if (!lock.isEnabled) return false
        // 현재 진행 중인 예약(자정 넘김 포함)은 수정·비활성화·삭제 불가
        if (isCurrentlyActive(lock, now)) return true
        val nextStart = computeNextTriggerMillis(lock, now) ?: return false
        val nowMs = now.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        val diffMs = nextStart - nowMs
        return diffMs in 0L..(preventEditMinutesBefore.coerceAtLeast(0) * 60 * 1000L)
    }

    fun computeDurationMillis(lock: ReservedLockEntity): Long {
        if (lock.isPomodoro) {
            val focusMin = lock.pomoFocusMinutes.coerceIn(5, 180)
            val breakMin = lock.pomoBreakMinutes.coerceIn(1, 60)
            val rounds = lock.pomoRounds.coerceIn(1, 12)
            return (focusMin * rounds + breakMin * (rounds - 1)) * 60_000L
        }
        val startMin = lock.startHour * 60 + lock.startMinute
        val endMin = lock.endHour * 60 + lock.endMinute
        // 시작 == 종료인 경우 24시간 오작동 대신 0ms로 거부
        if (startMin == endMin) return 0L
        val diffMin = if (endMin > startMin) endMin - startMin else (24 * 60 - startMin) + endMin
        return diffMin * 60 * 1000L
    }

    /**
     * 특정 날짜(date)에 해당 예약 잠금이 예정되어 있는지 판정 (매일 / 매주 / 격주 / 특정 날짜 + 특정일 건너뛰기 반영).
     */
    fun isScheduledOn(lock: ReservedLockEntity, date: LocalDate): Boolean {
        if (!lock.isEnabled) return false
        val skippedSet = parseIsoDates(lock.skippedDate)
        if (date in skippedSet) return false

        val startDate = lock.repeatStartDate?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
        if (startDate != null && date.isBefore(startDate)) return false

        val endDate = lock.repeatEndDate?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
        if (endDate != null && date.isAfter(endDate)) return false

        val activeDays = lock.daysOfWeek
            .split(",")
            .mapNotNull { it.trim().toIntOrNull() }
            .mapNotNull { runCatching { DayOfWeek.of(it) }.getOrNull() }
            .toSet()

        return when (lock.repeatType) {
            "DAILY" -> true
            "SPECIFIC_DATES" -> date in parseIsoDates(lock.specificDates)
            "BIWEEKLY" -> {
                if (activeDays.isNotEmpty() && date.dayOfWeek !in activeDays) return false
                val anchor = lock.anchorDate.takeIf { it.isNotBlank() }
                    ?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
                    ?: LocalDate.now()
                val anchorMonday = anchor.with(DayOfWeek.MONDAY)
                val targetMonday = date.with(DayOfWeek.MONDAY)
                val weeksBetween = ChronoUnit.WEEKS.between(anchorMonday, targetMonday)
                weeksBetween >= 0 && weeksBetween % 2L == 0L
            }
            else -> activeDays.isEmpty() || date.dayOfWeek in activeDays
        }
    }

    fun computeNextTriggerMillis(lock: ReservedLockEntity, now: LocalDateTime = LocalDateTime.now()): Long? {
        for (dayOffset in 0..90) {
            val candidateDate = now.toLocalDate().plusDays(dayOffset.toLong())
            if (!isScheduledOn(lock, candidateDate)) continue
            val candidate = candidateDate.atTime(lock.startHour, lock.startMinute)
            if (candidate.isAfter(now)) {
                return candidate.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
            }
        }
        return null
    }

    private fun parseIsoDates(raw: String?): Set<LocalDate> {
        if (raw.isNullOrBlank()) return emptySet()
        return raw.split(",")
            .mapNotNull { token -> runCatching { LocalDate.parse(token.trim()) }.getOrNull() }
            .toSet()
    }

    private fun scheduleExact(
        triggerAtMs: Long,
        requestCode: Int,
        action: String,
        reservedLockId: Int,
        scheduledStartMs: Long? = null,
    ) {
        val am = alarmManager ?: return
        val pi = buildPendingIntent(requestCode, action, reservedLockId, scheduledStartMs)
        setExactSafely(am, triggerAtMs, pi)
    }

    private fun setExactSafely(am: AlarmManager, triggerAtMs: Long, pi: PendingIntent) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && !am.canScheduleExactAlarms()) {
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMs, pi)
        } else {
            am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMs, pi)
        }
    }

    private fun buildPendingIntent(
        requestCode: Int,
        action: String,
        reservedLockId: Int,
        scheduledStartMs: Long? = null,
    ): PendingIntent {
        val intent = Intent(context, AlarmReceiver::class.java).apply {
            this.action = action
            putExtra(AlarmReceiver.EXTRA_RESERVED_LOCK_ID, reservedLockId)
            // 알람이 Doze로 늦게 울려도 예약 종료 시각을 계산할 수 있게 예정 시작 시각을 싣는다.
            if (scheduledStartMs != null) putExtra(AlarmReceiver.EXTRA_SCHEDULED_START_MS, scheduledStartMs)
        }
        return PendingIntent.getBroadcast(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }
}
