package pony.tothemoon.core.alarm

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.app.NotificationManager
import android.app.PendingIntent
import android.util.Log
import android.provider.Settings
import androidx.core.app.NotificationCompat
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json
import pony.tothemoon.core.database.ReservedLockDao
import pony.tothemoon.core.datastore.AppSettingPreference
import pony.tothemoon.core.datastore.TimerPreference
import pony.tothemoon.core.model.AppInfo
import pony.tothemoon.core.model.LockTrigger
import pony.tothemoon.core.model.LockType
import pony.tothemoon.core.model.TimerInfo
import pony.tothemoon.core.safety.LockSafetyDecisions
import pony.tothemoon.core.safety.ReceiverExecutionSafety
import pony.tothemoon.core.safety.ReminderDelivery
import pony.tothemoon.feature.timer.service.LockController
import pony.tothemoon.focusguard.MainActivity
import pony.tothemoon.focusguard.R
import pony.tothemoon.focusguard.core.time.BootSession
import pony.tothemoon.focusguard.initializer.REMINDER_NOTIFICATION_CHANNEL_ID
import javax.inject.Inject

@AndroidEntryPoint
class AlarmReceiver : BroadcastReceiver() {

    @Inject lateinit var reservedLockDao: ReservedLockDao
    @Inject lateinit var lockScheduler: LockScheduler
    @Inject lateinit var lockController: LockController
    @Inject lateinit var timerPreference: TimerPreference
    @Inject lateinit var appSettingPreference: AppSettingPreference
    @Inject lateinit var json: Json

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onReceive(context: Context, intent: Intent) {
        BootSession.init(context)
        val pendingResult = goAsync()
        scope.launch {
            try {
                ReceiverExecutionSafety.runSafely(
                    onError = { error -> Log.e(TAG, "알람 리시버 처리 중 예외", error) },
                ) {
                    handleAction(context, intent)
                }
            } finally {
                pendingResult.finish()
            }
        }
    }

