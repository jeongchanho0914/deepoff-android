package pony.tothemoon.feature.timer.service

import android.accessibilityservice.AccessibilityService
import android.app.KeyguardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Rect
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.view.accessibility.AccessibilityWindowInfo
import androidx.core.content.ContextCompat
import java.net.URLDecoder
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import pony.tothemoon.core.database.PromiseAppEntity
import pony.tothemoon.core.database.PromiseContractEntity
import pony.tothemoon.core.database.PromiseDao
import pony.tothemoon.core.datastore.AppSettingPreference
import pony.tothemoon.core.datastore.AppSettingsSnapshot
import pony.tothemoon.core.datastore.TimerPreference
import pony.tothemoon.core.datastore.WebsiteBlockStore
import pony.tothemoon.core.model.LockType
import pony.tothemoon.core.model.ShortFormPlatform
import pony.tothemoon.core.model.TimerInfo
import pony.tothemoon.core.safety.LockSafetyDecisions
import pony.tothemoon.core.safety.LockStabilitySafety
import pony.tothemoon.core.safety.LockSystemPackageResolver
import pony.tothemoon.core.safety.SystemPackageSnapshot
import pony.tothemoon.core.usage.AppUsageCalculator
import javax.inject.Inject

/**
 * 고성능 접근성 통합 엔진:
 * - 상태바·알림창·폰잠금·바보폰 이탈: 0ms 즉시 차단
 * - 크롬 시크릿 탭 / 삼성 인터넷 비밀 모드 차단: 그 자리 Liquid Glass 플로팅 팝업 + 뒤로가기
 * - 특정 사이트 / 특정 입력어 차단: 그 자리 Liquid Glass 플로팅 팝업 + 뒤로가기 (앱으로 이동 안 함!)
 * - 특정 행동 차단: 조용히 뒤로가기만 수행
 */
@AndroidEntryPoint
class LockAccessibilityService : AccessibilityService() {

    @Inject lateinit var timerPreference: TimerPreference
    @Inject lateinit var appSettingPreference: AppSettingPreference
    @Inject lateinit var promiseDao: PromiseDao
    @Inject lateinit var lockController: LockController
    @Inject lateinit var websiteBlockStore: WebsiteBlockStore

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val powerManager by lazy { getSystemService(Context.POWER_SERVICE) as? PowerManager }

    @Volatile
    private var resolvedSystemPackages = SystemPackageSnapshot()
    private var resolvedSystemPackagesAtMs = 0L

