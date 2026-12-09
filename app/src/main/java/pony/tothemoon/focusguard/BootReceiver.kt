package pony.tothemoon.focusguard

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.os.UserManagerCompat
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json
import pony.tothemoon.core.alarm.LockScheduler
import pony.tothemoon.core.database.ReservedLockDao
import pony.tothemoon.core.database.ReservedLockEntity
import pony.tothemoon.core.datastore.AppSettingPreference
import pony.tothemoon.core.datastore.TimerPreference
import pony.tothemoon.core.model.AppInfo
import pony.tothemoon.core.model.LockTrigger
import pony.tothemoon.core.model.LockType
import pony.tothemoon.core.model.TimerInfo
import pony.tothemoon.feature.timer.service.LockController
import pony.tothemoon.feature.timer.service.ShizukuGrayscaleController
import pony.tothemoon.focusguard.core.time.BootSession
import java.time.LocalDateTime
import java.time.ZoneId
import javax.inject.Inject

/**
 * DirectBoot(LOCKED_BOOT_COMPLETED) 및 일반 부팅 복구 리시버.
 *
 * - 잠금 해제 전(LOCKED_BOOT_COMPLETED)에는 10초 초과 블로킹 대기(ANR 위험)를 하지 않고 즉시 반환합니다.
 *   사용자가 기기를 잠금 해제하면 시스템이 ACTION_BOOT_COMPLETED를 전달해 복구가 실행됩니다.
 * - 복구 전 반드시 [BootSession.init]을 호출하여 재부팅 후 만료된 잠금이 리셋되지 않도록 보장합니다.
 */
@AndroidEntryPoint
class BootReceiver : BroadcastReceiver() {

    @Inject lateinit var timerPreference: TimerPreference
    @Inject lateinit var appSettingPreference: AppSettingPreference
    @Inject lateinit var lockScheduler: LockScheduler
    @Inject lateinit var lockController: LockController
    @Inject lateinit var reservedLockDao: ReservedLockDao
    @Inject lateinit var json: Json

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action
        if (action !in ALLOWED_BOOT_ACTIONS) return

        BootSession.init(context)
        if (!UserManagerCompat.isUserUnlocked(context)) {
            // DirectBoot locked state: credential-encrypted DataStore/Room is unavailable.
            // Return immediately to avoid BroadcastReceiver ANR; BOOT_COMPLETED will fire on unlock.
            return
        }