    private suspend fun handleAction(context: Context, intent: Intent) {
        when (intent.action) {
            ACTION_ALARM_ALERT -> {
                val lockId = intent.getIntExtra(EXTRA_RESERVED_LOCK_ID, -1)
                val entity = if (lockId != -1) reservedLockDao.getById(lockId) else null
                if (entity != null && entity.isEnabled) {
                    ReservationAlarmSafety.runWithReschedule(
                        isOneTime = entity.isOneTime,
                        action = {
                            val totalDurationMs = lockScheduler.computeDurationMillis(entity)
                            // 알람이 Doze로 늦게 울렸다면 지금부터 전체 시간이 아니라 예약 종료 시각까지만 잠근다.
                            val scheduledStartMs = intent.getLongExtra(EXTRA_SCHEDULED_START_MS, -1L)
                                .takeIf { it > 0L }
                            val nowMs = System.currentTimeMillis()
                            val remainingMs = ReservationPriority.remainingFromScheduledStart(
                                scheduledStartMs,
                                totalDurationMs,
                                nowMs,
                            )
                            if (remainingMs > 0L) {
                                val currentSettings = appSettingPreference.settingsFlow.first()
                                val existingActive = timerPreference.activeTimerFlow.first()?.takeIf { it.isActive() }
                                val activeLock = ReservationLockMapping.activeState(existingActive, currentSettings)

                                val apps = if (entity.isDumbPhone || entity.isPomodoro) {
                                    emptyList()
                                } else {
                                    runCatching { json.decodeFromString<List<AppInfo>>(entity.blackApps) }
                                        .getOrDefault(emptyList())
                                }
                                val newStrength = ReservationLockMapping.strengthOf(
                                    isDumbPhone = entity.isDumbPhone,
                                    isPomodoro = entity.isPomodoro,
                                    hasBlockedApps = apps.isNotEmpty(),
                                )

                                // 무기한 바보폰·더 강한 잠금·더 긴 잠금은 짧은 예약이 덮어쓰지 못한다.
                                val shouldActivate = ReservationPriority.shouldActivate(
                                    activeLock,
                                    newStrength,
                                    remainingMs,
                                )

                                if (shouldActivate) {
                                    if (entity.isDumbPhone) {
                                        appSettingPreference.setDumbPhoneMode(
                                            enabled = true,
                                            endAtMillis = nowMs + remainingMs,
                                        )
                                        lockController.bringAppToFront()
                                    } else {
                                        val timer = if (entity.isPomodoro) {
                                            val focusMin = entity.pomoFocusMinutes.coerceIn(5, 180)
                                            val breakMin = entity.pomoBreakMinutes.coerceIn(1, 60)
                                            val rounds = entity.pomoRounds.coerceIn(1, 12)
                                            val firstFocusMs = minOf(focusMin * 60_000L, remainingMs)
                                            TimerInfo(
                                                hours = (firstFocusMs / 3_600_000L).toInt(),
                                                minutes = ((firstFocusMs % 3_600_000L) / 60_000L).toInt(),
                                                lockType = LockType.PHONE_LOCK,
                                                lockTrigger = LockTrigger.RESERVED,
                                                durationMs = firstFocusMs,
                                                isPomodoro = true,
                                                pomoFocusMinutes = focusMin,
                                                pomoBreakMinutes = breakMin,
                                                pomoTotalRounds = rounds,
                                                pomoCurrentRound = 1,
                                                pomoIsBreakPhase = false,
                                                startBootCount = BootSession.currentBootCount,
                                            )
                                        } else {
                                            TimerInfo(
                                                hours = (remainingMs / 3_600_000L).toInt(),
                                                minutes = ((remainingMs % 3_600_000L) / 60_000L).toInt(),
                                                lockType = if (apps.isEmpty()) LockType.PHONE_LOCK else LockType.APP_LOCK,
                                                lockTrigger = LockTrigger.RESERVED,
                                                blockedApps = apps,
                                                durationMs = remainingMs,
                                                startBootCount = BootSession.currentBootCount,
                                            )
                                        }
                                        lockController.startLock(timer)
                                    }
                                }
                            }
                        },
                        disableOneTime = {
                            reservedLockDao.update(entity.copy(isEnabled = false))
                            lockScheduler.cancelReservedLock(entity.id)
                        },
                        reschedule = { lockScheduler.scheduleReservedLock(entity) },
                        onFailure = { error ->
                            Log.e(TAG, "Reserved alarm handling failed for lock ${entity.id}", error)
                        },
                    )
                }
            }

            ACTION_REMINDER -> {
                val lockId = intent.getIntExtra(EXTRA_RESERVED_LOCK_ID, -1)
                val entity = if (lockId != -1) reservedLockDao.getById(lockId) else null
                if (entity != null && entity.isEnabled && entity.hasReminder) {
                    when (LockSafetyDecisions.reminderDelivery()) {
                        ReminderDelivery.NOTIFICATION -> {
                            val openAppIntent = Intent(context, MainActivity::class.java).apply {
                                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                                putExtra(EXTRA_RESERVED_LOCK_ID, lockId)
                            }
                            val pendingIntent = PendingIntent.getActivity(
                                context,
                                lockId,
                                openAppIntent,
                                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
                            )
                            val notification = NotificationCompat.Builder(context, REMINDER_NOTIFICATION_CHANNEL_ID)
                                .setSmallIcon(R.drawable.ic_tile_lock)
                                .setContentTitle("예약 잠금이 10분 후 시작돼요")
                                .setContentText("진행 중인 작업을 마무리해 주세요.")
                                .setCategory(NotificationCompat.CATEGORY_REMINDER)
                                .setContentIntent(pendingIntent)
                                .setAutoCancel(true)
                                .setOnlyAlertOnce(true)
                                .build()
                            runCatching {
                                context.getSystemService(NotificationManager::class.java)
                                    ?.notify(REMINDER_NOTIFICATION_ID_BASE + lockId, notification)
                            }.onFailure { error ->
                                Log.w(TAG, "Could not post reminder notification for lock $lockId", error)
                            }
                        }
                    }
                }
            }

            ACTION_REACTIVATE -> {
                val active = timerPreference.activeTimerFlow.first()
                if (active != null && active.isActive()) {
                    lockController.restoreActiveLock(active)
                }
            }

            Intent.ACTION_TIME_CHANGED -> {
                val autoTime = Settings.Global.getInt(context.contentResolver, Settings.Global.AUTO_TIME, -1)
                val active = timerPreference.activeTimerFlow.first()
                if (active != null && autoTime == 0) {
                    timerPreference.recordTimeTamper(System.currentTimeMillis())
                }
                lockScheduler.resyncAllEnabledLocks()
            }

            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_MY_PACKAGE_REPLACED,
            Intent.ACTION_TIMEZONE_CHANGED,
            "android.app.action.SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED",
            -> {
                lockScheduler.resyncAllEnabledLocks()
                val settings = appSettingPreference.settingsFlow.first()
                val termsPrefs = context.getSharedPreferences("deepoff_terms_prefs", Context.MODE_PRIVATE)
                val hadAccessibility = termsPrefs.getBoolean("accessibility_was_enabled", false)
                if (pony.tothemoon.feature.timer.service.ShizukuGrayscaleController.hasShizukuPermission()) {
                    if (hadAccessibility || settings.shizukuStrictLockEnabled) {
                        pony.tothemoon.feature.timer.service.ShizukuGrayscaleController
                            .ensureAccessibilityEnabledViaShizuku(context)
                    }
                    if (settings.shizukuStrictLockEnabled) {
                        pony.tothemoon.feature.timer.service.ShizukuGrayscaleController
                            .enforceAutoTimeViaShizuku()
                    }
                }
                // 버전업(APK 업데이트) 또는 재부팅 후에도 진행 중인 잠금·뽀모도로·바보폰 세션은 절대 취소하지 않고 즉시 복원!
                val active = timerPreference.activeTimerFlow.first()
                if (active != null) {
                    if (active.isActive()) {
                        lockController.restoreActiveLock(active)
                    } else {
                        lockController.completeLock(active, recordUsage = true)
                    }
                } else if (settings.isDumbPhoneActive()) {
                    lockController.bringAppToFront()
                }
                lockController.checkpointActiveLocks()
            }
        }
    }

