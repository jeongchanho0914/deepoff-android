package pony.tothemoon.app_lock

import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.SystemClock
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import pony.tothemoon.core.datastore.AppSettingPreference
import pony.tothemoon.core.datastore.TimerPreference
import pony.tothemoon.core.model.LockType
import pony.tothemoon.core.model.TimerInfo
import pony.tothemoon.core.safety.LockSafetyDecisions
import pony.tothemoon.core.safety.LockSystemPackageResolver
import pony.tothemoon.core.safety.SystemPackageSnapshot
import pony.tothemoon.core.usage.AppUsageCalculator
import pony.tothemoon.feature.timer.service.LockAccessibilityService
import pony.tothemoon.feature.timer.service.LockController
import pony.tothemoon.feature.timer.service.ShizukuGrayscaleController
import pony.tothemoon.focusguard.R
import pony.tothemoon.focusguard.initializer.LOCK_NOTIFICATION_CHANNEL_ID
import java.util.concurrent.atomic.AtomicBoolean
import javax.inject.Inject

/**
 * 특정 앱 차단 포그라운드 서비스 (Android 14+ FOREGROUND_SERVICE_TYPE_SPECIAL_USE).
 * - UsageStatsManager로 포그라운드 앱 전환을 0.1초(100ms) 단위로 감지하여 차단 대상 앱 실행 시 즉시 차단
 * - Shizuku 완전 잠금화 ON 시 접근성·자동시간 0.1초 자동 복구 및 차단 앱 OS 강제 종료 병행
 */
@AndroidEntryPoint
class AppLockService : Service() {

