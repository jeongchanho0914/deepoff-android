package pony.tothemoon.feature.timer.service

import android.content.Context
import android.content.Intent
import android.os.PowerManager
import android.provider.Settings
import androidx.core.content.ContextCompat
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.first
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import pony.tothemoon.app_lock.AppLockService
import pony.tothemoon.core.alarm.LockScheduler
import pony.tothemoon.core.database.LockUsageDao
import pony.tothemoon.core.database.LockUsageEntity
import pony.tothemoon.core.datastore.AppSettingPreference
import pony.tothemoon.core.datastore.TimerPreference
import pony.tothemoon.core.model.LockType
import pony.tothemoon.core.model.TimerInfo
import pony.tothemoon.core.safety.EmergencyUnlockPolicy
import pony.tothemoon.core.safety.FriendUnlockDecision
import pony.tothemoon.core.safety.FriendUnlockPolicy
import pony.tothemoon.core.safety.UnlockRequest
import pony.tothemoon.focusguard.social.FriendUnlockLocalStore
import pony.tothemoon.core.safety.EmergencyUnlockState
import pony.tothemoon.focusguard.core.time.BootSession
import pony.tothemoon.core.safety.ForegroundServiceStartSafety
import pony.tothemoon.core.safety.LockSafetyDecisions
import pony.tothemoon.focusguard.MainActivity
import pony.tothemoon.focusguard.widget.DeepOffWidgetProvider
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class LockController @Inject constructor(
    @ApplicationContext private val context: Context,
    private val timerPreference: TimerPreference,
    private val appSettingPreference: AppSettingPreference,
    private val lockUsageDao: LockUsageDao,
    private val lockScheduler: LockScheduler,
    private val json: Json,
    private val friendUnlockStore: FriendUnlockLocalStore,
) {
    suspend fun startLock(timerInfo: TimerInfo) {
        if (!timerInfo.isActive()) return
        if (timerInfo.lockType == LockType.PHONE_LOCK &&
            !LockSafetyDecisions.shouldPersistPhoneLock(Settings.canDrawOverlays(context))
        ) return
        timerPreference.saveActiveTimer(timerInfo)
        when (timerInfo.lockType) {
            LockType.PHONE_LOCK -> {
                context.stopService(Intent(context, AppLockService::class.java))
                val started = ForegroundServiceStartSafety.startSafely {
                    ContextCompat.startForegroundService(
                        context,
                        Intent(context, LockScreenService::class.java),
                    )
                }
                if (!started) android.util.Log.w(TAG, "Lock screen foreground service start was rejected")
            }
            LockType.APP_LOCK -> {
                context.stopService(Intent(context, LockScreenService::class.java))
                val started = ForegroundServiceStartSafety.startSafely {
                    ContextCompat.startForegroundService(
                    context,
                    Intent(context, AppLockService::class.java),
                    )
                }
                if (!started) android.util.Log.w(TAG, "App lock foreground service start was rejected")
            }
        }
        DeepOffWidgetProvider.updateAllWidgets(context)
    }

    suspend fun restoreActiveLock(timerInfo: TimerInfo) {
        if (!timerInfo.isActive()) {
            completeLock(timerInfo, recordUsage = true)
            return
        }
        // 재부팅 직후 첫 복원에서 새 부팅 기준으로 다시 고정해, 이후 시계 변경이 잠금을 끝내지 못하게 한다.
        startLock(timerPreference.checkpointActiveTimer() ?: timerInfo)
    }

    /**
     * 진행 중인 모든 잠금(폰/앱 잠금, 바보폰, 차단 설정 잠금, 비상 해제 대기)의 남은 시간을
     * 단조 시계 기준으로 저장한다. 재부팅 후에는 이 값에서 실제 경과 시간만 뺀다.
     */
    suspend fun checkpointActiveLocks() {
        timerPreference.checkpointActiveTimer()
        appSettingPreference.checkpointProtectionLocks()
    }

    /** 비상 해제 대기를 시작한다. 이미 대기 중이면 처음 마감 시각을 그대로 유지한다. */
    suspend fun beginEmergencyWait(): TimerInfo? = timerPreference.updateEmergencyWait { existing ->
        EmergencyUnlockPolicy.begin(
            existing,
            System.currentTimeMillis(),
            android.os.SystemClock.elapsedRealtime(),
            BootSession.currentBootCount,
        )
    }

    suspend fun cancelEmergencyWait(): TimerInfo? =
        timerPreference.updateEmergencyWait { EmergencyUnlockPolicy.cancel() }

    /**
     * 대기가 끝난 비상 해제를 완료한다. 대기가 끝나기 전에는 아무것도 해제하지 않고 false를 돌려준다.
     * 해제한 세션은 일찍 끝난 기록(깨진 세션)으로 남는다.
     */
    suspend fun completeEmergencyUnlock(): Boolean {
        val timer = timerPreference.activeTimerFlow.first() ?: return false
        val state = EmergencyUnlockPolicy.stateOf(
            timer.emergencyWait,
            System.currentTimeMillis(),
            android.os.SystemClock.elapsedRealtime(),
            BootSession.currentBootCount,
        )
        if (state != EmergencyUnlockState.Ready) return false
        completeLock(timer, recordUsage = true, endedEarly = true)
        return true
    }

    /**
     * 친구 승인 해제: 이 잠금 세션을 위해 보낸, 승인된 요청 하나로만 지금 잠금을 끝낸다.
     * 세션·상태·만료·사용 여부는 [FriendUnlockPolicy.decide]가 판단하고, 쓴 요청은 해제 전에 저장해 재사용을 막는다.
     * 비상 해제와 같이 일찍 끝난 기록(깨진 세션)으로 남는다. 통화·알람 허용 로직은 건드리지 않는다.
     */
    suspend fun completeFriendApprovedUnlock(request: UnlockRequest, myUid: String): Boolean {
        val timer = timerPreference.activeTimerFlow.first() ?: return false
        val decision = FriendUnlockPolicy.decide(
            request = request,
            myUid = myUid,
            currentLockSessionId = FriendUnlockPolicy.lockSessionId(timer.startWallTimeMs),
            consumedIds = friendUnlockStore.consumedIds(),
        )
        if (decision != FriendUnlockDecision.Unlock) return false
        friendUnlockStore.markConsumed(request.id)
        friendUnlockStore.clearPending()
        completeLock(timer, recordUsage = true, endedEarly = true)
        return true
    }

    /**
     * 앱 잠금 도중 전체 폰 잠금으로 상향 전환 (역전환 불가).
     */
    suspend fun upgradeToPhoneLock() {
        val current = timerPreference.activeTimerFlow.first() ?: return
        if (current.lockType == LockType.PHONE_LOCK) return
        val upgraded = current.copy(lockType = LockType.PHONE_LOCK)
        startLock(upgraded)
    }

    /**
     * 타이머 완료 시 기록을 저장하고 활성 타이머를 해제하되,
     * 수고했어요 응원 화면을 보여주기 위해 LockScreenService 오버레이는 사용자가 '확인'을 누를 때까지 유지합니다.
     */
    suspend fun finishTimerKeepingOverlay(timerInfo: TimerInfo) {
        timerPreference.saveActiveTimer(null)
        context.stopService(Intent(context, AppLockService::class.java))
        lockUsageDao.insert(
            LockUsageEntity(
                startAt = timerInfo.startWallTimeMs,
                endAt = System.currentTimeMillis(),
                blackApps = json.encodeToString(timerInfo.blockedApps),
                lockTrigger = timerInfo.lockTrigger.name,
            ),
        )
        DeepOffWidgetProvider.updateAllWidgets(context)
    }

    suspend fun completeLock(
        timerInfo: TimerInfo? = null,
        recordUsage: Boolean = true,
        endedEarly: Boolean = false,
    ) {
        val target = timerInfo ?: timerPreference.activeTimerFlow.first()
        timerPreference.saveActiveTimer(null)
        context.stopService(Intent(context, LockScreenService::class.java))
        context.stopService(Intent(context, AppLockService::class.java))
        if (recordUsage && target != null) {
            lockUsageDao.insert(
                LockUsageEntity(
                    startAt = target.startWallTimeMs,
                    endAt = System.currentTimeMillis(),
                    blackApps = json.encodeToString(target.blockedApps),
                    lockTrigger = target.lockTrigger.name,
                    endedEarly = endedEarly,
                ),
            )
        }
        DeepOffWidgetProvider.updateAllWidgets(context)
    }

    /**
     * 긴급 해제: 미션 통과 시 일시 해제 후 설정된 lockAgainMinutes가 지나면 자동 재잠금 예약.
     */
    suspend fun emergencyDismiss() {
        val settings = appSettingPreference.settingsFlow.first()
        context.stopService(Intent(context, LockScreenService::class.java))
        context.stopService(Intent(context, AppLockService::class.java))
        if (settings.lockAgainMinutes > 0) {
            lockScheduler.scheduleReactivate(settings.lockAgainMinutes)
        } else {
            timerPreference.saveActiveTimer(null)
        }
        DeepOffWidgetProvider.updateAllWidgets(context)
    }

    /**
     * 원격 복구 해제: 지정된 보호 대상("all", "phone_lock", "app_lock", "dumb_phone", "block_lock" 등)을 해제하고
     * 실행 중인 잠금 서비스와 허용 앱 세션 상태를 정리한 뒤 위젯을 갱신한다.
     */
    suspend fun remoteRecoveryUnlock(targets: Set<String> = setOf("all")) {
        appSettingPreference.clearProtectionLocksForRemoteRecovery(targets)
        val unlockAll = "all" in targets
        val unlockPhoneLock = unlockAll || "phone_lock" in targets
        val unlockAppLock = unlockAll || "app_lock" in targets

        val activeTimer = timerPreference.activeTimerFlow.first()
        if (unlockAll ||
            (unlockPhoneLock && activeTimer?.lockType == LockType.PHONE_LOCK) ||
            (unlockAppLock && activeTimer?.lockType == LockType.APP_LOCK)
        ) {
            timerPreference.saveActiveTimer(null)
        }

        if (unlockPhoneLock) {
            context.stopService(Intent(context, LockScreenService::class.java))
            AllowedAppSessionTracker.reset()
        }
        if (unlockAppLock) {
            context.stopService(Intent(context, AppLockService::class.java))
        }
        DeepOffWidgetProvider.updateAllWidgets(context)
    }

    fun bringAppToFront(reasonMessage: String? = null) {
        val isInteractive = runCatching {
            (context.getSystemService(Context.POWER_SERVICE) as? PowerManager)?.isInteractive == true
        }.getOrDefault(false)
        if (!LockSafetyDecisions.shouldBringAppToFront(isInteractive)) return
        val intent = Intent(context, MainActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_REORDER_TO_FRONT or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            if (reasonMessage != null) {
                putExtra(EXTRA_BLOCK_REASON, reasonMessage)
            }
        }
        runCatching { context.startActivity(intent) }
    }

    companion object {
        private const val TAG = "LockController"
        const val EXTRA_BLOCK_REASON = "extra_block_reason"
    }
}