    companion object {
        private const val TAG = "AlarmReceiver"
        private const val REMINDER_NOTIFICATION_ID_BASE = 20_000
        const val ACTION_ALARM_ALERT = "pony.tothemoon.focusguard.ALARM_ALERT"
        const val ACTION_REMINDER = "pony.tothemoon.focusguard.REMINDER"
        const val ACTION_REACTIVATE = "pony.tothemoon.focusguard.REACTIVATE"
        const val EXTRA_RESERVED_LOCK_ID = "reservedLockId"
        const val EXTRA_SCHEDULED_START_MS = "scheduledStartMs"
    }
}

@AndroidEntryPoint
class TimeTickReceiver : BroadcastReceiver() {
    @Inject lateinit var goalStageNotifier: pony.tothemoon.feature.timer.service.GoalStageNotifier

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_TIME_TICK) return
        // 매 1분 시스템 틱 수신 — 주간 랜덤 동기부여/절제 알림 체크
        pony.tothemoon.feature.timer.service.FocusNudgeNotifier.maybeSendPeriodicNudge(context)
        // 목표 초과 단계 알림: 화면이 켜진 동안만 오는 이 틱에 얹어서, 새 깨우기 없이 단계가 오를 때만 보낸다.
        val pending = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.Default).launch {
            try {
                goalStageNotifier.evaluateAndNotify()
            } catch (_: Exception) {
                // 알림 한 번을 놓치는 편이 앱이 죽는 것보다 낫다.
            } finally {
                pending?.finish()
            }
        }
    }
}

@AndroidEntryPoint
class PromiseWindowReceiver : BroadcastReceiver() {
    @Inject lateinit var lockController: LockController

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != ACTION_CLOSE_PROMISE_WINDOW) return
        lockController.bringAppToFront("약속 사용 시간이 종료되었습니다.")
    }

    companion object {
        const val ACTION_CLOSE_PROMISE_WINDOW = "CLOSE_PROMISE_WINDOW"
        const val EXTRA_USAGE_ID = "usage_id"
    }
}