    @Volatile
    private var snapshot = GuardSnapshot()
    private var lastContentScanAt = 0L
    private var lastSettingsScanAt = 0L
    private var lastStoreScanAt = 0L
    private var lastShortFormBlockAt = 0L
    private var lastBetaBlockAt = 0L
    private var lastWebBlockAt = 0L
    private var lastWebBlockOverlayAt = 0L
    private var lastBlockedWebDomain: String? = null
    private var lastBlockedWebDomainAt: Long = 0L
    private var cachedBrowserPackages: Set<String> = emptySet()
    private var cachedBrowserPackagesAt: Long = 0L
    private var lastIndividualLockBlockAt = 0L
    private var lastIndividualLockOverlayAt = 0L
    private var lastAppLockBlockAt = 0L
    private var lastAppLockOverlayAt = 0L
    private var lastRecordedUrlPath: String? = null
    private var lastRecordedUrlAtMs: Long = 0L
    private var lastDumbPhoneRedirectAt = 0L
    private var lastAppLimitBlockAt = 0L
    private var lastAppLimitToastAt = 0L
    private var lastSecurityOverlayAt = 0L
    private val lastForceStopAt = java.util.concurrent.ConcurrentHashMap<String, Long>()
    private val forceStopInFlight = java.util.concurrent.ConcurrentHashMap.newKeySet<String>()
    private var cachedTodayUsageAt = 0L
    private var cachedTodayUsageMillis: Map<String, Long> = emptyMap()
    private var lastTrackedNudgePkg: String? = null
    private var continuousNudgeStartMs: Long = 0L
    private var shadeDismissJob: Job? = null
    private var grayscaleRestoreJob: Job? = null
    private var grayscaleWatchJob: Job? = null
    @Volatile
    private var lastForegroundAppPkg: String? = null
    @Volatile
    private var lastForegroundCls: String = ""
    @Volatile
    private var desiredGrayscaleActive: Boolean = false
    @Volatile
    private var lastFullScreenGrayscaleEnabled: Boolean = false
    @Volatile
    private var lastPowerMenuSeenAtMs: Long = 0L
    private val screenOffReceiver = object : android.content.BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: android.content.Intent?) {
            when (intent?.action) {
                android.content.Intent.ACTION_SCREEN_OFF -> {
                    saveLockCheckpoints()
                    shadeDismissJob?.cancel()
                    grayscaleRestoreJob?.cancel()
                    grayscaleWatchJob?.cancel()
                    if (!snapshot.settings.fullScreenGrayscaleEnabled) {
                        ShizukuGrayscaleController.restoreColor(this@LockAccessibilityService)
                    }
                    LowStimulusOverlay.hide(this@LockAccessibilityService)
                }
                android.content.Intent.ACTION_SCREEN_ON -> {
                    refreshSystemPackages()
                    val curSnap = snapshot
                    if (curSnap.settings.fullScreenGrayscaleEnabled) {
                        scope.launch(Dispatchers.IO) {
                            ShizukuGrayscaleController.ensureGrayscaleApplied(this@LockAccessibilityService)
                        }
                        startGrayscaleWatchdog()
                    } else if (curSnap.settings.snsLowStimulusEnabled &&
                        lastForegroundAppPkg != null &&
                        lastForegroundAppPkg in curSnap.settings.snsLowStimulusApps
                    ) {
                        desiredGrayscaleActive = true
                        scope.launch(Dispatchers.IO) {
                            if (desiredGrayscaleActive) {
                                ShizukuGrayscaleController.applyMode(
                                    this@LockAccessibilityService,
                                    curSnap.settings.snsLowStimulusLevel,
                                )
                            }
                        }
                        startGrayscaleWatchdog()
                    }
                }
                android.content.Intent.ACTION_TIME_TICK -> {
                    val cur = snapshot
                    val phoneLocked = cur.activeTimer != null &&
                        cur.activeTimer.isActive() &&
                        cur.activeTimer.lockType == LockType.PHONE_LOCK &&
                        !(cur.activeTimer.isPomodoro && cur.activeTimer.pomoIsBreakPhase)
                    FocusNudgeNotifier.isDumbPhoneOrPhoneLockActive =
                        phoneLocked || cur.settings.isDumbPhoneActive()
                    FocusNudgeNotifier.maybeSendPeriodicNudge(this@LockAccessibilityService)
                    saveLockCheckpoints()
                }
                android.content.Intent.ACTION_SHUTDOWN -> saveLockCheckpoints()
            }
        }
    }

    /** 남은 잠금 시간을 단조 시계 기준으로 저장한다 (화면 꺼짐·종료·1분마다). 재부팅 계산의 기준이 된다. */
    private fun saveLockCheckpoints() {
        scope.launch(Dispatchers.IO) {
            runCatching { lockController.checkpointActiveLocks() }
        }
    }

    data class GuardSnapshot(
        val activeTimer: TimerInfo? = null,
        val settings: AppSettingsSnapshot = AppSettingsSnapshot(),
        val promiseContracts: List<PromiseContractEntity> = emptyList(),
        val promiseAppsByContract: Map<Int, List<PromiseAppEntity>> = emptyMap(),
    )

    override fun onCreate() {
        super.onCreate()
        isRunning = true
        refreshSystemPackages()
        runCatching {
            androidx.core.content.ContextCompat.registerReceiver(
                this,
                screenOffReceiver,
                android.content.IntentFilter().apply {
                    addAction(android.content.Intent.ACTION_SCREEN_OFF)
                    addAction(android.content.Intent.ACTION_SCREEN_ON)
                    addAction(android.content.Intent.ACTION_TIME_TICK)
                    addAction(android.content.Intent.ACTION_SHUTDOWN)
                },
                androidx.core.content.ContextCompat.RECEIVER_EXPORTED,
            )
        }
        scope.launch {
            while (true) {
                try {
                    combine(
                        timerPreference.activeTimerFlow,
                        appSettingPreference.settingsFlow,
                        promiseDao.observeContracts(),
                        promiseDao.observeAllPromiseApps(),
                    ) { timer, settings, contracts, promiseApps ->
                        GuardSnapshot(
                            activeTimer = timer?.takeIf { it.isActive() },
                            settings = settings,
                            promiseContracts = contracts,
                            promiseAppsByContract = promiseApps.groupBy { it.contractId },
                        )
                    }.collect { newSnap ->
                        snapshot = newSnap
                        val phoneLocked = newSnap.activeTimer != null &&
                            newSnap.activeTimer.isActive() &&
                            newSnap.activeTimer.lockType == LockType.PHONE_LOCK &&
                            !(newSnap.activeTimer.isPomodoro && newSnap.activeTimer.pomoIsBreakPhase)
                        FocusNudgeNotifier.isDumbPhoneOrPhoneLockActive =
                            phoneLocked || newSnap.settings.isDumbPhoneActive()
                        val fullGray = newSnap.settings.fullScreenGrayscaleEnabled
                        if (fullGray != lastFullScreenGrayscaleEnabled) {
                            lastFullScreenGrayscaleEnabled = fullGray
                            scope.launch(Dispatchers.IO) {
                                ShizukuGrayscaleController.setFullScreenGrayscaleMode(
                                    this@LockAccessibilityService,
                                    fullGray,
                                )
                            }
                        } else if (fullGray) {
                            scope.launch(Dispatchers.IO) {
                                ShizukuGrayscaleController.ensureGrayscaleApplied(this@LockAccessibilityService)
                            }
                        }
                        syncLowStimulusOverlay(lastForegroundAppPkg, lastForegroundCls, newSnap)
                    }
                } catch (e: kotlinx.coroutines.CancellationException) {
                    throw e
                } catch (_: Throwable) {
                    delay(500L)
                }
            }
        }
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        isRunning = true
        refreshSystemPackages()
        scope.launch {
            runCatching {
                val activeTimer = timerPreference.activeTimerFlow.first()?.takeIf { it.isActive() }
                val isPhoneLock = activeTimer != null &&
                    activeTimer.lockType == LockType.PHONE_LOCK &&
                    !(activeTimer.isPomodoro && activeTimer.pomoIsBreakPhase)
                if (isPhoneLock) {
                    if (LockScreenService.isLockOverlayActive) {
                        LockScreenService.requestRestoreOverlay(this@LockAccessibilityService)
                    } else {
                        runCatching {
                            ContextCompat.startForegroundService(
                                this@LockAccessibilityService,
                                Intent(this@LockAccessibilityService, LockScreenService::class.java),
                            )
                        }
                    }
                }
            }
        }
    }

    private val keyguardManager by lazy { getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager }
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

    private fun isDialerOrInputPackage(packageName: String, packages: SystemPackageSnapshot): Boolean =
        LockSafetyDecisions.isCallUiPackage(packageName, packages) ||
            LockSafetyDecisions.isInputMethodPackage(packageName, packages)

    private data class VisibleNodeMetadata(
        val classNames: MutableList<String> = mutableListOf(),
        val viewIds: MutableList<String> = mutableListOf(),
        val texts: MutableList<String> = mutableListOf(),
    )

    private fun collectVisibleNodeMetadata(root: AccessibilityNodeInfo?): VisibleNodeMetadata {
        val metadata = VisibleNodeMetadata()
        if (root == null || !root.isVisibleToUser) return metadata
        val pending = ArrayDeque<AccessibilityNodeInfo>()
        pending.add(root)
        var visited = 0
        while (pending.isNotEmpty() && visited < MAX_VISIBLE_NODE_SCAN) {
            val node = pending.removeFirst()
            visited++
            if (!node.isVisibleToUser) continue
            node.className?.toString()?.let(metadata.classNames::add)
            node.viewIdResourceName?.takeIf { it.isNotBlank() }?.let(metadata.viewIds::add)
            node.text?.toString()?.trim()?.takeIf { it.isNotEmpty() }?.let(metadata.texts::add)
            node.contentDescription?.toString()?.trim()?.takeIf { it.isNotEmpty() }?.let(metadata.texts::add)
            for (index in 0 until node.childCount) {
                node.getChild(index)?.let(pending::addLast)
            }
        }
        return metadata
    }

    private fun isKeyguardBouncerOrBiometricEvent(event: AccessibilityEvent, pkg: String): Boolean {
        if (isPowerMenuEvent(event, pkg)) return false
        val metadata = collectVisibleNodeMetadata(runCatching { rootInActiveWindow }.getOrNull())
        runCatching { event.source }
            .getOrNull()
            ?.takeIf { it.isVisibleToUser }
            ?.let { source ->
                source.className?.toString()?.let(metadata.classNames::add)
                source.viewIdResourceName?.takeIf { it.isNotBlank() }?.let(metadata.viewIds::add)
                source.text?.toString()?.trim()?.takeIf { it.isNotEmpty() }?.let(metadata.texts::add)
                source.contentDescription?.toString()?.trim()?.takeIf { it.isNotEmpty() }?.let(metadata.texts::add)
            }
        return LockSafetyDecisions.shouldExemptKeyguardEvent(
            packageName = pkg,
            visibleNodeClassNames = metadata.classNames,
            visibleViewIds = metadata.viewIds,
            visibleTexts = metadata.texts,
        )
    }

    private fun isGeminiAssistantActivity(pkg: String, eventCls: String, allowedApps: Set<String>): Boolean {
        if ("com.google.android.apps.bard" !in allowedApps) return false
        if (pkg != "com.google.android.googlequicksearchbox") return false
        return eventCls.contains("Gemini", ignoreCase = true) ||
            eventCls.contains("Bard", ignoreCase = true) ||
            eventCls.contains("Assistant", ignoreCase = true)
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null) return
        if (!LockSafetyDecisions.shouldProcessAccessibilityEvent(powerManager?.isInteractive == true)) return
        val pkg = event.packageName?.toString() ?: return
        val systemPackages = currentSystemPackages()
        if (LockSafetyDecisions.shouldPassThroughPowerMenu(isPowerMenuEvent(event, pkg))) {
            lastPowerMenuSeenAtMs = System.currentTimeMillis()
            return
        }
        val isKeyguardLocked = keyguardManager?.isKeyguardLocked == true
        if (isKeyguardLocked) {
            if (!snapshot.settings.fullScreenGrayscaleEnabled) {
                desiredGrayscaleActive = false
                grayscaleRestoreJob?.cancel()
                grayscaleWatchJob?.cancel()
                scope.launch(Dispatchers.IO) {
                    ShizukuGrayscaleController.restoreColor(this@LockAccessibilityService)
                }
            }
            LowStimulusOverlay.hide(this)
        }
        if (LockSafetyDecisions.isKeyguardSurfacePackage(pkg)) return
        val snap = snapshot
        if (pkg == packageName) {
            val activeRootPkg = runCatching { rootInActiveWindow?.packageName?.toString() }.getOrNull()
            // 숨겨진 잠금 오버레이(ComposeView 1초 타이머 갱신 등)의 TYPE_WINDOW_CONTENT_CHANGED가
            // 허용앱 실행 중 currentForegroundPackage를 덮어쓰지 않도록 실제 활성 창일 때만 갱신한다.
            if (event.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED &&
                (activeRootPkg == null || activeRootPkg == packageName)
            ) {
                lastForegroundAppPkg = pkg
                currentForegroundPackage = pkg
                lastForegroundCls = event.className?.toString().orEmpty()
                syncLowStimulusOverlay(pkg, lastForegroundCls, snap)
                LowStimulusOverlay.hide(this)
            }
            return
        }

        val activeTimer = snap.activeTimer?.takeIf { it.isActive() }
        val eventType = event.eventType

        // Call UI and alarm handlers must pass even when READ_PHONE_STATE is unavailable.
        val isPomodoroBreak = activeTimer?.isPomodoro == true && activeTimer.pomoIsBreakPhase
        val isCallUi = LockSafetyDecisions.isCallUiPackage(pkg, systemPackages)
        val isAlarmApp = LockSafetyDecisions.isAlarmPackage(pkg, systemPackages)
        if (isCallUi || isAlarmApp) {
            lastForegroundAppPkg = pkg
            currentForegroundPackage = pkg
            lastForegroundCls = event.className?.toString().orEmpty()
            syncLowStimulusOverlay(pkg, lastForegroundCls, snap)
            LowStimulusOverlay.hide(this)
            if (activeTimer != null && !isPomodoroBreak && activeTimer.lockType == LockType.PHONE_LOCK) {
                val shouldRequestOverlayAllow = LockStabilitySafety.shouldRequestTemporaryOverlayAllow(
                    isOverlayCurrentlyVisible = LockScreenService.isOverlayCurrentlyVisible,
                    currentAllowedPackages = LockScreenService.currentTemporaryAllowedPackages,
                    targetPackage = pkg,
                ) || (isCallUi && !LockScreenService.isPhoneCallActive)
                if (shouldRequestOverlayAllow) {
                    if (isCallUi) {
                        LockScreenService.requestAllowCallOverlay(this, pkg)
                    } else {
                        LockScreenService.requestAllowSystemPackageOverlay(this, pkg)
                    }
                }
            }
            return
        }

        // 0.1. 키가드(PIN/패턴/생체인증) 창만 예외 허용 — 전원 메뉴(안전 모드)·빠른 설정·카메라·설정·비허용 앱은 계속 차단!
        if (isKeyguardLocked && isKeyguardBouncerOrBiometricEvent(event, pkg)) {
            return
        }

        // 0.2. SNS 저자극(흑백) 필터: 키보드·시스템UI·백그라운드 창 이벤트에 속지 않고 실제 활성 포그라운드 앱 기준으로 즉시 반응
        if (!isDialerOrInputPackage(pkg, systemPackages) && pkg !in SYSTEM_UI_PACKAGES) {
            val activeRootPkg = runCatching { rootInActiveWindow?.packageName?.toString() }.getOrNull()
            val resolvedPkg = if (eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) {
                pkg
            } else {
                activeRootPkg?.takeIf {
                    !isDialerOrInputPackage(it, systemPackages) && it !in SYSTEM_UI_PACKAGES
                } ?: pkg
            }
            val cls = event.className?.toString().orEmpty()
            lastForegroundAppPkg = resolvedPkg
            currentForegroundPackage = resolvedPkg
            if (eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED || resolvedPkg != pkg) {
                lastForegroundCls = cls
            }
            syncLowStimulusOverlay(resolvedPkg, lastForegroundCls, snap)
        } else if (snap.settings.snsLowStimulusEnabled && desiredGrayscaleActive) {
            // 키보드·알림창 이벤트가 오는 중에도 실제 활성 앱이 SNS에서 벗어났는지 즉시 확인
            val activeRootPkg = runCatching { rootInActiveWindow?.packageName?.toString() }.getOrNull()
            if (activeRootPkg != null &&
                !isDialerOrInputPackage(activeRootPkg, systemPackages) &&
                activeRootPkg !in SYSTEM_UI_PACKAGES
            ) {
                lastForegroundAppPkg = activeRootPkg
                currentForegroundPackage = activeRootPkg
                syncLowStimulusOverlay(activeRootPkg, lastForegroundCls, snap)
            }
        }

        // 0.3. 보호 세션 활성 상태 계산 (단조 시계 기반 오프라인 시간 조작 방어 포함)
        val isDumbPhoneActive = snap.settings.isDumbPhoneActive()
        val isBlockLockActive = snap.settings.isBlockSettingsLocked()
        val isPhoneLockActive = activeTimer != null && !isPomodoroBreak && activeTimer.lockType == LockType.PHONE_LOCK
        val isAppLockActive = activeTimer != null && !isPomodoroBreak && activeTimer.lockType == LockType.APP_LOCK
        val isAnyProtectionActive = isPhoneLockActive || isAppLockActive || isDumbPhoneActive || isBlockLockActive

        // 0.4. 잠금·바보폰·차단 잠금 중 Shizuku 제어 앱 진입 및 패키지 설치/삭제기(packageinstaller) 진입 원천 차단!
        // - Shizuku 백그라운드 프로세스는 절대 중지(force-stop)하지 않고 상시 실행 상태를 유지하되,
        //   앱 화면 진입만 차단한다 (권한 요청 팝업 RequestPermission만 예외 허용).
        // - Force OTA 설치 플래그 활성 시 패키지 설치기만 일시 허용.
        val eventCls = event.className?.toString().orEmpty()
        val isForceOtaInstallerAllowed = pkg in UNINSTALL_PACKAGES &&
            System.currentTimeMillis() < allowForceOtaInstallerUntilMs &&
            !isForbiddenUninstallScreen(event, eventCls)
        val isShizukuPermissionPopupAllowed = pkg == ShizukuGrayscaleController.SHIZUKU_PACKAGE &&
            eventCls.contains("RequestPermission", ignoreCase = true)
        if (isAnyProtectionActive &&
            !isForceOtaInstallerAllowed &&
            !isShizukuPermissionPopupAllowed &&
            (pkg == ShizukuGrayscaleController.SHIZUKU_PACKAGE || pkg in UNINSTALL_PACKAGES)
        ) {
            if (isPhoneLockActive) {
                restoreLockOverlayBeforeHome(performHome = true)
            } else {
                performGlobalAction(GLOBAL_ACTION_HOME)
            }
            if (pkg in UNINSTALL_PACKAGES) {
                maybeForceStopViaShizuku(pkg, snap)
            }
            val nowMs = System.currentTimeMillis()
            if (nowMs - lastSecurityOverlayAt > 1000L) {
                lastSecurityOverlayAt = nowMs
                FloatingBlockOverlay.show(
                    this,
                    "접근이 차단되었습니다.",
                    "잠금 중에는 Shizuku 제어 및 앱 설치·삭제를 할 수 없습니다.",
                )
            }
            return
        }

        // 0.41. 보호 세션 OFF 상태에서도 Shizuku 완전 잠금화 ON이면 Shizuku / DeepOff 삭제 시도 즉시 차단
        if (!isAnyProtectionActive &&
            snap.settings.shizukuStrictLockEnabled &&
            !isForceOtaInstallerAllowed &&
            pkg in UNINSTALL_PACKAGES &&
            screenContainsAnyKeyword(event, SHIZUKU_PROTECTED_KEYWORDS + SELF_PROTECTED_KEYWORDS)
        ) {
            performGlobalAction(GLOBAL_ACTION_BACK)
            performGlobalAction(GLOBAL_ACTION_HOME)
            maybeForceStopViaShizuku(pkg, snap)
            val nowMs = System.currentTimeMillis()
            if (nowMs - lastSecurityOverlayAt > 1000L) {
                lastSecurityOverlayAt = nowMs
                FloatingBlockOverlay.show(
                    this,
                    "삭제가 차단되었습니다.",
                    "Shizuku 완전 잠금화 중에는 Shizuku 및 DeepOff를 삭제할 수 없습니다.",
                )
            }
            return
        }

        // 0.42. 설정 -> 날짜/시간, 개발자 옵션, 권한 해제, Shizuku/DeepOff 앱 정보 변경·삭제 차단
        if ((isAnyProtectionActive || snap.settings.shizukuStrictLockEnabled) &&
            pkg in SETTINGS_PACKAGES
        ) {
            val nowScanMs = System.currentTimeMillis()
            val shouldScanSettings = eventType != AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED ||
                (nowScanMs - lastSettingsScanAt >= 120L)
            if (shouldScanSettings) {
                lastSettingsScanAt = nowScanMs
                if (isDangerousSettingsScreen(event)) {
                    if (isPhoneLockActive) {
                        restoreLockOverlayBeforeHome(performHome = true)
                    } else {
                        performGlobalAction(GLOBAL_ACTION_BACK)
                    }
                    val nowMs = System.currentTimeMillis()
                    if (nowMs - lastSecurityOverlayAt > 1000L) {
                        lastSecurityOverlayAt = nowMs
                        FloatingBlockOverlay.show(
                            this,
                            "접근이 차단되었습니다.",
                            "보호 중에는 시간·개발자 옵션·권한 변경 및 DeepOff/Shizuku 삭제를 할 수 없습니다.",
                        )
                    }
                    return
                }
            }
        }

        // 0.43. Play Store / Galaxy Store에서 Shizuku / DeepOff 제거 화면 차단
        if ((isAnyProtectionActive || snap.settings.shizukuStrictLockEnabled) &&
            pkg in STORE_PACKAGES
        ) {
            val nowScanMs = System.currentTimeMillis()
            val shouldScanStore = eventType != AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED ||
                (nowScanMs - lastStoreScanAt >= 120L)
            if (shouldScanStore) {
                lastStoreScanAt = nowScanMs
                if (isStoreUninstallScreen(event)) {
                    performGlobalAction(GLOBAL_ACTION_BACK)
                    val nowMs = System.currentTimeMillis()
                    if (nowMs - lastSecurityOverlayAt > 1000L) {
                        lastSecurityOverlayAt = nowMs
                        FloatingBlockOverlay.show(
                            this,
                            "삭제가 차단되었습니다.",
                            "보호 중에는 스토어에서 Shizuku 및 DeepOff를 제거할 수 없습니다.",
                        )
                    }
                    return
                }
            }
        }

        // 0.45. 삼성 보안 폴더 우회 진입 차단 (폰 잠금·바보폰 또는 Shizuku 완전 잠금화 ON 상태)
        if ((isPhoneLockActive || isDumbPhoneActive || ((isAppLockActive || isBlockLockActive) && snap.settings.shizukuStrictLockEnabled)) &&
            pkg in SECURE_FOLDER_PACKAGES
        ) {
            if (isPhoneLockActive) {
                restoreLockOverlayBeforeHome(performHome = true)
            } else {
                performGlobalAction(GLOBAL_ACTION_HOME)
            }
            maybeForceStopViaShizuku(pkg, snap)
            val nowMs = System.currentTimeMillis()
            if (nowMs - lastSecurityOverlayAt > 1000L) {
                lastSecurityOverlayAt = nowMs
                FloatingBlockOverlay.show(
                    this,
                    "보안 폴더 차단",
                    "잠금 중에는 삼성 보안 폴더를 열 수 없습니다.",
                )
            }
            return
        }

        // 0.48. 분할 화면 / 팝업 창 / PiP(멀티윈도우) 우회 감지 (현재 화면의 모든 가시 창 스캔)
        if (checkMultiWindowBypass(
                activeTimer,
                snap,
                isPhoneLockActive,
                isAppLockActive,
                isDumbPhoneActive,
                systemPackages,
            )
        ) {
            return
        }

        // 0.5. 폰 잠금 중 최근 실행 중인 앱(Recents/모두 닫기) 및 삼성 엣지 패널 진입 즉시 차단!
        // 허용 앱 실행 직후 전환 프레임(런처)이나 이미 허용앱이 활성 창일 때의 런처 잔여 이벤트는 무시한다.
        if (isPhoneLockActive) {
            val isExplicitRecents = eventCls.contains("Recents", ignoreCase = true) ||
                eventCls.contains("Overview", ignoreCase = true) ||
                (pkg in EDGE_PANEL_PACKAGES && eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED)
            val activeRootPkg = if (LockSafetyDecisions.isHomeLauncherPackage(pkg, systemPackages) && !isExplicitRecents) {
                runCatching { rootInActiveWindow?.packageName?.toString() }.getOrNull()
            } else {
                null
            }
            val rootIsAllowedApp = activeRootPkg != null && (
                activeRootPkg in snap.settings.allowedApps ||
                    activeRootPkg in LockScreenService.currentTemporaryAllowedPackages ||
                    AllowedAppSessionTracker.isCurrentlyAllowedPackage(activeRootPkg)
                )
            val isRecentsOrEdgeUi = isExplicitRecents ||
                (LockSafetyDecisions.isHomeLauncherPackage(pkg, systemPackages) &&
                    !rootIsAllowedApp &&
                    !AllowedAppSessionTracker.isTransitionFrameAllowed(pkg, systemPackages.homeLauncherPackage))
            if (isRecentsOrEdgeUi) {
                if (!LockScreenService.isPhoneCallActive) {
                    restoreLockOverlayBeforeHome(performHome = false)
                }
                // 일반 홈 화면(런처)에서는 오버레이 복원만으로 충분하며,
                // 비동기 BACK이 직후 재진입하는 허용앱을 닫지 않도록 Recents/엣지패널일 때만 BACK 실행!
                if (isExplicitRecents) {
                    performGlobalAction(GLOBAL_ACTION_BACK)
                }
                return
            }
        }

        // 1. 초고속 철벽 모드 (폰 잠금·바보폰 모드 중 상단바/알림창 차단; 실제 통화 중만 예외)
        // 단, 허용 앱 내부에서는 일반 시계/배터리/네비바 갱신(TYPE_WINDOW_CONTENT_CHANGED)은 무시하고
        // 실제 알림창/퀵설정 패널이 열릴 때만 차단하여 허용 앱 튕김을 방지한다.
        val powerMenuWindowVisible = isPowerMenuWindowVisible()
        if (powerMenuWindowVisible) {
            lastPowerMenuSeenAtMs = System.currentTimeMillis()
        }
        val shouldBlockStatusBar = (isPhoneLockActive || isDumbPhoneActive) &&
            !LockScreenService.isPhoneCallActive &&
            snap.settings.ironWallEnabled
        if (shouldBlockStatusBar &&
            LockStabilitySafety.shouldDismissSystemUiShade(
                packageName = pkg,
                systemUiPackages = SYSTEM_UI_PACKAGES,
                isPowerMenuActive = powerMenuWindowVisible,
            )
        ) {
            val inAllowedSession = AllowedAppSessionTracker.state != AllowedAppSessionTracker.State.LOCKED ||
                AllowedAppSessionTracker.isWithinLaunchGrace()
            val isShadeOrQsOpen = !inAllowedSession ||
                eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED && (
                    eventCls.contains("Shade", ignoreCase = true) ||
                        eventCls.contains("NotificationPanel", ignoreCase = true) ||
                        eventCls.contains("QuickSettings", ignoreCase = true) ||
                        eventCls.contains("QSPanel", ignoreCase = true) ||
                        eventCls.contains("StatusBar", ignoreCase = true)
                    )
            if (isShadeOrQsOpen) {
                dismissSystemUiFast()
                if (isPhoneLockActive && AllowedAppSessionTracker.state == AllowedAppSessionTracker.State.LOCKED) {
                    restoreLockOverlayBeforeHome(performHome = false)
                }
            }
            return
        }

        // 1.5. 뽀모도로 휴식 시간 중: 일반 앱은 자유 사용 가능하지만, 설정 진입·앱 삭제 시도는 철저 차단!
        if (isPomodoroBreak &&
            (pkg in SETTINGS_PACKAGES || (pkg in UNINSTALL_PACKAGES && !isForceOtaInstallerAllowed))
        ) {
            performGlobalAction(GLOBAL_ACTION_HOME)
            FloatingBlockOverlay.show(
                this,
                "접근이 차단되었습니다.",
                "뽀모도로 진행 중에는 설정 변경이나 앱 삭제를 할 수 없습니다.",
            )
            return
        }

        // 2. 폰 잠금 활성 중 비허용 앱/홈/설정 즉시 차단 (뽀모도로 휴식 중에는 건너뜀)
        val powerMenuRecent = powerMenuWindowVisible ||
            (System.currentTimeMillis() - lastPowerMenuSeenAtMs) < POWER_MENU_FOLLOW_UP_WINDOW_MS
        if (activeTimer != null && !isPomodoroBreak && activeTimer.lockType == LockType.PHONE_LOCK) {
            if (LockStabilitySafety.shouldPassThroughProtectionForPowerMenu(pkg, powerMenuRecent)) {
                return
            }
            // 허용 앱 콜드 스타트 전환 프레임(런처/대상 앱 본인)만 통과; 비허용 앱은 0초 지연으로 즉시 차단!
            if (AllowedAppSessionTracker.isTransitionFrameAllowed(pkg, systemPackages.homeLauncherPackage)) {
                return
            }
            // 실제 통화 중 UI, 키보드(IME), Force OTA, Shizuku 권한 요청 팝업은 상태 머신을 깨지 않고 투명 허용
            if (LockSafetyDecisions.isInputMethodPackage(pkg, systemPackages) ||
                isForceOtaInstallerAllowed ||
                isShizukuPermissionPopupAllowed
            ) {
                return
            }
            if (pkg in SYSTEM_UI_PACKAGES && AllowedAppSessionTracker.state != AllowedAppSessionTracker.State.LOCKED) {
                return
            }
            // 닫히던 백그라운드 앱의 잔여 CONTENT_CHANGED 이벤트인데 실제 활성 창이 이미 허용앱이면 홈 이동 오차단 방지!
            if (eventType == AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED) {
                val activeRootPkg = runCatching { rootInActiveWindow?.packageName?.toString() }.getOrNull()
                if (activeRootPkg != null &&
                    activeRootPkg != pkg &&
                    (activeRootPkg in snap.settings.allowedApps ||
                        activeRootPkg in LockScreenService.currentTemporaryAllowedPackages ||
                        AllowedAppSessionTracker.isCurrentlyAllowedPackage(activeRootPkg))
                ) {
                    return
                }
            }
            val extraAllowed = buildSet {
                addAll(LockScreenService.currentTemporaryAllowedPackages)
                if (isGeminiAssistantActivity(pkg, eventCls, snap.settings.allowedApps)) {
                    add("com.google.android.googlequicksearchbox")
                }
            }
            val isExplicitlyAllowed = AllowedAppSessionTracker.evaluatePackageAccess(
                context = this,
                pkg = pkg,
                allowedApps = snap.settings.allowedApps,
                extraAllowed = extraAllowed,
            )
            if (!isExplicitlyAllowed) {
                maybeForceStopViaShizuku(pkg, snap)
                restoreLockOverlayBeforeHome(
                    performHome = pkg in SETTINGS_PACKAGES ||
                        !LockSafetyDecisions.isHomeLauncherPackage(pkg, systemPackages),
                )
                return
            }
        }

        // 3. 바보폰 모드 이탈 방지 (단조 시계 기반 만료 시 자동 해제)
        if (snap.settings.dumbPhoneModeEnabled && activeTimer == null) {
            if (LockStabilitySafety.shouldPassThroughProtectionForPowerMenu(pkg, powerMenuRecent)) {
                return
            }
            if (!snap.settings.isDumbPhoneActive()) {
                scope.launch { appSettingPreference.setDumbPhoneMode(false) }
                return
            }
            if (AllowedAppSessionTracker.isWithinLaunchGrace()) {
                return
            }
            val isTransparentSystem = pkg in SYSTEM_UI_PACKAGES ||
                LockSafetyDecisions.isInputMethodPackage(pkg, systemPackages) ||
                isForceOtaInstallerAllowed ||
                isShizukuPermissionPopupAllowed
            if (!isTransparentSystem) {
                val extraAllowed = buildSet {
                    if (isGeminiAssistantActivity(pkg, eventCls, snap.settings.allowedApps)) {
                        add("com.google.android.googlequicksearchbox")
                    }
                }
                val allowed = AllowedAppSessionTracker.evaluatePackageAccess(
                    context = this,
                    pkg = pkg,
                    allowedApps = snap.settings.allowedApps,
                    extraAllowed = extraAllowed,
                )
                if (!allowed) {
                    val now = System.currentTimeMillis()
                    if (now - lastDumbPhoneRedirectAt > 100L) {
                        lastDumbPhoneRedirectAt = now
                        maybeForceStopViaShizuku(pkg, snap)
                        lockController.bringAppToFront()
                    }
                    return
                }
            }
        }

        // 4. 앱 잠금 즉시 차단 (100ms 디바운스로 홈 바운스/중복 실행 방지)
        if (activeTimer != null && !isPomodoroBreak && activeTimer.lockType == LockType.APP_LOCK) {
            if (activeTimer.blockedApps.any { it.packageName == pkg }) {
                val now = System.currentTimeMillis()
                if (now - lastAppLockBlockAt > 100L) {
                    lastAppLockBlockAt = now
                    performGlobalAction(GLOBAL_ACTION_HOME)
                    maybeForceStopViaShizuku(pkg, snap)
                    if (now - lastAppLockOverlayAt > 1200L) {
                        lastAppLockOverlayAt = now
                        recordBlockAttempt()
                        FloatingBlockOverlay.show(this, "앱 잠금 중", "집중 타이머가 끝날 때까지 이 앱을 열 수 없습니다.")
                    }
                }
                return
            }
        }

        // 4.2. 개별 앱 타이머/스케줄 잠금 (WebsiteBlockStore AppIndividualLock)
        if (websiteBlockStore.isAppIndividuallyLockedNow(pkg)) {
            val now = System.currentTimeMillis()
            if (now - lastIndividualLockBlockAt > 100L) {
                lastIndividualLockBlockAt = now
                performGlobalAction(GLOBAL_ACTION_HOME)
                maybeForceStopViaShizuku(pkg, snap)
                if (now - lastIndividualLockOverlayAt > 1200L) {
                    lastIndividualLockOverlayAt = now
                    recordBlockAttempt()
                    FloatingBlockOverlay.show(
                        this,
                        "개별 앱 잠금 중",
                        "설정한 개별 앱 잠금 시간이 끝날 때까지 열 수 없습니다.",
                    )
                }
            }
            return
        }

        // 4.5. 하루 앱 사용 시간 제한 (개별 제한 + 시간 공유 그룹 모두 0.1초 실시간 차단!)
        if (snap.promiseContracts.isNotEmpty()) {
            val exceededContract = checkDailyAppLimitExceeded(pkg, snap)
            if (exceededContract != null) {
                val now = System.currentTimeMillis()
                if (now - lastAppLimitBlockAt > 100L) {
                    lastAppLimitBlockAt = now
                    performGlobalAction(GLOBAL_ACTION_HOME)
                    maybeForceStopViaShizuku(pkg, snap)
                    if (now - lastAppLimitToastAt > 1200L) {
                        lastAppLimitToastAt = now
                        recordBlockAttempt()
                        val mins = exceededContract.dailyMinutes
                        val limitLabel = if (mins >= 60) {
                            val h = mins / 60
                            val m = mins % 60
                            if (m == 0) "${h}시간" else "${h}시간 ${m}분"
                        } else "${mins}분"
                        FloatingBlockOverlay.show(
                            this,
                            "접근이 차단되었습니다.",
                            "오늘 허용된 앱 사용 시간($limitLabel)을 모두 사용했습니다.",
                        )
                    }
                }
                return
            }
        }

        // 5. 의미 없는 앱/제한 앱 장시간 연속 사용 감지 (15분 이상 연속 사용 시 절제 알림)
        if (activeTimer == null && pkg !in SYSTEM_UI_PACKAGES &&
            !LockSafetyDecisions.isHomeLauncherPackage(pkg, systemPackages) &&
            !isDialerOrInputPackage(pkg, systemPackages)
        ) {
            val nowMs = System.currentTimeMillis()
            val isLimitedOrDistracting = pkg in DISTRACTING_NUDGE_PACKAGES ||
                snap.promiseAppsByContract.values.any { list -> list.any { it.packageName == pkg } }
            if (isLimitedOrDistracting) {
                if (lastTrackedNudgePkg != pkg) {
                    lastTrackedNudgePkg = pkg
                    continuousNudgeStartMs = nowMs
                } else if (nowMs - continuousNudgeStartMs >= 15 * 60_000L) {
                    val continuousMins = ((nowMs - continuousNudgeStartMs) / 60_000L).toInt()
                    val label = runCatching {
                        val ai = packageManager.getApplicationInfo(pkg, 0)
                        packageManager.getApplicationLabel(ai).toString()
                    }.getOrDefault("앱")
                    FocusNudgeNotifier.notifyMindlessContinuousUse(this, label, continuousMins)
                }
            } else if (lastTrackedNudgePkg != null && eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) {
                lastTrackedNudgePkg = null
                continuousNudgeStartMs = 0L
            }
        }

        // 6. 브라우저 URL 수집 (7일 히스토리) + 웹사이트/정확한 URL 차단 + 숏폼 차단
        val now = System.currentTimeMillis()
        if (eventType == AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED && now - lastContentScanAt < 100L) {
            return
        }
        lastContentScanAt = now

        if (pkg in getAllBrowserPackages()) {
            // 0) 시크릿 탭 / 비밀 모드 차단
            if (snap.settings.blockIncognitoEnabled && detectIncognitoMode()) {
                if (now - lastBetaBlockAt > 300L) {
                    lastBetaBlockAt = now
                    performGlobalAction(GLOBAL_ACTION_BACK)
                    recordBlockAttempt()
                    if (now - lastWebBlockOverlayAt > 1200L) {
                        lastWebBlockOverlayAt = now
                        FloatingBlockOverlay.show(
                            this,
                            "시크릿 모드 차단됨",
                            "시크릿 탭 / 비밀 모드는 차단 설정에 의해 사용할 수 없습니다.",
                        )
                    }
                }
                return
            }
            val rawUrl = extractBrowserUrl(pkg)
            if (rawUrl != null) {
                val normalized = WebsiteBlockStore.normalizeUrl(rawUrl)
                if (normalized != null) {
                    val (_, exactPath) = normalized
                    if (exactPath != lastRecordedUrlPath || (now - lastRecordedUrlAtMs) > 15_000L) {
                        lastRecordedUrlPath = exactPath
                        lastRecordedUrlAtMs = now
                        websiteBlockStore.recordVisit(rawUrl, now)
                    }
                }
                val candidateUrls = extractCandidateUrls(rawUrl)
                // 1) 직접 차단된 웹사이트/정확한 URL 확인
                val blockedTarget = candidateUrls.firstNotNullOfOrNull { websiteBlockStore.isUrlBlocked(it) }
                if (blockedTarget != null) {
                    if (now - lastWebBlockAt > 300L) {
                        lastWebBlockAt = now
                        performWebBlockAction(blockedTarget, now)
                        websiteBlockStore.incrementSiteBlockCount(blockedTarget)
                        recordBlockAttempt()
                        if (now - lastWebBlockOverlayAt > 1200L) {
                            lastWebBlockOverlayAt = now
                            FloatingBlockOverlay.show(
                                this,
                                "웹사이트 차단됨",
                                "차단된 주소($blockedTarget)에는 접근할 수 없습니다.",
                            )
                        }
                    }
                    return
                }
                // 2) 웹 숏폼 URL 차단 (유튜브 쇼츠 / 인스타 릴스 / 틱톡)
                if (snap.settings.blockedShortForms.isNotEmpty()) {
                    val matchedShortForm = candidateUrls.firstNotNullOfOrNull {
                        websiteBlockStore.findBlockedShortFormUrl(it, snap.settings.blockedShortForms)
                    }
                    if (matchedShortForm != null) {
                        val (rulePath, _) = matchedShortForm
                        if (now - lastWebBlockAt > 300L) {
                            lastWebBlockAt = now
                            performWebBlockAction(rulePath, now)
                            websiteBlockStore.incrementSiteBlockCount(rulePath)
                            recordBlockAttempt()
                            if (now - lastWebBlockOverlayAt > 1200L) {
                                lastWebBlockOverlayAt = now
                                FloatingBlockOverlay.show(
                                    this,
                                    "숏폼 웹 차단됨",
                                    "숏폼 차단 설정에 의해 ($rulePath) 접근이 차단되었습니다.",
                                )
                            }
                        }
                        return
                    }
                }
                // 3) 앱 <-> 웹 연동 차단: 현재 잠긴 앱(앱 잠금 + 개별 앱 잠금 + 일일 제한 초과 앱)의
                //    정적 60+ 매핑 + Android 12+ DomainVerificationManager 도메인 자동 차단
                val currentlyBlockedPackages = collectCurrentlyBlockedPackages(activeTimer, snap, isPomodoroBreak)
                val linkedDomain = candidateUrls.firstNotNullOfOrNull {
                    websiteBlockStore.findLinkedBlockedDomain(this, it, currentlyBlockedPackages)
                }
                if (linkedDomain != null) {
                    if (now - lastWebBlockAt > 300L) {
                        lastWebBlockAt = now
                        performWebBlockAction(linkedDomain, now)
                        websiteBlockStore.incrementSiteBlockCount(linkedDomain)
                        recordBlockAttempt()
                        if (now - lastWebBlockOverlayAt > 1200L) {
                            lastWebBlockOverlayAt = now
                            FloatingBlockOverlay.show(
                                this,
                                "앱 연동 웹 차단됨",
                                "잠긴 앱과 연동된 사이트($linkedDomain)에는 접근할 수 없습니다.",
                            )
                        }
                    }
                    return
                }
            }
        }

        if (snap.settings.blockedInputKeywords.isNotEmpty()) {
            val matchedInput = detectBlockedInputKeyword(event, snap.settings.blockedInputKeywords)
            if (matchedInput != null) {
                val (keyword, _) = matchedInput
                if (now - lastBetaBlockAt > 300L) {
                    lastBetaBlockAt = now
                    performGlobalAction(GLOBAL_ACTION_BACK)
                    recordBlockAttempt()
                    if (now - lastWebBlockOverlayAt > 1200L) {
                        lastWebBlockOverlayAt = now
                        FloatingBlockOverlay.show(
                            this,
                            "입력어 차단됨",
                            "차단된 키워드($keyword)가 감지되어 이전 화면으로 돌아갑니다.",
                        )
                    }
                }
                return
            }
        }

        if (snap.settings.blockedBehaviorPresets.isNotEmpty() || snap.settings.customBehaviorKeywords.isNotEmpty()) {
            if (detectBlockedBehavior(pkg, snap.settings.blockedBehaviorPresets, snap.settings.customBehaviorKeywords)) {
                if (now - lastBetaBlockAt > 300L) {
                    lastBetaBlockAt = now
                    performGlobalAction(GLOBAL_ACTION_BACK)
                    recordBlockAttempt()
                }
                return
            }
        }

        if (snap.settings.blockedShortForms.isNotEmpty()) {
            val matchedPlatform = snap.settings.blockedShortForms.firstOrNull { pkg in it.packages }
            if (matchedPlatform != null && detectShortForm(matchedPlatform)) {
                if (now - lastShortFormBlockAt > 250L) {
                    lastShortFormBlockAt = now
                    recordBlockAttempt()
                    val pLabel = when (matchedPlatform) {
                        ShortFormPlatform.YOUTUBE -> "유튜브"
                        ShortFormPlatform.INSTAGRAM -> "인스타그램"
                        ShortFormPlatform.TIKTOK -> "틱톡"
                    }
                    FocusNudgeNotifier.notifyShortFormBlocked(this, pLabel)
                    if (matchedPlatform == ShortFormPlatform.TIKTOK) {
                        performGlobalAction(GLOBAL_ACTION_HOME)
                    } else {
                        performGlobalAction(GLOBAL_ACTION_BACK)
                    }
                }
                return
            }
        }
    }

    private fun restoreLockOverlayBeforeHome(performHome: Boolean = true) {
        AllowedAppSessionTracker.reset()
        val immediate = AllowedAppSessionTracker.onRequestImmediateOverlayRestore
        if (immediate != null) {
            immediate.invoke()
        } else {
            LockScreenService.requestRestoreOverlay(this)
        }
        if (performHome) {
            performGlobalAction(GLOBAL_ACTION_HOME)
        }
    }

    private fun collectCurrentlyBlockedPackages(
        activeTimer: TimerInfo?,
        snap: GuardSnapshot,
        isPomodoroBreak: Boolean,
    ): Set<String> {
        val blocked = mutableSetOf<String>()
        if (activeTimer != null && !isPomodoroBreak && activeTimer.lockType == LockType.APP_LOCK) {
            activeTimer.blockedApps.forEach { blocked.add(it.packageName) }
        }
        val nowMs = System.currentTimeMillis()
        websiteBlockStore.appIndividualLocksFlow.value.forEach { entry ->
            if (entry.isLockedNow(nowMs)) {
                blocked.add(entry.packageName)
            }
        }
        if (snap.promiseContracts.isNotEmpty()) {
            val usageMap = queryTodayUsageMillisCached()
            for (contract in snap.promiseContracts) {
                val groupApps = snap.promiseAppsByContract[contract.id].orEmpty()
                if (groupApps.isEmpty()) continue
                val usedMs = groupApps.sumOf { usageMap[it.packageName] ?: 0L }
                val limitMs = contract.dailyMinutes.coerceAtLeast(1) * 60_000L
                if (usedMs >= limitMs) {
                    groupApps.forEach { blocked.add(it.packageName) }
                }
            }
        }
        return blocked
    }

    private fun isWindowUninstaller(w: AccessibilityWindowInfo): Boolean {
        val root = runCatching { w.root }.getOrNull() ?: return false
        val protectedKeywords = SHIZUKU_PROTECTED_KEYWORDS + SELF_PROTECTED_KEYWORDS
        val queue = ArrayDeque<AccessibilityNodeInfo>()
        queue.add(root)
        var visited = 0
        var hasProtected = false
        var hasUninstall = false
        while (queue.isNotEmpty() && visited < 80) {
            val cur = queue.removeFirst()
            visited++
            val t = cur.text?.toString().orEmpty()
            val d = cur.contentDescription?.toString().orEmpty()
            if (t.isNotEmpty() || d.isNotEmpty()) {
                val combined = "$t $d"
                if (!hasProtected && protectedKeywords.any { combined.contains(it, ignoreCase = true) }) {
                    hasProtected = true
                }
                if (!hasUninstall && UNINSTALL_ACTION_KEYWORDS.any { combined.contains(it, ignoreCase = true) }) {
                    hasUninstall = true
                }
                if (hasProtected && hasUninstall) return true
            }
            for (i in 0 until cur.childCount) {
                cur.getChild(i)?.let { queue.add(it) }
            }
        }
        return false
    }

    private fun checkMultiWindowBypass(
        activeTimer: TimerInfo?,
        snap: GuardSnapshot,
        isPhoneLockActive: Boolean,
        isAppLockActive: Boolean,
        isDumbPhoneActive: Boolean,
        systemPackages: SystemPackageSnapshot,
    ): Boolean {
        val nowMs = System.currentTimeMillis()
        val hasIndividualLocks = websiteBlockStore.appIndividualLocksFlow.value.any { it.isLockedNow(nowMs) }
        val hasPromiseContracts = snap.promiseContracts.isNotEmpty()
        if (!isPhoneLockActive && !isAppLockActive && !isDumbPhoneActive && !hasIndividualLocks && !hasPromiseContracts) {
            return false
        }
        val activeWindows = runCatching { windows }.getOrNull().orEmpty()
        if (activeWindows.isEmpty()) return false

        val hasSplitDivider = activeWindows.any {
            it.type == AccessibilityWindowInfo.TYPE_SPLIT_SCREEN_DIVIDER
        }
        val screenWidth = resources.displayMetrics.widthPixels.coerceAtLeast(1)
        val screenHeight = resources.displayMetrics.heightPixels.coerceAtLeast(1)
        val density = resources.displayMetrics.density
        val minPipWidth = (120f * density).toInt()
        val minPipHeight = (80f * density).toInt()
        val activeAppLayer = activeWindows
            .filter { it.type == AccessibilityWindowInfo.TYPE_APPLICATION && (it.isActive || it.isFocused) }
            .maxOfOrNull { it.layer } ?: 0
        val bounds = Rect()
        fun isWindowVisiblyActiveOrFloating(w: AccessibilityWindowInfo, rect: Rect, wPkg: String): Boolean {
            if (w.isActive || w.isFocused || hasSplitDivider) return true
            // PIP / 삼성 팝업 뷰(Freeform)처럼 실제 앱 창 크기(120x80dp 이상)이면서 전체 화면보다 작고
            // 활성 앱 위 레이어에 떠 있는 '실행 가능한 사용자 앱'만 검사한다.
            // (엣지 패널 손잡이·자동완성·시스템 플로팅 창 오탐 및 가려진 백그라운드 앱 오탐 100% 제거!)
            val isRealFloatingSize = rect.width() >= minPipWidth &&
                rect.height() >= minPipHeight &&
                (rect.width() < (screenWidth * 0.92f).toInt() || rect.height() < (screenHeight * 0.85f).toInt())
            if (!isRealFloatingSize || w.layer < activeAppLayer) return false
            return runCatching { packageManager.getLaunchIntentForPackage(wPkg) != null }.getOrDefault(false)
        }

        if (isPhoneLockActive &&
            !LockScreenService.isPhoneCallActive &&
            !AllowedAppSessionTracker.isWithinLaunchGrace() &&
            nowMs >= LockScreenService.tempAllowGraceUntilMs
        ) {
            if (hasSplitDivider) {
                restoreLockOverlayBeforeHome(performHome = true)
                return true
            }
            val tempAllowed = LockScreenService.currentTemporaryAllowedPackages
            for (w in activeWindows) {
                if (w.type != AccessibilityWindowInfo.TYPE_APPLICATION) continue
                w.getBoundsInScreen(bounds)
                if (bounds.isEmpty) continue
                val wPkg = w.root?.packageName?.toString() ?: continue
                if (wPkg == packageName ||
                    LockSafetyDecisions.isHomeLauncherPackage(wPkg, systemPackages) ||
                    LockSafetyDecisions.isPowerMenuPackage(wPkg) ||
                    LockSafetyDecisions.isKeyguardSurfacePackage(wPkg)
                ) continue
                if (!isWindowVisiblyActiveOrFloating(w, bounds, wPkg)) continue
                val otaAllowed = wPkg in UNINSTALL_PACKAGES &&
                    nowMs < allowForceOtaInstallerUntilMs &&
                    !isWindowUninstaller(w)
                val helperAllowed = AllowedAppSessionTracker.state != AllowedAppSessionTracker.State.LOCKED &&
                    AllowedAppSessionTracker.isSystemHelperPackage(this, wPkg, systemPackages.homeLauncherPackage)
                val allowed = wPkg in snap.settings.allowedApps ||
                    wPkg in tempAllowed ||
                    AllowedAppSessionTracker.isCurrentlyAllowedPackage(wPkg) ||
                    LockSafetyDecisions.isAlwaysAllowedPackage(wPkg, systemPackages) ||
                    LockSafetyDecisions.isInputMethodPackage(wPkg, systemPackages) ||
                    helperAllowed ||
                    otaAllowed
                if (!allowed) {
                    maybeForceStopViaShizuku(wPkg, snap)
                    restoreLockOverlayBeforeHome(performHome = true)
                    return true
                }
            }
        }

        if (isDumbPhoneActive && activeTimer == null && !AllowedAppSessionTracker.isWithinLaunchGrace()) {
            for (w in activeWindows) {
                if (w.type != AccessibilityWindowInfo.TYPE_APPLICATION) continue
                w.getBoundsInScreen(bounds)
                if (bounds.isEmpty) continue
                val wPkg = w.root?.packageName?.toString() ?: continue
                if (wPkg == packageName ||
                    LockSafetyDecisions.isHomeLauncherPackage(wPkg, systemPackages) ||
                    LockSafetyDecisions.isPowerMenuPackage(wPkg) ||
                    LockSafetyDecisions.isKeyguardSurfacePackage(wPkg)
                ) continue
                if (!isWindowVisiblyActiveOrFloating(w, bounds, wPkg)) continue
                val otaAllowed = wPkg in UNINSTALL_PACKAGES &&
                    nowMs < allowForceOtaInstallerUntilMs &&
                    !isWindowUninstaller(w)
                val helperAllowed = AllowedAppSessionTracker.state != AllowedAppSessionTracker.State.LOCKED &&
                    AllowedAppSessionTracker.isSystemHelperPackage(this, wPkg, systemPackages.homeLauncherPackage)
                val allowed = wPkg in snap.settings.allowedApps ||
                    AllowedAppSessionTracker.isCurrentlyAllowedPackage(wPkg) ||
                    LockSafetyDecisions.isAlwaysAllowedPackage(wPkg, systemPackages) ||
                    LockSafetyDecisions.isInputMethodPackage(wPkg, systemPackages) ||
                    helperAllowed ||
                    otaAllowed
                if (!allowed) {
                    maybeForceStopViaShizuku(wPkg, snap)
                    if (nowMs - lastDumbPhoneRedirectAt > 100L) {
                        lastDumbPhoneRedirectAt = nowMs
                        lockController.bringAppToFront()
                    }
                    return true
                }
            }
        }

        if (isAppLockActive || hasIndividualLocks || hasPromiseContracts) {
            val appLockBlockedSet = if (isAppLockActive && activeTimer != null) {
                activeTimer.blockedApps.map { it.packageName }.toSet()
            } else {
                emptySet()
            }
            for (w in activeWindows) {
                if (w.type != AccessibilityWindowInfo.TYPE_APPLICATION) continue
                w.getBoundsInScreen(bounds)
                if (bounds.isEmpty) continue
                val wPkg = w.root?.packageName?.toString() ?: continue
                if (wPkg == packageName ||
                    LockSafetyDecisions.isHomeLauncherPackage(wPkg, systemPackages) ||
                    LockSafetyDecisions.isAlwaysAllowedPackage(wPkg, systemPackages) ||
                    LockSafetyDecisions.isInputMethodPackage(wPkg, systemPackages)
                ) continue
                if (!isWindowVisiblyActiveOrFloating(w, bounds, wPkg)) continue
                val blockedByAppLock = wPkg in appLockBlockedSet
                val blockedByIndividual = hasIndividualLocks && websiteBlockStore.isAppIndividuallyLockedNow(wPkg, nowMs)
                val blockedByDailyLimit = hasPromiseContracts && checkDailyAppLimitExceeded(wPkg, snap) != null
                if (blockedByAppLock || blockedByIndividual || blockedByDailyLimit) {
                    performGlobalAction(GLOBAL_ACTION_HOME)
                    maybeForceStopViaShizuku(wPkg, snap)
                    if (nowMs - lastSecurityOverlayAt > 1000L) {
                        lastSecurityOverlayAt = nowMs
                        recordBlockAttempt()
                        FloatingBlockOverlay.show(
                            this,
                            "멀티윈도우 차단",
                            "잠긴 앱은 분할 화면이나 팝업 창·PiP에서도 열 수 없습니다.",
                        )
                    }
                    return true
                }
            }
        }
        return false
    }

    private fun maybeForceStopViaShizuku(pkg: String, snap: GuardSnapshot) {
        if (pkg == ShizukuGrayscaleController.SHIZUKU_PACKAGE) return
        if (!LockSafetyDecisions.shouldForceStopPackage(pkg, currentSystemPackages())) return
        if (AllowedAppSessionTracker.isCurrentlyAllowedPackage(pkg)) return
        if (!snap.settings.shizukuStrictLockEnabled || !ShizukuGrayscaleController.hasShizukuPermission()) {
            return
        }
        val now = System.currentTimeMillis()
        val prev = lastForceStopAt[pkg] ?: 0L
        if (!LockSafetyDecisions.forceStopCooldownElapsed(prev, now)) return
        if (!forceStopInFlight.add(pkg)) return
        lastForceStopAt[pkg] = now
        scope.launch(Dispatchers.IO) {
            try {
                if (!AllowedAppSessionTracker.isCurrentlyAllowedPackage(pkg)) {
                    ShizukuGrayscaleController.forceStopPackageViaShizuku(this@LockAccessibilityService, pkg)
                }
            } finally {
                forceStopInFlight.remove(pkg)
            }
        }
    }

    private fun recordBlockAttempt() {
        scope.launch { appSettingPreference.incrementBlockedAttemptCount() }
    }

    private fun checkDailyAppLimitExceeded(pkg: String, snap: GuardSnapshot): PromiseContractEntity? {
        val matchingContracts = snap.promiseContracts.filter { contract ->
            snap.promiseAppsByContract[contract.id].orEmpty().any { it.packageName == pkg }
        }
        if (matchingContracts.isEmpty()) return null

        val usageMap = queryTodayUsageMillisCached()
        for (contract in matchingContracts) {
            val groupApps = snap.promiseAppsByContract[contract.id].orEmpty()
            val usedMs = groupApps.sumOf { usageMap[it.packageName] ?: 0L }
            val limitMs = contract.dailyMinutes.coerceAtLeast(1) * 60_000L
            val appLabel = groupApps.firstOrNull { it.packageName == pkg }?.name
                ?: groupApps.firstOrNull()?.name
                ?: "제한 앱"
            if (usedMs >= limitMs) {
                FocusNudgeNotifier.notifyLimitedAppThreshold(
                    context = this,
                    contractId = contract.id,
                    appName = appLabel,
                    usedMinutes = contract.dailyMinutes,
                    limitMinutes = contract.dailyMinutes,
                )
                return contract
            }
            val usedMins = (usedMs / 60_000L).toInt()
            if (usedMins > 0) {
                FocusNudgeNotifier.notifyLimitedAppThreshold(
                    context = this,
                    contractId = contract.id,
                    appName = appLabel,
                    usedMinutes = usedMins,
                    limitMinutes = contract.dailyMinutes,
                )
            }
        }
        return null
    }

    private fun queryTodayUsageMillisCached(): Map<String, Long> {
        val now = System.currentTimeMillis()
        if (now >= cachedTodayUsageAt && now - cachedTodayUsageAt < 2_000L && cachedTodayUsageMillis.isNotEmpty()) {
            return cachedTodayUsageMillis
        }
        val totals = AppUsageCalculator.getTodayUsageMsMap(this, now)
        cachedTodayUsageAt = now
        cachedTodayUsageMillis = totals
        return totals
    }

    private fun performWebBlockAction(domainKey: String, now: Long) {
        val isRepeatBlock = lastBlockedWebDomain == domainKey && (now - lastBlockedWebDomainAt) <= 2000L
        lastBlockedWebDomain = domainKey
        lastBlockedWebDomainAt = now
        if (isRepeatBlock) {
            performGlobalAction(GLOBAL_ACTION_HOME)
        } else {
            performGlobalAction(GLOBAL_ACTION_BACK)
        }
    }

    private fun isForbiddenUninstallScreen(event: AccessibilityEvent, eventCls: String): Boolean {
        if (eventCls.contains("Uninstaller", ignoreCase = true)) return true
        val texts = collectVisibleScreenTexts(event, maxNodes = 180)
        if (texts.isEmpty()) return false
        val protectedKeywords = SHIZUKU_PROTECTED_KEYWORDS + SELF_PROTECTED_KEYWORDS
        val hasProtected = texts.any { t ->
            protectedKeywords.any { kw -> t.contains(kw, ignoreCase = true) }
        }
        if (!hasProtected) return false
        return texts.any { t ->
            UNINSTALL_ACTION_KEYWORDS.any { kw -> t.contains(kw, ignoreCase = true) }
        }
    }

    private fun isDangerousSettingsScreen(event: AccessibilityEvent): Boolean {
        val cls = event.className?.toString().orEmpty()
        // 1. 날짜 및 시간 / 시간대 설정 (DeepOff/Shizuku 텍스트 없이도 즉시 차단)
        if (cls.contains("DateTimeSettings", ignoreCase = true) ||
            cls.contains("ZonePicker", ignoreCase = true)
        ) {
            return true
        }
        // 2. 개발자 옵션 / 무선 디버깅 (Shizuku 보호, DeepOff/Shizuku 텍스트 없이도 즉시 차단)
        if (cls.contains("DevelopmentSettings", ignoreCase = true) ||
            cls.contains("WirelessDebugging", ignoreCase = true)
        ) {
            return true
        }

        val texts = collectVisibleScreenTexts(event, maxNodes = 180)
        if (texts.isEmpty()) return false

        if (texts.any { t -> SETTINGS_DATETIME_KEYWORDS.any { kw -> t.contains(kw, ignoreCase = true) } }) {
            return true
        }
        if (texts.any { t -> SETTINGS_DEV_OPTIONS_KEYWORDS.any { kw -> t.contains(kw, ignoreCase = true) } }) {
            return true
        }

        val protectedKeywords = SHIZUKU_PROTECTED_KEYWORDS + SELF_PROTECTED_KEYWORDS
        val hasProtectedTarget = texts.any { t ->
            protectedKeywords.any { kw -> t.contains(kw, ignoreCase = true) }
        }

        // 3. 접근성 / 다른 앱 위에 표시 / 사용 정보 접근 / 기기 관리자 화면에서 DeepOff/Shizuku 또는 권한 해제 키워드 감지 시 차단
        val hasSensitivePermScreen = cls.contains("Accessibility", ignoreCase = true) ||
            cls.contains("DeviceAdmin", ignoreCase = true) ||
            cls.contains("DrawOverlay", ignoreCase = true) ||
            cls.contains("UsageAccess", ignoreCase = true) ||
            texts.any { t -> SETTINGS_PERMISSION_SCREEN_KEYWORDS.any { kw -> t.contains(kw, ignoreCase = true) } }
        if (hasSensitivePermScreen) {
            val hasRevokeKeyword = texts.any { t ->
                SETTINGS_REVOKE_KEYWORDS.any { kw -> t.contains(kw, ignoreCase = true) }
            }
            if (hasProtectedTarget || hasRevokeKeyword) {
                return true
            }
        }

        if (!hasProtectedTarget) return false

        val isAppInfoClass = cls.contains("InstalledAppDetails", ignoreCase = true) ||
            cls.contains("AppInfo", ignoreCase = true) ||
            cls.contains("SubSettings", ignoreCase = true)
        if (isAppInfoClass) return true

        return texts.any { t ->
            SETTINGS_DANGER_ACTION_KEYWORDS.any { kw -> t.contains(kw, ignoreCase = true) }
        }
    }

    private fun isStoreUninstallScreen(event: AccessibilityEvent): Boolean {
        val texts = collectVisibleScreenTexts(event, maxNodes = 180)
        if (texts.isEmpty()) return false
        val protectedKeywords = SHIZUKU_PROTECTED_KEYWORDS + SELF_PROTECTED_KEYWORDS
        val hasProtectedTarget = texts.any { t ->
            protectedKeywords.any { kw -> t.contains(kw, ignoreCase = true) }
        }
        if (!hasProtectedTarget) return false
        return texts.any { t ->
            STORE_UNINSTALL_KEYWORDS.any { kw -> t.contains(kw, ignoreCase = true) }
        }
    }

    private fun screenContainsAnyKeyword(event: AccessibilityEvent, keywords: List<String>): Boolean {
        val texts = collectVisibleScreenTexts(event, maxNodes = 180)
        return texts.any { t ->
            keywords.any { kw -> t.contains(kw, ignoreCase = true) }
        }
    }

    private fun collectVisibleScreenTexts(event: AccessibilityEvent, maxNodes: Int = 180): List<String> {
        val results = ArrayList<String>(32)
        event.text?.forEach { cs ->
            val s = cs?.toString()?.trim().orEmpty()
            if (s.isNotEmpty()) results.add(s)
        }
        event.contentDescription?.toString()?.trim()?.takeIf { it.isNotEmpty() }?.let { results.add(it) }
        val root = runCatching { rootInActiveWindow }.getOrNull() ?: return results
        val queue = ArrayDeque<AccessibilityNodeInfo>()
        queue.add(root)
        var visited = 0
        while (queue.isNotEmpty() && visited < maxNodes) {
            val cur = queue.removeFirst()
            visited++
            cur.text?.toString()?.trim()?.takeIf { it.isNotEmpty() }?.let { results.add(it) }
            cur.contentDescription?.toString()?.trim()?.takeIf { it.isNotEmpty() }?.let { results.add(it) }
            for (i in 0 until cur.childCount) {
                cur.getChild(i)?.let { queue.add(it) }
            }
        }
        return results
    }

    private fun getAllBrowserPackages(): Set<String> {
        val now = System.currentTimeMillis()
        if (cachedBrowserPackages.isNotEmpty() && now - cachedBrowserPackagesAt < 60_000L) {
            return cachedBrowserPackages
        }
        val discovered = runCatching {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse("https://example.com"))
            packageManager.queryIntentActivities(intent, PackageManager.MATCH_ALL)
                .mapNotNull { it.activityInfo?.packageName }
                .filter { it.isNotBlank() && it != packageName }
        }.getOrDefault(emptyList())
        val merged = BROWSER_PACKAGES + discovered
        cachedBrowserPackages = merged
        cachedBrowserPackagesAt = now
        return merged
    }

    private fun extractUrlFromText(raw: String?): String? {
        val trimmed = raw?.trim().orEmpty()
        if (trimmed.isBlank()) return null
        if (WebsiteBlockStore.normalizeUrl(trimmed) != null) return trimmed
        val match = URL_EXTRACT_REGEX.find(trimmed)?.value ?: return null
        return match.takeIf { WebsiteBlockStore.normalizeUrl(it) != null }
    }

    private fun extractNodeUrl(node: AccessibilityNodeInfo): String? {
        extractUrlFromText(node.text?.toString())?.let { return it }
        extractUrlFromText(node.contentDescription?.toString())?.let { return it }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            extractUrlFromText(node.stateDescription?.toString())?.let { return it }
        }
        return null
    }

    private fun extractCandidateUrls(rawUrl: String): List<String> {
        val candidates = ArrayList<String>(4)
        candidates.add(rawUrl)
        if (rawUrl.contains('?') || rawUrl.contains("url=", ignoreCase = true) || rawUrl.contains("q=", ignoreCase = true)) {
            for (match in REDIRECT_PARAM_REGEX.findAll(rawUrl)) {
                val encoded = match.groupValues.getOrNull(1)?.takeIf { it.isNotBlank() } ?: continue
                val decoded = runCatching { URLDecoder.decode(encoded, "UTF-8") }.getOrDefault(encoded)
                val extracted = extractUrlFromText(decoded)
                if (extracted != null && extracted !in candidates) {
                    candidates.add(extracted)
                }
            }
        }
        // Unwrap web.archive.org/web/<timestamp>/https://...
        WEB_ARCHIVE_REGEX.find(rawUrl)?.groupValues?.getOrNull(1)?.let { inner ->
            val decoded = runCatching { URLDecoder.decode(inner, "UTF-8") }.getOrDefault(inner)
            val extracted = extractUrlFromText(decoded)
            if (extracted != null && extracted !in candidates) {
                candidates.add(extracted)
            }
        }
        // Unwrap AMP proxy URLs (/amp/s/example.com/...)
        AMP_URL_REGEX.find(rawUrl)?.groupValues?.getOrNull(1)?.let { inner ->
            val extracted = extractUrlFromText(inner)
            if (extracted != null && extracted !in candidates) {
                candidates.add(extracted)
            }
        }
        // Unwrap Google Translate proxy (*.translate.goog -> youtube-com.translate.goog -> youtube.com)
        TRANSLATE_GOOG_REGEX.find(rawUrl)?.let { match ->
            val encodedHost = match.groupValues.getOrNull(1).orEmpty()
            val pathPart = match.groupValues.getOrNull(2).orEmpty()
            if (encodedHost.isNotBlank()) {
                val decodedHost = encodedHost
                    .replace("--", "\u0000")
                    .replace('-', '.')
                    .replace('\u0000', '-')
                val unwrapped = "$decodedHost$pathPart"
                if (WebsiteBlockStore.normalizeUrl(unwrapped) != null && unwrapped !in candidates) {
                    candidates.add(unwrapped)
                }
            }
        }
        return candidates
    }

    private fun isImeWindowOpen(): Boolean = runCatching {
        windows.any { it.type == AccessibilityWindowInfo.TYPE_INPUT_METHOD }
    }.getOrDefault(false)

    private fun isBrowserAddressBarFocused(root: AccessibilityNodeInfo, urlBarIds: List<String>, hasImeOpen: Boolean): Boolean {
        if (!hasImeOpen) return false
        val focused = runCatching { root.findFocus(AccessibilityNodeInfo.FOCUS_INPUT) }.getOrNull() ?: return false
        val focusedId = focused.viewIdResourceName.orEmpty()
        if (focusedId.isNotBlank()) {
            if (focusedId in urlBarIds) return true
            val lowerId = focusedId.lowercase()
            if (lowerId.contains("url") ||
                lowerId.contains("location_bar") ||
                lowerId.contains("omnibar") ||
                lowerId.contains("search_box") ||
                lowerId.contains("search_bar") ||
                lowerId.contains("edit_url") ||
                lowerId.contains("address")
            ) {
                return true
            }
        }
        // If an editable EditText in the browser's top/bottom toolbar chrome has input focus
        // (and is NOT an HTML input inside a WebView/GeckoView), the user is currently typing a query/URL.
        if (focused.isEditable) {
            val cls = focused.className?.toString().orEmpty()
            val isNativeEdit = cls.contains("EditText", ignoreCase = true) ||
                cls.contains("AutoComplete", ignoreCase = true)
            if (isNativeEdit) {
                val screenHeight = resources.displayMetrics.heightPixels
                val rect = Rect()
                focused.getBoundsInScreen(rect)
                val inTopChrome = rect.top in 0..(screenHeight * 0.25f).toInt()
                val inBottomChrome = rect.bottom >= (screenHeight * 0.50f).toInt()
                if (inTopChrome || inBottomChrome) {
                    return true
                }
            }
        }
        return false
    }

    private fun extractBrowserUrl(browserPkg: String): String? {
        val root = runCatching { rootInActiveWindow }.getOrNull() ?: return null
        val urlBarIds = BROWSER_URL_BAR_IDS[browserPkg] ?: listOf(
            "$browserPkg:id/url_bar",
            "$browserPkg:id/mozac_browser_toolbar_url_view",
            "$browserPkg:id/mozac_browser_toolbar_origin_view",
        )
        val hasImeOpen = isImeWindowOpen()
        // Do NOT block while the user is actively typing in the address bar with IME open (prevents inline autocomplete
        // false-blocking), but NEVER suppress URL extraction if the keyboard is closed!
        if (isBrowserAddressBarFocused(root, urlBarIds, hasImeOpen)) {
            return null
        }
        for (id in urlBarIds) {
            if (id.contains("edit_url", ignoreCase = true)) continue
            val nodes = runCatching { root.findAccessibilityNodeInfosByViewId(id) }.getOrNull() ?: continue
            for (node in nodes) {
                if (hasImeOpen && node.isFocused) continue
                extractNodeUrl(node)?.let { return it }
            }
        }
        // Fallback: scan BOTH top 25% and bottom 25% toolbar areas (handles Firefox/Samsung bottom address bar)
        // Skip recursing inside WebView/GeckoView/SurfaceView content subtrees so BFS budget stays on toolbar chrome
        val screenHeight = resources.displayMetrics.heightPixels
        val topCutoff = (screenHeight * 0.25f).toInt()
        val bottomCutoff = (screenHeight * 0.75f).toInt()
        val bottomMinTop = (screenHeight * 0.65f).toInt()
        val rect = Rect()
        val queue = ArrayDeque<AccessibilityNodeInfo>()
        queue.add(root)
        var visited = 0
        while (queue.isNotEmpty() && visited < 150) {
            val cur = queue.removeFirst()
            visited++
            val clsName = cur.className?.toString().orEmpty()
            if (clsName.contains("WebView", ignoreCase = true) ||
                clsName.contains("GeckoView", ignoreCase = true) ||
                clsName.contains("SurfaceView", ignoreCase = true)
            ) {
                continue
            }
            if (!hasImeOpen || !cur.isFocused) {
                val extracted = extractNodeUrl(cur)
                if (extracted != null) {
                    cur.getBoundsInScreen(rect)
                    val inTopBar = rect.top in 0..topCutoff && rect.height() < screenHeight / 2
                    val inBottomBar = rect.bottom in bottomCutoff..(screenHeight + 100) &&
                        rect.top >= bottomMinTop &&
                        rect.height() < screenHeight / 2
                    if (inTopBar || inBottomBar) {
                        return extracted
                    }
                }
            }
            for (i in 0 until cur.childCount) {
                cur.getChild(i)?.let { queue.add(it) }
            }
        }
        return null
    }

    private fun detectBlockedInputKeyword(
        event: AccessibilityEvent,
        keywords: Set<String>,
    ): Pair<String, AccessibilityNodeInfo?>? {
        val root = runCatching { rootInActiveWindow }.getOrNull()
        val focusedNode = runCatching { root?.findFocus(AccessibilityNodeInfo.FOCUS_INPUT) }.getOrNull()
        val sourceNode = runCatching { event.source }.getOrNull()

        val editableNodes = mutableListOf<AccessibilityNodeInfo>()
        focusedNode?.let { editableNodes.add(it) }
        sourceNode?.let { editableNodes.add(it) }
        if (root != null) {
            collectEditableNodes(root, editableNodes, maxNodes = 40)
        }

        val candidates = buildList {
            event.text?.joinToString(" ")?.takeIf { it.isNotBlank() }?.let { add(it to (focusedNode ?: sourceNode)) }
            for (node in editableNodes) {
                node.text?.toString()?.takeIf { it.isNotBlank() }?.let { add(it to node) }
            }
        }
        if (candidates.isEmpty()) return null

        for ((rawText, node) in candidates) {
            val lower = rawText.lowercase()
            val matched = keywords.firstOrNull { kw ->
                val clean = kw.trim().lowercase()
                clean.isNotBlank() && lower.contains(clean)
            }
            if (matched != null) return matched to node
        }
        return null
    }

    private fun collectEditableNodes(
        node: AccessibilityNodeInfo,
        out: MutableList<AccessibilityNodeInfo>,
        maxNodes: Int,
    ) {
        if (out.size >= maxNodes) return
        if (node.isEditable || node.className?.toString()?.contains("EditText", ignoreCase = true) == true) {
            out.add(node)
        }
        for (i in 0 until node.childCount) {
            if (out.size >= maxNodes) return
            val child = node.getChild(i) ?: continue
            collectEditableNodes(child, out, maxNodes)
        }
    }

    private fun detectIncognitoMode(): Boolean {
        val root = rootInActiveWindow ?: return false
        for (marker in listOf("시크릿 모드", "시크릿 탭", "비밀 모드", "Incognito", "Secret mode")) {
            val nodes = runCatching { root.findAccessibilityNodeInfosByText(marker) }.getOrNull()
            if (!nodes.isNullOrEmpty()) return true
        }
        return false
    }

    private fun detectBlockedSite(browserPkg: String, blockedSites: Set<String>): String? {
        val root = rootInActiveWindow ?: return null

        fun matchDomain(rawText: String): String? {
            val lower = rawText.lowercase()
            if (lower.isBlank()) return null
            return blockedSites.firstOrNull { site ->
                val normalized = site.trim().lowercase()
                    .removePrefix("https://")
                    .removePrefix("http://")
                    .removePrefix("www.")
                normalized.isNotBlank() && lower.contains(normalized)
            }
        }

        // 1차: 알려진 브라우저 주소창 ID 검사
        val urlBarIds = BROWSER_URL_BAR_IDS[browserPkg] ?: listOf("$browserPkg:id/url_bar")
        for (id in urlBarIds) {
            val nodes = runCatching { root.findAccessibilityNodeInfosByViewId(id) }.getOrNull() ?: continue
            for (node in nodes) {
                matchDomain(node.text?.toString().orEmpty())?.let { return it }
            }
        }

        // 2차 폴백: 브라우저 상단 22% 영역의 주소창/툴바 텍스트 노드 직접 스캔 (View ID 변경 대응)
        val screenHeight = resources.displayMetrics.heightPixels
        val topCutoff = (screenHeight * 0.22f).toInt()
        val rect = Rect()
        val queue = ArrayDeque<AccessibilityNodeInfo>()
        queue.add(root)
        var visited = 0
        while (queue.isNotEmpty() && visited < 60) {
            val cur = queue.removeFirst()
            visited++
            val txt = cur.text?.toString().orEmpty()
            if (txt.isNotBlank() && (txt.contains('.') || txt.contains('/'))) {
                cur.getBoundsInScreen(rect)
                if (rect.top in 0..topCutoff) {
                    matchDomain(txt)?.let { return it }
                }
            }
            for (i in 0 until cur.childCount) {
                cur.getChild(i)?.let { queue.add(it) }
            }
        }
        return null
    }

    private fun detectBlockedBehavior(
        pkg: String,
        presets: Set<String>,
        customKeywords: Set<String>,
    ): Boolean {
        val root = rootInActiveWindow ?: return false
        if ("YT_SEARCH" in presets && pkg == "com.google.android.youtube") {
            val nodes = runCatching { root.findAccessibilityNodeInfosByViewId("com.google.android.youtube:id/search_edit_text") }.getOrNull()
            if (!nodes.isNullOrEmpty()) return true
        }
        if ("IG_EXPLORE" in presets && pkg == "com.instagram.android") {
            val nodes = runCatching { root.findAccessibilityNodeInfosByViewId("com.instagram.android:id/action_bar_search_edit_text") }.getOrNull()
            if (!nodes.isNullOrEmpty()) return true
        }
        if ("SHOPPING_ORDER" in presets && (pkg.contains("coupang") || pkg.contains("baemin"))) {
            for (kw in listOf("결제하기", "주문하기", "장바구니")) {
                val nodes = runCatching { root.findAccessibilityNodeInfosByText(kw) }.getOrNull()
                if (!nodes.isNullOrEmpty()) return true
            }
        }
        for (kw in customKeywords) {
            val trimmed = kw.trim()
            if (trimmed.isBlank()) continue
            val nodes = runCatching { root.findAccessibilityNodeInfosByText(trimmed) }.getOrNull()
            if (!nodes.isNullOrEmpty()) return true
        }
        return false
    }

    private fun detectShortForm(platform: ShortFormPlatform): Boolean {
        if (platform == ShortFormPlatform.TIKTOK) return true
        val root: AccessibilityNodeInfo = rootInActiveWindow ?: return false
        for (viewId in platform.triggerViewIds) {
            val fullId = "${root.packageName}:id/$viewId"
            val nodes = runCatching { root.findAccessibilityNodeInfosByViewId(fullId) }.getOrNull()
            if (!nodes.isNullOrEmpty()) return true
        }
        return false
    }

    private fun isPowerMenuEvent(event: AccessibilityEvent, pkg: String): Boolean {
        if (!LockSafetyDecisions.isPowerMenuPackage(pkg)) return false
        val visibleText = buildList {
            event.text?.forEach { add(it.toString()) }
            event.contentDescription?.toString()?.let(::add)
            runCatching { event.source }.getOrNull()?.takeIf { it.isVisibleToUser }?.let { source ->
                source.text?.toString()?.let(::add)
                source.contentDescription?.toString()?.let(::add)
            }
            addAll(visibleNodeText(runCatching { rootInActiveWindow }.getOrNull()))
        }
        if (LockSafetyDecisions.isPowerMenuEvent(
                packageName = pkg,
                className = event.className?.toString().orEmpty(),
                visibleText = visibleText,
            )
        ) {
            return true
        }
        return isPowerMenuWindowVisible()
    }

    private fun isPowerMenuWindowVisible(): Boolean {
        val activeWindows = runCatching { windows }.getOrNull().orEmpty()
        for (window in activeWindows) {
            val root = runCatching { window.root }.getOrNull() ?: continue
            if (!root.isVisibleToUser) continue
            val wPkg = root.packageName?.toString() ?: continue
            if (!LockSafetyDecisions.isPowerMenuPackage(wPkg)) continue
            val meta = collectVisibleNodeMetadata(root)
            val matched = LockSafetyDecisions.isPowerMenuEvent(
                packageName = wPkg,
                className = meta.classNames.joinToString(" "),
                visibleText = meta.texts,
            )
            if (matched) return true
        }
        return false
    }

    private fun visibleNodeText(root: AccessibilityNodeInfo?): List<String> {
        if (root == null || !root.isVisibleToUser) return emptyList()
        val result = mutableListOf<String>()
        val pending = ArrayDeque<AccessibilityNodeInfo>()
        pending.add(root)
        var visited = 0
        while (pending.isNotEmpty() && visited < MAX_VISIBLE_NODE_SCAN) {
            val node = pending.removeFirst()
            visited++
            if (!node.isVisibleToUser) continue
            node.text?.toString()?.let(result::add)
            node.contentDescription?.toString()?.let(result::add)
            for (index in 0 until node.childCount) {
                node.getChild(index)?.let(pending::addLast)
            }
        }
        return result
    }

    private fun dismissSystemUiFast() {
        if (powerManager?.isInteractive != true) return
        val dismissAction = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            GLOBAL_ACTION_DISMISS_NOTIFICATION_SHADE
        } else {
            GLOBAL_ACTION_BACK
        }
        val lockedOnKeyguard = keyguardManager?.isKeyguardLocked == true
        performGlobalAction(dismissAction)
        if (!lockedOnKeyguard) {
            performGlobalAction(GLOBAL_ACTION_BACK)
        }

        shadeDismissJob?.cancel()
        shadeDismissJob = scope.launch {
            val delays = longArrayOf(20L, 25L, 30L, 40L, 50L)
            delays.forEachIndexed { idx, d ->
                delay(d)
                if (powerManager?.isInteractive != true) return@launch
                val nowLockedOnKeyguard = keyguardManager?.isKeyguardLocked == true
                val activeWindows = windows.orEmpty()
                val hasSystemUiShade = activeWindows.any { w ->
                    val rootPkg = w.root?.packageName?.toString()
                    rootPkg in SYSTEM_UI_PACKAGES && (
                        w.isFocused || w.type == AccessibilityWindowInfo.TYPE_SYSTEM
                    )
                }
                // One UI 알림창 애니메이션 초반(0~45ms)에는 isFocused가 잠깐 비는 경우가 있어 초반 2회는 무조건 밀어 올림
                if (idx < 2 || hasSystemUiShade) {
                    performGlobalAction(dismissAction)
                    if (!nowLockedOnKeyguard) {
                        performGlobalAction(GLOBAL_ACTION_BACK)
                    }
                } else {
                    return@launch
                }
            }
        }
    }

    private fun isRecentsScreenActive(pkg: String?, cls: String): Boolean {
        if (pkg == null || !LockSafetyDecisions.isHomeLauncherPackage(pkg, currentSystemPackages())) return false
        return cls.contains("Recents", ignoreCase = true) ||
            cls.contains("Overview", ignoreCase = true)
    }

    private fun syncLowStimulusOverlay(foregroundPkg: String?, foregroundCls: String, snap: GuardSnapshot) {
        if (snap.settings.fullScreenGrayscaleEnabled) {
            desiredGrayscaleActive = true
            grayscaleRestoreJob?.cancel()
            scope.launch(Dispatchers.IO) {
                ShizukuGrayscaleController.setFullScreenGrayscaleMode(this@LockAccessibilityService, true)
            }
            startGrayscaleWatchdog()
            return
        }
        val blockedByException = keyguardManager?.isKeyguardLocked == true ||
            LockScreenService.isPhoneCallActive ||
            LockScreenService.isOverlayCurrentlyVisible ||
            !snap.settings.snsLowStimulusEnabled
        if (blockedByException) {
            desiredGrayscaleActive = false
            grayscaleRestoreJob?.cancel()
            grayscaleWatchJob?.cancel()
            scope.launch(Dispatchers.IO) {
                ShizukuGrayscaleController.restoreColor(this@LockAccessibilityService)
            }
            return
        }
        if (foregroundPkg != null && foregroundPkg in snap.settings.snsLowStimulusApps) {
            desiredGrayscaleActive = true
            grayscaleRestoreJob?.cancel()
            scope.launch(Dispatchers.IO) {
                if (desiredGrayscaleActive) {
                    ShizukuGrayscaleController.applyMode(this@LockAccessibilityService, snap.settings.snsLowStimulusLevel)
                }
            }
            startGrayscaleWatchdog()
        } else {
            val isLauncherOrRecents = foregroundPkg != null &&
                LockSafetyDecisions.isHomeLauncherPackage(foregroundPkg, currentSystemPackages())
            val isRecents = isRecentsScreenActive(foregroundPkg, foregroundCls)
            if (!isLauncherOrRecents) {
                // 다른 일반 앱(카톡·크롬·설정·DeepOff 등)으로 전환되면 대기 없이 0ms 즉시 흑백 해제!
                desiredGrayscaleActive = false
                grayscaleRestoreJob?.cancel()
                grayscaleWatchJob?.cancel()
                scope.launch(Dispatchers.IO) {
                    if (!desiredGrayscaleActive) {
                        ShizukuGrayscaleController.restoreColor(this@LockAccessibilityService)
                    }
                }
            } else {
                // 현재 열린탭(Recents) 보기 또는 뒤로가기/홈 전환 직후 짧은 유예(140ms) 후 즉시 재검증하여 해제
                grayscaleRestoreJob?.cancel()
                grayscaleRestoreJob = scope.launch(Dispatchers.IO) {
                    delay(if (isRecents) 220L else 120L)
                    if (powerManager?.isInteractive != true) return@launch
                    val curPkg = runCatching { rootInActiveWindow?.packageName?.toString() }.getOrNull()
                        ?: lastForegroundAppPkg
                    val curSnap = snapshot
                    if (curPkg !in curSnap.settings.snsLowStimulusApps && !isRecentsScreenActive(curPkg, lastForegroundCls)) {
                        desiredGrayscaleActive = false
                        grayscaleWatchJob?.cancel()
                        ShizukuGrayscaleController.restoreColor(this@LockAccessibilityService)
                    }
                }
                startGrayscaleWatchdog()
            }
        }
    }

    private fun startGrayscaleWatchdog() {
        if (grayscaleWatchJob?.isActive == true) return
        grayscaleWatchJob = scope.launch(Dispatchers.IO) {
            while (true) {
                if (powerManager?.isInteractive != true) {
                    delay(1_000L)
                    continue
                }
                delay(1_000L)
                if (powerManager?.isInteractive != true) continue
                val curSnap = snapshot
                if (curSnap.settings.fullScreenGrayscaleEnabled) {
                    ShizukuGrayscaleController.ensureGrayscaleApplied(this@LockAccessibilityService)
                    delay(10_000L)
                    continue
                }
                val exceptionNow = keyguardManager?.isKeyguardLocked == true ||
                    LockScreenService.isPhoneCallActive ||
                    LockScreenService.isOverlayCurrentlyVisible ||
                    !curSnap.settings.snsLowStimulusEnabled
                if (exceptionNow) {
                    desiredGrayscaleActive = false
                    ShizukuGrayscaleController.restoreColor(this@LockAccessibilityService)
                    break
                }
                val activeRootPkg = runCatching { rootInActiveWindow?.packageName?.toString() }.getOrNull()
                val effectivePkg = if (activeRootPkg != null &&
                    !isDialerOrInputPackage(activeRootPkg, currentSystemPackages()) &&
                    activeRootPkg !in SYSTEM_UI_PACKAGES
                ) {
                    lastForegroundAppPkg = activeRootPkg
                    activeRootPkg
                } else {
                    lastForegroundAppPkg
                }
                val inSnsApp = effectivePkg != null && effectivePkg in curSnap.settings.snsLowStimulusApps
                val inRecents = isRecentsScreenActive(effectivePkg, lastForegroundCls)
                if (!inSnsApp && !inRecents) {
                    desiredGrayscaleActive = false
                    ShizukuGrayscaleController.restoreColor(this@LockAccessibilityService)
                    break
                }
            }
        }
    }

    override fun onInterrupt() = Unit

    override fun onDestroy() {
        isRunning = false
        currentForegroundPackage = null
        runCatching { unregisterReceiver(screenOffReceiver) }
        desiredGrayscaleActive = false
        grayscaleRestoreJob?.cancel()
        grayscaleWatchJob?.cancel()
        if (!snapshot.settings.fullScreenGrayscaleEnabled) {
            ShizukuGrayscaleController.restoreColor(this)
        }
        LowStimulusOverlay.hide(this)
        shadeDismissJob?.cancel()
        lastForceStopAt.clear()
        forceStopInFlight.clear()
        scope.cancel()
        super.onDestroy()
    }

    companion object {
        @Volatile
        var isRunning: Boolean = false

        @Volatile
        var currentForegroundPackage: String? = null

        @Volatile
        var allowForceOtaInstallerUntilMs: Long = 0L

        private val SYSTEM_UI_PACKAGES = setOf(
            "com.android.systemui",
            "miui.systemui.plugin",
        )
        private const val SYSTEM_PACKAGE_REFRESH_MS = 30_000L
        private const val POWER_MENU_FOLLOW_UP_WINDOW_MS = 5_000L
        private const val MAX_VISIBLE_NODE_SCAN = 2_000
        private val SETTINGS_PACKAGES = setOf(
            "com.android.settings",
            "com.samsung.android.settings",
        )
        private val UNINSTALL_PACKAGES = setOf(
            "com.google.android.packageinstaller",
            "com.android.packageinstaller",
            "com.samsung.android.packageinstaller",
        )
        private val SECURE_FOLDER_PACKAGES = setOf(
            "com.samsung.knox.securefolder",
            "com.samsung.android.knox.containercore",
            "com.samsung.android.knox.kpecore",
        )
        private val DISTRACTING_NUDGE_PACKAGES = setOf(
            "com.google.android.youtube",
            "com.instagram.android",
            "com.zhiliaoapp.musically",
            "com.ss.android.ugc.trill",
            "com.twitter.android",
            "com.reddit.frontpage",
            "com.facebook.katana",
            "com.android.chrome",
            "com.sec.android.app.sbrowser",
        )
        private val EDGE_PANEL_PACKAGES = setOf(
            "com.samsung.android.app.cocktailbarservice",
            "com.samsung.android.app.appsedge",
        )
        private val ALLOWED_APP_HELPER_PACKAGES = setOf(
            "com.google.android.permissioncontroller",
            "com.android.permissioncontroller",
            "com.android.intentresolver",
            "com.android.providers.media.module",
            "com.google.android.providers.media.module",
            "com.android.documentsui",
            "com.google.android.documentsui",
            "com.google.android.gms",
            "com.android.systemui",
        )
        private val SYSTEM_PICKER_PACKAGES = setOf(
            "com.google.android.providers.media.module",
            "com.android.providers.media.module",
            "com.google.android.documentsui",
            "com.android.documentsui",
            "com.google.android.permissioncontroller",
            "com.android.permissioncontroller",
            "com.sec.android.gallery3d",
        )
        private val SHIZUKU_PROTECTED_KEYWORDS = listOf(
            "shizuku",
            "시즈쿠",
            "moe.shizuku",
        )
        private val SELF_PROTECTED_KEYWORDS = listOf(
            "deepoff",
            "잠글시간",
            "focusguard",
        )
        private val UNINSTALL_ACTION_KEYWORDS = listOf(
            "제거",
            "삭제",
            "uninstall",
        )
        private val SETTINGS_DATETIME_KEYWORDS = listOf(
            "날짜 및 시간",
            "Date and time",
            "자동 날짜",
            "시간대",
            "Time zone",
        )
        private val SETTINGS_DEV_OPTIONS_KEYWORDS = listOf(
            "무선 디버깅",
            "Wireless debugging",
            "개발자 옵션",
            "Developer options",
        )
        private val SETTINGS_PERMISSION_SCREEN_KEYWORDS = listOf(
            "접근성",
            "accessibility",
            "다른 앱 위에",
            "appear on top",
            "사용 정보",
            "usage data",
            "기기 관리자",
            "device admin",
        )
        private val SETTINGS_REVOKE_KEYWORDS = listOf(
            "비활성화",
            "deactivate",
            "사용 안 함",
            "권한 해제",
            "turn off",
            "revoke",
            "제거",
            "uninstall",
        )
        private val SETTINGS_DANGER_ACTION_KEYWORDS = listOf(
            "제거",
            "uninstall",
            "삭제",
            "강제 중지",
            "force stop",
            "사용 중지",
            "disable",
            "애플리케이션 정보",
            "앱 정보",
            "app info",
        )
        private val STORE_PACKAGES = setOf(
            "com.android.vending",
            "com.sec.android.app.samsungapps",
        )
        private val STORE_UNINSTALL_KEYWORDS = listOf(
            "제거",
            "uninstall",
        )
        private val URL_EXTRACT_REGEX = Regex(
            """(?:https?://)?(?:[a-zA-Z0-9-]+\.)+[a-zA-Z]{2,}(?:/[^\s,;"'<>()\[\]]*)?""",
        )
        private val REDIRECT_PARAM_REGEX = Regex(
            """(?:[?&])(?:q|url|u|target|redirect|dest|continue)=([^&\s]+)""",
            RegexOption.IGNORE_CASE,
        )
        private val WEB_ARCHIVE_REGEX = Regex(
            """web\.archive\.org/web/[^/]+/(.+)""",
            RegexOption.IGNORE_CASE,
        )
        private val AMP_URL_REGEX = Regex(
            """/amp/(?:s/)?([a-zA-Z0-9.-]+\.[a-zA-Z]{2,}(?:/[^\s?#]*)?)""",
            RegexOption.IGNORE_CASE,
        )
        private val TRANSLATE_GOOG_REGEX = Regex(
            """(?:https?://)?([a-zA-Z0-9-]+)\.translate\.goog(/[^?#\s]*)?""",
            RegexOption.IGNORE_CASE,
        )
        private val BROWSER_PACKAGES = setOf(
            "com.android.chrome",
            "com.chrome.beta",
            "com.chrome.dev",
            "com.chrome.canary",
            "com.sec.android.app.sbrowser",
            "com.sec.android.app.sbrowser.beta",
            "org.mozilla.firefox",
            "org.mozilla.firefox_beta",
            "org.mozilla.fenix",
            "org.mozilla.focus",
            "org.mozilla.klar",
            "com.naver.whale",
            "com.brave.browser",
            "com.microsoft.emmx",
            "com.opera.browser",
            "com.opera.mini.native",
            "com.opera.gx",
            "com.kiwibrowser.browser",
            "com.vivaldi.browser",
            "com.duckduckgo.mobile.android",
            "mark.via.gp",
            "mark.via",
            "com.google.android.googlequicksearchbox",
            "com.nhn.android.search",
            "net.daum.android.daum",
        )
        private val BROWSER_URL_BAR_IDS: Map<String, List<String>> = buildMap {
            for (p in listOf(
                "org.mozilla.firefox",
                "org.mozilla.firefox_beta",
                "org.mozilla.fenix",
                "org.mozilla.focus",
                "org.mozilla.klar",
            )) {
                put(
                    p,
                    listOf(
                        "$p:id/mozac_browser_toolbar_url_view",
                        "$p:id/mozac_browser_toolbar_origin_view",
                        "$p:id/mozac_browser_toolbar_edit_url_view",
                        "$p:id/url_bar",
                    ),
                )
            }
            for (p in listOf(
                "com.android.chrome",
                "com.chrome.beta",
                "com.chrome.dev",
                "com.chrome.canary",
                "com.naver.whale",
                "com.brave.browser",
                "com.microsoft.emmx",
                "com.kiwibrowser.browser",
                "com.vivaldi.browser",
            )) {
                put(p, listOf("$p:id/url_bar"))
            }
            for (p in listOf(
                "com.sec.android.app.sbrowser",
                "com.sec.android.app.sbrowser.beta",
            )) {
                put(p, listOf("$p:id/location_bar_edit_text", "$p:id/url_bar"))
            }
            put("com.nhn.android.search", listOf("com.nhn.android.search:id/search_bar_text", "com.nhn.android.search:id/url_bar"))
            put("net.daum.android.daum", listOf("net.daum.android.daum:id/url_bar", "net.daum.android.daum:id/search_bar_text"))
            put("com.duckduckgo.mobile.android", listOf("com.duckduckgo.mobile.android:id/omnibarTextInput"))
            put("com.opera.browser", listOf("com.opera.browser:id/url_field", "com.opera.browser:id/url_bar"))
            put("com.opera.mini.native", listOf("com.opera.mini.native:id/url_field"))
            put("com.opera.gx", listOf("com.opera.gx:id/url_field"))
            put(
                "com.google.android.googlequicksearchbox",
                listOf(
                    "com.google.android.googlequicksearchbox:id/googleapp_browser_url_bar",
                    "com.google.android.googlequicksearchbox:id/url_bar",
                ),
            )
        }
    }
}