    @Inject lateinit var timerPreference: TimerPreference
    @Inject lateinit var appSettingPreference: AppSettingPreference
    @Inject lateinit var lockController: LockController

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var monitorJob: Job? = null
    private var settingsCollectJob: Job? = null
    private var lastTickUptimeMs: Long = 0L
    private var lastForceStopAtMs: Long = 0L
    private var lastFallbackBringToFrontAtMs: Long = 0L
    private var lastShizukuHealAtMs: Long = 0L
    private val shizukuHealInFlight = AtomicBoolean(false)
    @Volatile
    private var resolvedSystemPackages = SystemPackageSnapshot()
    private var resolvedSystemPackagesAtMs = 0L
    @Volatile
    private var shizukuStrictLockEnabled: Boolean = false
    @Volatile
    private var currentActiveTimer: TimerInfo? = null
    private val powerManager by lazy { getSystemService(Context.POWER_SERVICE) as? android.os.PowerManager }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        settingsCollectJob = scope.launch {
            appSettingPreference.settingsFlow.collect { settings ->
                shizukuStrictLockEnabled = settings.shizukuStrictLockEnabled
            }
        }
        refreshSystemPackages()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        isRunning = true
        startForegroundNotification()
        monitorJob?.cancel()
        monitorJob = scope.launch {
            val timer = timerPreference.activeTimerFlow.first()
            if (!LockSafetyDecisions.shouldHandleAppLockTimer(timer?.lockType)) {
                currentActiveTimer = null
                stopSelf()
                return@launch
            }
            if (timer == null || !timer.isActive() || timer.blockedApps.isEmpty()) {
                currentActiveTimer = null
                if (timer != null) lockController.completeLock(timer, recordUsage = true)
                stopSelf()
                return@launch
            }
            currentActiveTimer = timer
            monitorLoop(timer)
        }
        return START_REDELIVER_INTENT
    }

    private suspend fun monitorLoop(timer: TimerInfo) {
        val blockedSet = timer.blockedApps.map { it.packageName }.toSet()
        shizukuStrictLockEnabled = runCatching {
            appSettingPreference.settingsFlow.first().shizukuStrictLockEnabled
        }.getOrDefault(shizukuStrictLockEnabled)

        if (shizukuStrictLockEnabled && powerManager?.isInteractive == true &&
            ShizukuGrayscaleController.hasShizukuPermission() && shizukuHealInFlight.compareAndSet(false, true)
        ) {
            lastShizukuHealAtMs = SystemClock.uptimeMillis()
            scope.launch(Dispatchers.IO) {
                try {
                    ShizukuGrayscaleController.enforceAutoTimeViaShizuku()
                    ShizukuGrayscaleController.ensureAccessibilityEnabledViaShizuku(this@AppLockService)
                } finally {
                    shizukuHealInFlight.set(false)
                }
            }
        }

        while (scope.isActive) {
            if (!timer.isActive()) {
                currentActiveTimer = null
                lockController.completeLock(timer, recordUsage = true)
                stopSelf()
                return
            }

            val isInteractive = powerManager?.isInteractive == true
            if (!isInteractive) {
                delay(LockSafetyDecisions.appLockPollingIntervalMs(false, shizukuReady = false, accessibilityRunning = false))
                continue
            }

            val nowUptime = SystemClock.uptimeMillis()
            lastTickUptimeMs = nowUptime

            val strictLock = shizukuStrictLockEnabled
            val shizukuReady = !strictLock || ShizukuGrayscaleController.hasShizukuPermission()
            if (strictLock && shizukuReady) {
                val needsA11yHeal = !ShizukuGrayscaleController.isAccessibilityEnabledLocally(this@AppLockService)
                val needsAutoTimeHeal = !ShizukuGrayscaleController.isAutoTimeEnabledLocally(this@AppLockService)
                if ((needsA11yHeal || needsAutoTimeHeal) &&
                    nowUptime - lastShizukuHealAtMs >= SHIZUKU_HEAL_THROTTLE_MS &&
                    shizukuHealInFlight.compareAndSet(false, true)
                ) {
                    lastShizukuHealAtMs = nowUptime
                    scope.launch(Dispatchers.IO) {
                        try {
                            if (needsA11yHeal) {
                                ShizukuGrayscaleController.ensureAccessibilityEnabledViaShizuku(this@AppLockService)
                            }
                            if (needsAutoTimeHeal) {
                                ShizukuGrayscaleController.enforceAutoTimeViaShizuku()
                            }
                        } finally {
                            shizukuHealInFlight.set(false)
                        }
                    }
                }
            }

            // LockAccessibilityService가 동작 중이면 0ms 접근성 엔진이 앱 차단을 전담한다.
            // AppLockService의 4초 UsageStats 폴링으로 MainActivity를 강제 호출하면
            // 홈 깜빡임 + 최대 40회 바운스 루프가 발생하므로, 접근성 미동작 시 폴백으로만 동작한다.
            if (!LockAccessibilityService.isRunning) {
                val topPackage = AppUsageCalculator.queryForegroundPackage(this@AppLockService, lookbackMs = 4_000L)
                val systemPackages = currentSystemPackages()
                val isAlwaysAllowed = topPackage != null &&
                    LockSafetyDecisions.isAlwaysAllowedPackage(topPackage, systemPackages)
                if (topPackage != null && topPackage in blockedSet && !isAlwaysAllowed) {
                    if (strictLock && shizukuReady &&
                        LockSafetyDecisions.shouldForceStopPackage(topPackage, systemPackages, ownPackage = packageName) &&
                        nowUptime - lastForceStopAtMs >= LockSafetyDecisions.FORCE_STOP_COOLDOWN_MS
                    ) {
                        lastForceStopAtMs = nowUptime
                        scope.launch(Dispatchers.IO) {
                            ShizukuGrayscaleController.forceStopPackageViaShizuku(this@AppLockService, topPackage)
                        }
                    }
                    if (nowUptime - lastFallbackBringToFrontAtMs >= 800L) {
                        lastFallbackBringToFrontAtMs = nowUptime
                        lockController.bringAppToFront(blockedPackage = topPackage)
                    }
                }
                delay(
                    LockSafetyDecisions.appLockPollingIntervalMs(
                        isInteractive = true,
                        shizukuReady = shizukuReady,
                        accessibilityRunning = false,
                    ),
                )
            } else {
                delay(
                    LockSafetyDecisions.appLockPollingIntervalMs(
                        isInteractive = true,
                        shizukuReady = shizukuReady,
                        accessibilityRunning = true,
                    ),
                )
            }
        }
    }

    private fun refreshSystemPackages() {
        resolvedSystemPackages = LockSystemPackageResolver.resolve(this)
        resolvedSystemPackagesAtMs = System.currentTimeMillis()
    }

    private fun currentSystemPackages(): SystemPackageSnapshot {
        if (System.currentTimeMillis() - resolvedSystemPackagesAtMs >= SYSTEM_PACKAGE_REFRESH_MS) {
            refreshSystemPackages()
        }
        return resolvedSystemPackages
    }

    private fun startForegroundNotification() {
        val notification = NotificationCompat.Builder(this, LOCK_NOTIFICATION_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_tile_lock)
            .setContentTitle("DeepOff — 앱 잠금 보호 중")
            .setContentText("선택한 앱의 실행을 차단하고 있습니다.")
            .setOngoing(true)
            .setSilent(true)
            .setOnlyAlertOnce(true)
            .build()

        val fgsType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
        } else {
            0
        }
        ServiceCompat.startForeground(this, 1002, notification, fgsType)
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        super.onTaskRemoved(rootIntent)
        val timer = currentActiveTimer
        if (timer != null && timer.isActive() && timer.lockType == LockType.APP_LOCK) {
            val restartIntent = Intent(applicationContext, AppLockService::class.java)
            runCatching {
                ContextCompat.startForegroundService(applicationContext, restartIntent)
            }
        }
    }

    override fun onDestroy() {
        isRunning = false
        currentActiveTimer = null
        settingsCollectJob?.cancel()
        monitorJob?.cancel()
        scope.cancel()
        super.onDestroy()
    }

    companion object {
        private const val SHIZUKU_HEAL_THROTTLE_MS = 3_000L
        private const val SYSTEM_PACKAGE_REFRESH_MS = 30_000L

        @Volatile
        var isRunning: Boolean = false
    }
}