        val pendingResult = goAsync()
        scope.launch {
            try {
                BootSession.init(context)
                lockScheduler.resyncAllEnabledLocks()

                val settings = appSettingPreference.settingsFlow.first()
                val termsPrefs = context.getSharedPreferences("deepoff_terms_prefs", Context.MODE_PRIVATE)
                val hadAccessibility = termsPrefs.getBoolean("accessibility_was_enabled", false)
                if (ShizukuGrayscaleController.hasShizukuPermission()) {
                    if (hadAccessibility || settings.shizukuStrictLockEnabled) {
                        ShizukuGrayscaleController.ensureAccessibilityEnabledViaShizuku(context)
                    }
                    if (settings.shizukuStrictLockEnabled) {
                        ShizukuGrayscaleController.enforceAutoTimeViaShizuku()
                    }
                }

                // 만료된 차단 설정 잠금 정리 (재부팅 후 리셋 금지)
                if (settings.blockSettingsLockedUntilMillis > 0L && !settings.isBlockSettingsLocked()) {
                    appSettingPreference.setBlockSettingsLockedUntil(0L)
                }

                // 만료된 바보폰 잠금 정리 (재부팅 후 리셋 금지)
                val dumbPhoneActive = settings.isDumbPhoneActive()
                if (settings.dumbPhoneModeEnabled && !dumbPhoneActive) {
                    appSettingPreference.setDumbPhoneMode(enabled = false)
                }

                val activeTimer = timerPreference.activeTimerFlow.first()
                if (activeTimer != null) {
                    if (activeTimer.isActive()) {
                        lockController.restoreActiveLock(activeTimer)
                    } else {
                        lockController.completeLock(activeTimer, recordUsage = true)
                    }
                } else if (dumbPhoneActive) {
                    lockController.bringAppToFront()
                }

                // 부팅 시점에 이미 진행 구간 안에 있는 예약 잠금(예: 22:59 전원 OFF -> 23:05 부팅, 23:00~07:00 예약) 즉시 복구
                activateCurrentlyActiveReservationsIfNeeded()
            } finally {
                pendingResult.finish()
            }
        }
    }

    private suspend fun activateCurrentlyActiveReservationsIfNeeded() {
        val now = LocalDateTime.now()
        val activeReservations = reservedLockDao.getEnabled()
            .filter { lockScheduler.isCurrentlyActive(it, now) }
        if (activeReservations.isEmpty()) return

        val currentTimer = timerPreference.activeTimerFlow.first()?.takeIf { it.isActive() }
        val latestSettings = appSettingPreference.settingsFlow.first()

        val activeTimerPriority = when (currentTimer?.lockType) {
            LockType.PHONE_LOCK -> PRIORITY_PHONE_LOCK
            LockType.APP_LOCK -> PRIORITY_APP_LOCK
            null -> PRIORITY_NONE
        }
        val dumbPriority = if (latestSettings.isDumbPhoneActive()) PRIORITY_DUMB_PHONE else PRIORITY_NONE
        val currentPriority = maxOf(activeTimerPriority, dumbPriority)
        val currentRemainingMs = when (currentPriority) {
            PRIORITY_PHONE_LOCK -> currentTimer?.remainingMillis() ?: 0L
            PRIORITY_DUMB_PHONE -> latestSettings.dumbPhoneRemainingMillis()
            PRIORITY_APP_LOCK -> currentTimer?.remainingMillis() ?: 0L
            else -> 0L
        }

        val best = activeReservations.mapNotNull { entity ->
            val remainingMs = computeRemainingMillisForActiveReservation(entity, now)
            if (remainingMs <= 0L) return@mapNotNull null
            val apps = if (entity.isDumbPhone || entity.isPomodoro) {
                emptyList()
            } else {
                runCatching { json.decodeFromString<List<AppInfo>>(entity.blackApps) }
                    .getOrDefault(emptyList())
            }
            val priority = when {
                entity.isDumbPhone -> PRIORITY_DUMB_PHONE
                entity.isPomodoro -> PRIORITY_PHONE_LOCK
                apps.isEmpty() -> PRIORITY_PHONE_LOCK
                else -> PRIORITY_APP_LOCK
            }
            ActiveReservationCandidate(entity, apps, priority, remainingMs)
        }.maxWithOrNull(
            compareBy<ActiveReservationCandidate> { it.priority }
                .thenBy { it.remainingMs },
        ) ?: return

        val shouldActivate = best.priority > currentPriority ||
            (best.priority == currentPriority && best.remainingMs > currentRemainingMs)
        if (!shouldActivate) return

        val entity = best.entity
        if (entity.isDumbPhone) {
            appSettingPreference.setDumbPhoneMode(
                enabled = true,
                endAtMillis = System.currentTimeMillis() + best.remainingMs,
            )
            lockController.bringAppToFront()
        } else if (entity.isPomodoro) {
            val focusMin = entity.pomoFocusMinutes.coerceIn(5, 180)
            val breakMin = entity.pomoBreakMinutes.coerceIn(1, 60)
            val rounds = entity.pomoRounds.coerceIn(1, 12)
            val effectiveDurationMs = minOf(best.remainingMs, focusMin * 60_000L)
            val timer = TimerInfo(
                hours = (effectiveDurationMs / 3_600_000L).toInt(),
                minutes = ((effectiveDurationMs % 3_600_000L) / 60_000L).toInt(),
                lockType = LockType.PHONE_LOCK,
                lockTrigger = LockTrigger.RESERVED,
                durationMs = effectiveDurationMs,
                isPomodoro = true,
                pomoFocusMinutes = focusMin,
                pomoBreakMinutes = breakMin,
                pomoTotalRounds = rounds,
                pomoCurrentRound = 1,
                pomoIsBreakPhase = false,
                startBootCount = BootSession.currentBootCount,
            )
            lockController.startLock(timer)
        } else {
            val timer = TimerInfo(
                hours = (best.remainingMs / 3_600_000L).toInt(),
                minutes = ((best.remainingMs % 3_600_000L) / 60_000L).toInt(),
                lockType = if (best.apps.isEmpty()) LockType.PHONE_LOCK else LockType.APP_LOCK,
                lockTrigger = LockTrigger.RESERVED,
                blockedApps = best.apps,
                durationMs = best.remainingMs,
                startBootCount = BootSession.currentBootCount,
            )
            lockController.startLock(timer)
        }

        if (entity.isOneTime) {
            reservedLockDao.update(entity.copy(isEnabled = false))
            lockScheduler.cancelReservedLock(entity.id)
        }
    }

    private fun computeRemainingMillisForActiveReservation(
        lock: ReservedLockEntity,
        now: LocalDateTime,
    ): Long {
        val durationMs = lockScheduler.computeDurationMillis(lock)
        if (durationMs <= 0L) return 0L
        val zone = ZoneId.systemDefault()
        val nowMs = now.atZone(zone).toInstant().toEpochMilli()
        val today = now.toLocalDate()
        for (candidateDate in listOf(today.minusDays(1), today)) {
            if (!lockScheduler.isScheduledOn(lock, candidateDate)) continue
            val startDt = candidateDate.atTime(lock.startHour, lock.startMinute)
            val endDt = startDt.plusSeconds(durationMs / 1000L)
            if (!now.isBefore(startDt) && now.isBefore(endDt)) {
                val endMs = endDt.atZone(zone).toInstant().toEpochMilli()
                return (endMs - nowMs).coerceAtLeast(0L)
            }
        }
        return 0L
    }

    private data class ActiveReservationCandidate(
        val entity: ReservedLockEntity,
        val apps: List<AppInfo>,
        val priority: Int,
        val remainingMs: Long,
    )

    companion object {
        private val ALLOWED_BOOT_ACTIONS = setOf(
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_LOCKED_BOOT_COMPLETED,
            Intent.ACTION_MY_PACKAGE_REPLACED,
            "android.intent.action.QUICKBOOT_POWERON",
            "com.htc.intent.action.QUICKBOOT_POWERON",
        )

        private const val PRIORITY_NONE = 0
        private const val PRIORITY_APP_LOCK = 1
        private const val PRIORITY_DUMB_PHONE = 2
        private const val PRIORITY_PHONE_LOCK = 3
    }
}
