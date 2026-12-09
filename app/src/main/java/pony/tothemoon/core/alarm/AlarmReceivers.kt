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
                when (intent.action) {
                    ACTION_ALARM_ALERT -> {
                        val lockId = intent.getIntExtra(EXTRA_RESERVED_LOCK_ID, -1)
                        val entity = if (lockId != -1) reservedLockDao.getById(lockId) else null
                        if (entity != null && entity.isEnabled) {
                            ReservationAlarmSafety.runWithReschedule(
                                isOneTime = entity.isOneTime,
                                action = {
                                    val totalDurationMs = lockScheduler.computeDurationMillis(entity)
                                    if (totalDurationMs > 0L) {
                                        val currentSettings = appSettingPreference.settingsFlow.first()
                                        val existingActive = timerPreference.activeTimerFlow.first()?.takeIf { it.isActive() }

                                        val activeTimerPriority = when (existingActive?.lockType) {
                                            LockType.PHONE_LOCK -> PRIORITY_PHONE_LOCK
                                            LockType.APP_LOCK -> PRIORITY_APP_LOCK
                                            null -> PRIORITY_NONE
                                        }
                                        val dumbPhonePriority = if (currentSettings.isDumbPhoneActive()) {
                                            PRIORITY_DUMB_PHONE
                                        } else {
                                            PRIORITY_NONE
                                        }
                                        val currentPriority = maxOf(activeTimerPriority, dumbPhonePriority)
                                        val currentRemainingMs = when (currentPriority) {
                                            PRIORITY_PHONE_LOCK -> existingActive?.remainingMillis() ?: 0L
                                            PRIORITY_DUMB_PHONE -> currentSettings.dumbPhoneRemainingMillis()
                                            PRIORITY_APP_LOCK -> existingActive?.remainingMillis() ?: 0L
                                            else -> 0L
                                        }

                                        val apps = if (entity.isDumbPhone || entity.isPomodoro) {
                                            emptyList()
                                        } else {
                                            runCatching { json.decodeFromString<List<AppInfo>>(entity.blackApps) }
                                                .getOrDefault(emptyList())
                                        }
                                        val newPriority = when {
                                            entity.isDumbPhone -> PRIORITY_DUMB_PHONE
                                            entity.isPomodoro -> PRIORITY_PHONE_LOCK
                                            apps.isEmpty() -> PRIORITY_PHONE_LOCK
                                            else -> PRIORITY_APP_LOCK
                                        }

                                        // 강도 우선순위(PHONE_LOCK > DUMB_PHONE > APP_LOCK):
                                        // 더 강한 잠금이거나, 같은 강도에서 남은 시간이 더 길 때만 덮어씀 (다운그레이드 절대 금지)
                                        val shouldActivate = newPriority > currentPriority ||
                                            (newPriority == currentPriority && totalDurationMs > currentRemainingMs)

                                        if (shouldActivate) {
                                            if (entity.isDumbPhone) {
                                                appSettingPreference.setDumbPhoneMode(
                                                    enabled = true,
                                                    endAtMillis = System.currentTimeMillis() + totalDurationMs,
                                                )
                                                lockController.bringAppToFront()
                                            } else {
                                                val timer = if (entity.isPomodoro) {
                                                    val focusMin = entity.pomoFocusMinutes.coerceIn(5, 180)
                                                    val breakMin = entity.pomoBreakMinutes.coerceIn(1, 60)
                                                    val rounds = entity.pomoRounds.coerceIn(1, 12)
                                                    TimerInfo(
                                                        hours = focusMin / 60,
                                                        minutes = focusMin % 60,
                                                        lockType = LockType.PHONE_LOCK,
                                                        lockTrigger = LockTrigger.RESERVED,
                                                        durationMs = focusMin * 60_000L,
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
                                                        hours = (totalDurationMs / 3_600_000L).toInt(),
                                                        minutes = ((totalDurationMs % 3_600_000L) / 60_000L).toInt(),
                                                        lockType = if (apps.isEmpty()) LockType.PHONE_LOCK else LockType.APP_LOCK,
                                                        lockTrigger = LockTrigger.RESERVED,
                                                        blockedApps = apps,
                                                        durationMs = totalDurationMs,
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
                    }
                }
            } finally {
                pendingResult.finish()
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

        private const val PRIORITY_NONE = 0
        private const val PRIORITY_APP_LOCK = 1
        private const val PRIORITY_DUMB_PHONE = 2
        private const val PRIORITY_PHONE_LOCK = 3
    }
}

class TimeTickReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_TIME_TICK) return
        // 매 1분 시스템 틱 수신 — 주간 랜덤 동기부여/절제 알림 체크
        pony.tothemoon.feature.timer.service.FocusNudgeNotifier.maybeSendPeriodicNudge(context)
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
