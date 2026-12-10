package pony.tothemoon.feature.timer.service

import android.app.Notification
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.PixelFormat
import android.graphics.Point
import android.hardware.display.DisplayManager
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.telecom.TelecomManager
import android.telephony.TelephonyCallback
import android.telephony.TelephonyManager
import android.view.Gravity
import android.view.KeyEvent
import android.view.Display
import android.view.View
import android.view.WindowManager
import android.widget.FrameLayout
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalContext
import kotlin.math.abs
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.LifecycleService
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.savedstate.SavedStateRegistry
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import pony.tothemoon.focusguard.core.time.BootSession
import pony.tothemoon.core.safety.EmergencyUnlockState
import pony.tothemoon.core.safety.EmergencyUnlockPolicy
import kotlinx.coroutines.withTimeoutOrNull
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.detectTapGestures
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import pony.tothemoon.core.datastore.AppSettingPreference
import pony.tothemoon.core.datastore.AppSettingsSnapshot
import pony.tothemoon.core.datastore.TimerPreference
import pony.tothemoon.core.model.TimerInfo
import pony.tothemoon.core.friendalarm.FriendAlarmLive
import pony.tothemoon.core.safety.DisplayGeometry
import pony.tothemoon.core.safety.FriendAlarmLockPolicy
import pony.tothemoon.core.safety.LockSafetyDecisions
import pony.tothemoon.core.safety.LockStabilitySafety
import pony.tothemoon.core.safety.LockSystemPackageResolver
import pony.tothemoon.core.safety.SystemPackageSnapshot
import pony.tothemoon.core.usage.AppUsageCalculator
import pony.tothemoon.focusguard.R
import pony.tothemoon.focusguard.initializer.LOCK_NOTIFICATION_CHANNEL_ID
import pony.tothemoon.focusguard.ui.FocusColors
import pony.tothemoon.focusguard.ui.FocusGuardProTheme
import pony.tothemoon.focusguard.ui.LiquidGlassBackdrop
import pony.tothemoon.focusguard.ui.LiquidGlassCard
import pony.tothemoon.focusguard.ui.LiquidGlassPill
import pony.tothemoon.focusguard.ui.rememberAppIcon
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import javax.inject.Inject

/**
 * Apple iOS 26 Liquid Glass 폰 잠금 오버레이 서비스 (시안 02 100% 구현):
 * - 상단 공부 자극 멘트 Liquid Glass 카드 (차분한 명언 / 팩폭 / 직접 입력)
 * - 중앙 대형 Liquid Glass 원형 진행 링 (경과 시간 + 남은 시간 + 진행률 %)
 * - 하단 허용 앱 실제 아이콘 글래스 독 + 긴급 통화 필 (긴급 해제 없음)
 * - 허용 앱/긴급 통화 이탈 시 300ms 감시 루프 + AccessibilityService로 즉시 재복원
 */
@AndroidEntryPoint
class LockScreenService : LifecycleService(), SavedStateRegistryOwner {

    @Inject lateinit var timerPreference: TimerPreference
    @Inject lateinit var appSettingPreference: AppSettingPreference
    @Inject lateinit var lockController: LockController
    @Inject lateinit var emergencySettingsStore: pony.tothemoon.core.datastore.EmergencySettingsStore
    @Inject lateinit var usageRepository: pony.tothemoon.core.usage.UsageRepository

    private val savedStateRegistryController = SavedStateRegistryController.create(this)
    override val savedStateRegistry: SavedStateRegistry
        get() = savedStateRegistryController.savedStateRegistry

    private val windowManager by lazy { getSystemService(Context.WINDOW_SERVICE) as WindowManager }
    private val displayManager by lazy { getSystemService(Context.DISPLAY_SERVICE) as DisplayManager }
    private val powerManager by lazy { getSystemService(Context.POWER_SERVICE) as? android.os.PowerManager }
    private val telephonyManager by lazy { getSystemService(Context.TELEPHONY_SERVICE) as? TelephonyManager }
    private val audioManager by lazy { getSystemService(Context.AUDIO_SERVICE) as? android.media.AudioManager }
    private val mainHandler = Handler(Looper.getMainLooper())

    @Volatile
    private var resolvedSystemPackages = SystemPackageSnapshot()
    private var resolvedSystemPackagesAtMs = 0L
    private var lastDefaultDisplayGeometry: DisplayGeometry? = null

    private var overlayView: View? = null
    private var overlayParams: WindowManager.LayoutParams? = null
    private var watchReturnJob: Job? = null
    private var ringSafetyJob: Job? = null
    private var shizukuWatchdogJob: Job? = null
    @Volatile
    private var shizukuStrictLockEnabled: Boolean = false
    @Volatile
    private var currentAllowedApps: Set<String> = emptySet()
    private var currentTimerState = mutableStateOf<TimerInfo?>(null)
    private var callStateCallbackApi31: Any? = null
    @Suppress("DEPRECATION")
    private var legacyPhoneListener: android.telephony.PhoneStateListener? = null

    private fun handleCallState(state: Int) {
        when (state) {
            TelephonyManager.CALL_STATE_RINGING,
            TelephonyManager.CALL_STATE_OFFHOOK,
            -> {
                isPhoneCallActive = true
                allowCallOverlayTemporarily()
            }
            TelephonyManager.CALL_STATE_IDLE -> {
                if (isPhoneCallActive) {
                    isPhoneCallActive = false
                    val timer = currentTimerState.value
                    if (timer != null && timer.isActive() && !(timer.isPomodoro && timer.pomoIsBreakPhase)) {
                        if (currentTemporaryAllowedPackages.isEmpty() ||
                            currentTemporaryAllowedPackages.all {
                                LockSafetyDecisions.isCallUiPackage(it, currentSystemPackages())
                            }
                        ) {
                            currentTemporaryAllowedPackages = emptySet()
                            watchReturnJob?.cancel()
                            restoreOverlaySize()
                        }
                    }
                }
            }
        }
    }

    private val displayListener = object : DisplayManager.DisplayListener {
        override fun onDisplayAdded(displayId: Int) = Unit
        override fun onDisplayRemoved(displayId: Int) = Unit
        override fun onDisplayChanged(displayId: Int) {
            if (displayId != Display.DEFAULT_DISPLAY) return
            val display = displayManager.getDisplay(Display.DEFAULT_DISPLAY) ?: return
            if (display.state != Display.STATE_ON) return
            val geometry = displayGeometry(display) ?: return
            val previous = lastDefaultDisplayGeometry
            lastDefaultDisplayGeometry = geometry
            if (previous == null || !LockSafetyDecisions.shouldRelayoutDisplay(
                    isDefaultDisplay = true,
                    isDisplayOn = true,
                    previous = previous,
                    current = geometry,
                )
            ) return
            overlayView?.let { view ->
                overlayParams?.let { params ->
                    if (view.isAttachedToWindow && params.width != 0) {
                        runCatching { windowManager.updateViewLayout(view, params) }
                    }
                }
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        savedStateRegistryController.performAttach()
        savedStateRegistryController.performRestore(null)
        displayManager.registerDisplayListener(displayListener, mainHandler)
        lastDefaultDisplayGeometry = displayManager.getDisplay(Display.DEFAULT_DISPLAY)?.let(::displayGeometry)
        refreshSystemPackages()
        registerCallStateWatcher()
        AllowedAppSessionTracker.onRequestImmediateOverlayRestore = {
            val restoreTask = Runnable {
                clearStaleCallFlagIfIdle()
                if (!isPhoneCallActive) {
                    currentTemporaryAllowedPackages = emptySet()
                    tempAllowGraceUntilMs = 0L
                    watchReturnJob?.cancel()
                    AllowedAppSessionTracker.reset()
                    restoreOverlaySize()
                }
            }
            if (Looper.myLooper() == Looper.getMainLooper()) {
                restoreTask.run()
            } else {
                mainHandler.post(restoreTask)
            }
        }
        lifecycleScope.launch {
            appSettingPreference.settingsFlow.collect { settings ->
                currentAllowedApps = settings.allowedApps
                shizukuStrictLockEnabled = settings.shizukuStrictLockEnabled
            }
        }
    }

    private fun clearStaleCallFlagIfIdle() {
        if (isPhoneCallActive) syncCallFlag(LockAccessibilityService.currentForegroundPackage)
    }

    private fun hasPhoneStatePermission(): Boolean =
        ContextCompat.checkSelfPermission(this, android.Manifest.permission.READ_PHONE_STATE) ==
            android.content.pm.PackageManager.PERMISSION_GRANTED

    /** Keeps [isPhoneCallActive] true to the phone: set during a call, cleared once no call and no call screen is in front. */
    private fun syncCallFlag(foregroundPkg: String?, callInProgress: Boolean = currentCallInProgress()) {
        if (callInProgress) {
            isPhoneCallActive = true
        } else if (foregroundPkg != null && !LockSafetyDecisions.isCallUiPackage(foregroundPkg, currentSystemPackages())) {
            isPhoneCallActive = false
        }
    }

    /**
     * Telephony (needs READ_PHONE_STATE) or the audio mode (needs nothing) says a call rings or is connected.
     * A dialer on screen is not a call: the EmergencyDialer opens with none.
     */
    @Suppress("DEPRECATION")
    private fun currentCallInProgress(explicitCallPackage: String? = null): Boolean =
        LockStabilitySafety.shouldMarkPhoneCallActive(
            // Checked first: without READ_PHONE_STATE getCallState throws on every 200 ms tick.
            callState = if (hasPhoneStatePermission()) runCatching { telephonyManager?.callState }.getOrNull() else null,
            explicitCallPackage = explicitCallPackage,
            audioMode = runCatching { audioManager?.mode }.getOrNull(),
        )

    private fun displayGeometry(display: Display): DisplayGeometry? = runCatching {
        val size = Point()
        display.getRealSize(size)
        DisplayGeometry(display.rotation, size.x, size.y)
    }.getOrNull()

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

    @Suppress("DEPRECATION")
    private fun registerCallStateWatcher() {
        val tm = telephonyManager ?: return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val cb = object : TelephonyCallback(), TelephonyCallback.CallStateListener {
                override fun onCallStateChanged(state: Int) = handleCallState(state)
            }
            runCatching {
                tm.registerTelephonyCallback(mainExecutor, cb)
                callStateCallbackApi31 = cb
            }
        } else {
            val listener = object : android.telephony.PhoneStateListener() {
                @Deprecated("Deprecated in Java")
                override fun onCallStateChanged(state: Int, phoneNumber: String?) = handleCallState(state)
            }
            runCatching {
                tm.listen(listener, android.telephony.PhoneStateListener.LISTEN_CALL_STATE)
                legacyPhoneListener = listener
            }
        }
    }

    private fun allowCallOverlayTemporarily(packageName: String? = null) {
        val timer = currentTimerState.value
        if (timer != null && timer.isPomodoro && timer.pomoIsBreakPhase) return
        val allowed = buildSet {
            addAll(CALL_OVERLAY_PACKAGES)
            packageName?.let(::add)
        }
        hideOverlayForTemporaryPackage(allowed, isCall = true)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        super.onStartCommand(intent, flags, startId)
        startForegroundNotification()

        if (intent?.action == ACTION_ALLOW_CALL_OVERLAY) {
            // 다이얼러가 떠 있는 것만으로는 통화 중이 아니다(긴급 다이얼러는 통화 없이 열린다).
            isPhoneCallActive = currentCallInProgress(intent.getStringExtra(EXTRA_SYSTEM_PACKAGE))
            allowCallOverlayTemporarily(intent.getStringExtra(EXTRA_SYSTEM_PACKAGE))
            return START_STICKY
        }

        if (intent?.action == ACTION_ALLOW_SYSTEM_PACKAGE_OVERLAY) {
            val systemPackage = intent.getStringExtra(EXTRA_SYSTEM_PACKAGE) ?: return START_STICKY
            if (LockSafetyDecisions.isAlarmPackage(systemPackage, currentSystemPackages())) {
                hideOverlayForTemporaryPackage(setOf(systemPackage))
            }
            return START_STICKY
        }

        if (intent?.action == ACTION_ALLOW_FRIEND_ALARM_RING) {
            // A friend alarm is a real alarm: DeepOff's own ring screen must never sit under the lock overlay.
            if (FriendAlarmLockPolicy.shouldStepAsideForRing(isLockOverlayActive)) {
                val steppedAt = System.currentTimeMillis()
                hideOverlayForTemporaryPackage(setOf(packageName))
                ringSafetyJob?.cancel()
                ringSafetyJob = lifecycleScope.launch {
                    delay(FriendAlarmLockPolicy.RING_SAFETY_TIMEOUT_MS)
                    if (FriendAlarmLockPolicy.shouldRestoreOnTimeout(System.currentTimeMillis(), steppedAt)) {
                        currentTemporaryAllowedPackages = emptySet()
                        tempAllowGraceUntilMs = 0L
                        watchReturnJob?.cancel()
                        AllowedAppSessionTracker.reset()
                        restoreOverlaySize()
                    }
                }
            }
            return START_STICKY
        }

        if (intent?.action == ACTION_RESTORE_OVERLAY) {
            ringSafetyJob?.cancel()
            clearStaleCallFlagIfIdle()
            if (isPhoneCallActive) return START_STICKY
            currentTemporaryAllowedPackages = emptySet()
            tempAllowGraceUntilMs = 0L
            watchReturnJob?.cancel()
            AllowedAppSessionTracker.reset()
            restoreOverlaySize()
            return START_STICKY
        }

        lifecycleScope.launch {
            lockController.checkpointActiveLocks()
            val timer = timerPreference.activeTimerFlow.first()
            val settings = appSettingPreference.settingsFlow.first()
            if (timer == null || !timer.isActive()) {
                lockController.completeLock(timer, recordUsage = timer != null)
                return@launch
            }
            attachOverlay(timer, settings)
        }
        return START_STICKY
    }

    private fun startForegroundNotification() {
        val notification: Notification = NotificationCompat.Builder(this, LOCK_NOTIFICATION_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_tile_lock)
            .setContentTitle("DeepOff — 집중 잠금 진행 중")
            .setContentText("설정한 집중 시간이 끝날 때까지 화면이 보호됩니다.")
            .setOngoing(true)
            .setSilent(true)
            .setOnlyAlertOnce(true)
            .build()

        val fgsType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
        } else {
            0
        }
        ServiceCompat.startForeground(this, 1001, notification, fgsType)
    }

    private fun attachOverlay(timer: TimerInfo, settings: AppSettingsSnapshot) {
        currentTimerState.value = timer
        shizukuStrictLockEnabled = settings.shizukuStrictLockEnabled
        currentAllowedApps = settings.allowedApps
        val isBreakPhase = LockSafetyDecisions.overlayPresentation(
            isPomodoroBreak = timer.isPomodoro && timer.pomoIsBreakPhase,
        ) == pony.tothemoon.core.safety.OverlayPresentation.BREAK_BANNER
        if (overlayView != null) {
            if (isBreakPhase) {
                switchOverlayToBreakBanner()
            } else {
                restoreOverlaySize()
                if (settings.shizukuStrictLockEnabled) {
                    enforceStrictLockViaShizuku()
                    startShizukuAccessibilityWatchdog()
                }
            }
            return
        }
        // 휴식 단계에서 처음 붙일 때는 addView 직후 isAttachedToWindow가 false라 배너 전환이 무시된다.
        // 그래서 창 사양을 addView 전에 정해 전체 화면 터치 차단창이 한 번도 뜨지 않게 한다.
        val windowSpec = LockStabilitySafety.overlayWindowSpec(
            isPomodoroBreak = isBreakPhase,
            density = resources.displayMetrics.density,
        )
        var windowFlags = WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
        if (!windowSpec.focusable) windowFlags = windowFlags or WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
        if (!windowSpec.touchModal) windowFlags = windowFlags or WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL
        if (!windowSpec.isBreakBanner) windowFlags = windowFlags or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS
        val params = WindowManager.LayoutParams(
            if (windowSpec.widthMatchParent) WindowManager.LayoutParams.MATCH_PARENT else WindowManager.LayoutParams.WRAP_CONTENT,
            if (windowSpec.heightMatchParent) WindowManager.LayoutParams.MATCH_PARENT else WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            windowFlags,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = if (windowSpec.topCenterGravity) {
                Gravity.TOP or Gravity.CENTER_HORIZONTAL
            } else {
                Gravity.TOP or Gravity.START
            }
            y = windowSpec.yOffsetPx
            screenOrientation = android.content.pm.ActivityInfo.SCREEN_ORIENTATION_FULL_SENSOR
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                layoutInDisplayCutoutMode =
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
        }
        val composeView = ComposeView(this).apply {
            setViewTreeLifecycleOwner(this@LockScreenService)
            setViewTreeSavedStateRegistryOwner(this@LockScreenService)
            setContent {
                val theme by appSettingPreference.themeSettingsFlow.collectAsState(initial = pony.tothemoon.focusguard.ui.theme.ThemeSettings())
                val emergency by emergencySettingsStore.settingsFlow.collectAsState(initial = pony.tothemoon.core.safety.EmergencyUnlockSettings())
                val usage by usageRepository.snapshot.collectAsState()
                FocusGuardProTheme(settings = theme) {
                    val liveTimer = currentTimerState.value ?: timer
                    val face = LockFaceInputs(
                        characterVariant = pony.tothemoon.focusguard.ui.screens.characterVariant(
                            pony.tothemoon.focusguard.ui.screens.LocalCharacter.get(this@LockScreenService),
                        ),
                        emergency = emergency,
                        usage = usage,
                        openApps = currentAllowedApps.map { pkg ->
                            pony.tothemoon.focusguard.ui.screens.SheetApp(pkg, appLabel(pkg))
                        },
                        onPhone = { launchPhoneApp() },
                        onAlarm = { launchAlarmApp() },
                    )
                    LiquidGlassLockOverlay(
                        face = face,
                        timer = liveTimer,
                        settings = settings,
                        onEmergencyCall = { launchEmergencyDialer() },
                        onBeginEmergencyWait = {
                            lifecycleScope.launch { lockController.beginEmergencyWait()?.let { currentTimerState.value = it } }
                        },
                        onCancelEmergencyWait = {
                            lifecycleScope.launch { lockController.cancelEmergencyWait()?.let { currentTimerState.value = it } }
                        },
                        onEmergencyUnlock = {
                            lifecycleScope.launch {
                                if (lockController.completeEmergencyUnlock()) stopSelf()
                            }
                        },
                        onLaunchAllowedApp = { pkg -> launchAllowedApp(pkg) },
                        onAdvancePomodoroPhase = { nextTimer ->
                            lifecycleScope.launch {
                                timerPreference.saveActiveTimer(nextTimer)
                                currentTimerState.value = nextTimer
                                if (nextTimer.pomoIsBreakPhase) {
                                    switchOverlayToBreakBanner()
                                } else {
                                    restoreOverlaySize()
                                }
                            }
                        },
                        onRecordCompletion = {
                            lifecycleScope.launch {
                                lockController.finishTimerKeepingOverlay(liveTimer)
                            }
                        },
                        onDismissCompletion = {
                            stopSelf()
                        },
                    )
                }
            }
        }
        val container = object : FrameLayout(this) {
            override fun dispatchKeyEvent(event: KeyEvent): Boolean {
                if (event.keyCode == KeyEvent.KEYCODE_BACK ||
                    event.keyCode == KeyEvent.KEYCODE_APP_SWITCH ||
                    event.keyCode == KeyEvent.KEYCODE_MENU
                ) {
                    return true
                }
                return super.dispatchKeyEvent(event)
            }
        }.apply {
            isFocusable = true
            isFocusableInTouchMode = true
            setViewTreeLifecycleOwner(this@LockScreenService)
            setViewTreeSavedStateRegistryOwner(this@LockScreenService)
            addView(
                composeView,
                FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT,
                    FrameLayout.LayoutParams.MATCH_PARENT,
                ),
            )
        }
        val added = runCatching { windowManager.addView(container, params) }.isSuccess
        if (!LockSafetyDecisions.shouldPublishOverlayView(added)) {
            isLockOverlayActive = false
            isOverlayCurrentlyVisible = false
            lifecycleScope.launch {
                delay(500L)
                if (overlayView == null && currentTimerState.value?.isActive() == true) {
                    attachOverlay(currentTimerState.value ?: timer, settings)
                }
            }
            return
        }
        overlayView = container
        overlayParams = params
        lastDefaultDisplayGeometry = displayManager.getDisplay(Display.DEFAULT_DISPLAY)?.let(::displayGeometry)
        isLockOverlayActive = !isBreakPhase
        isOverlayCurrentlyVisible = !isBreakPhase
        // "Now" alarms from friends may ring right away only while the lock screen is showing.
        FriendAlarmLive.setLockOverlayShowing(this, isLockOverlayActive)
        if (isBreakPhase) {
            switchOverlayToBreakBanner()
        }
        if (!isBreakPhase && settings.shizukuStrictLockEnabled) {
            enforceStrictLockViaShizuku()
            startShizukuAccessibilityWatchdog()
        }
    }

    private fun enforceStrictLockViaShizuku() {
        lifecycleScope.launch(Dispatchers.IO) {
            ShizukuGrayscaleController.enforceAutoTimeViaShizuku()
            ShizukuGrayscaleController.ensureAccessibilityEnabledViaShizuku(this@LockScreenService)
        }
    }

    private fun startShizukuAccessibilityWatchdog() {
        if (!shizukuStrictLockEnabled) return
        if (shizukuWatchdogJob?.isActive == true) return
        shizukuWatchdogJob = lifecycleScope.launch(Dispatchers.IO) {
            while (isActive) {
                val isInteractive = powerManager?.isInteractive == true
                delay(LockSafetyDecisions.overlayPollingIntervalMs(isInteractive))
                if (!isInteractive || powerManager?.isInteractive != true) continue
                if ((isOverlayCurrentlyVisible || isLockOverlayActive) && shizukuStrictLockEnabled) {
                    if (!ShizukuGrayscaleController.isAccessibilityEnabledLocally(this@LockScreenService)) {
                        ShizukuGrayscaleController.ensureAccessibilityEnabledViaShizuku(this@LockScreenService)
                    }
                    if (!ShizukuGrayscaleController.isAutoTimeEnabledLocally(this@LockScreenService)) {
                        ShizukuGrayscaleController.enforceAutoTimeViaShizuku()
                    }
                }
            }
        }
    }

    private fun hideOverlayForTemporaryPackage(
        allowedPackages: Set<String>,
        isCall: Boolean = false,
    ) {
        val view = overlayView ?: return
        val params = overlayParams ?: return
        currentTemporaryAllowedPackages = allowedPackages
        val graceMs = if (isCall) 2_000L else AllowedAppSessionTracker.LAUNCH_GRACE_MS
        tempAllowGraceUntilMs = System.currentTimeMillis() + graceMs
        isOverlayCurrentlyVisible = false

        if (view.isAttachedToWindow) {
            view.visibility = View.GONE
            params.width = 0
            params.height = 0
            params.alpha = 0f
            params.flags = params.flags or WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
            runCatching { windowManager.updateViewLayout(view, params) }
        }

        watchReturnJob?.cancel()
        watchReturnJob = lifecycleScope.launch {
            delay(if (isCall) 1_500L else 800L)
            while (isActive) {
                if (powerManager?.isInteractive != true) {
                    delay(1_000L)
                    continue
                }
                val topPkg = if (LockAccessibilityService.isRunning) {
                    LockAccessibilityService.currentForegroundPackage
                } else {
                    queryForegroundPackage()
                }
                if (topPkg == null || (topPkg == packageName && !isOverlayCurrentlyVisible)) {
                    delay(100L)
                    continue
                }
                // Within a launch grace (an allowed app, 전화, 긴급전화) the launcher frame on the way is no HOME.
                if (AllowedAppSessionTracker.isTransitionFrameAllowed(topPkg)) {
                    delay(100L)
                    continue
                }
                val systemPackages = currentSystemPackages()
                val callInProgress = currentCallInProgress()
                // A call that starts inside an allowed dialer is marked here (the accessibility service no
                // longer re-asks on every dialer event).
                syncCallFlag(topPkg, callInProgress)
                val geminiAllowed = "com.google.android.apps.bard" in currentAllowedApps &&
                    topPkg == "com.google.android.googlequicksearchbox"
                val isHelperInSession = AllowedAppSessionTracker.state != AllowedAppSessionTracker.State.LOCKED &&
                    AllowedAppSessionTracker.isSystemHelperPackage(this@LockScreenService, topPkg)
                val isStillAllowed = topPkg in currentAllowedApps ||
                    topPkg in currentTemporaryAllowedPackages ||
                    AllowedAppSessionTracker.isCurrentlyAllowedPackage(topPkg) ||
                    topPkg in ALLOWED_INPUT_AND_CALL_PACKAGES ||
                    LockSafetyDecisions.isAlwaysAllowedPackage(topPkg, systemPackages) ||
                    LockSafetyDecisions.isInputMethodPackage(topPkg, systemPackages) ||
                    isHelperInSession ||
                    geminiAllowed
                if (LockStabilitySafety.shouldRestoreAfterTemporaryAllow(
                        foregroundPackage = topPkg,
                        isHomeLauncher = LockSafetyDecisions.isHomeLauncherPackage(topPkg, systemPackages),
                        isForegroundAllowed = isStillAllowed,
                        callInProgress = callInProgress,
                    )
                ) {
                    isPhoneCallActive = false
                    currentTemporaryAllowedPackages = emptySet()
                    tempAllowGraceUntilMs = 0L
                    AllowedAppSessionTracker.reset()
                    restoreOverlaySize()
                    return@launch
                }
                delay(200L)
            }
        }
    }

    private fun switchOverlayToBreakBanner() {
        val view = overlayView ?: return
        val params = overlayParams ?: return
        watchReturnJob?.cancel()
        currentTemporaryAllowedPackages = emptySet()
        isOverlayCurrentlyVisible = false
        if (view.isAttachedToWindow) {
            val density = resources.displayMetrics.density
            params.width = WindowManager.LayoutParams.WRAP_CONTENT
            params.height = WindowManager.LayoutParams.WRAP_CONTENT
            params.gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
            params.y = (40 * density).toInt()
            params.alpha = 1f
            params.flags = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
            runCatching { windowManager.updateViewLayout(view, params) }
        }
    }

    private fun restoreOverlaySize() {
        val view = overlayView ?: return
        val params = overlayParams ?: return
        if (view.isAttachedToWindow) {
            view.visibility = View.VISIBLE
            params.width = WindowManager.LayoutParams.MATCH_PARENT
            params.height = WindowManager.LayoutParams.MATCH_PARENT
            params.gravity = Gravity.TOP or Gravity.START
            params.y = 0
            params.alpha = 1f
            params.screenOrientation = android.content.pm.ActivityInfo.SCREEN_ORIENTATION_FULL_SENSOR
            params.flags = WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS
            runCatching {
                windowManager.updateViewLayout(view, params)
                view.requestFocus()
            }
            isOverlayCurrentlyVisible = true
            if (shizukuStrictLockEnabled) {
                startShizukuAccessibilityWatchdog()
            }
        }
    }

    private fun launchAllowedApp(packageName: String) {
        val launchIntent = packageManager.getLaunchIntentForPackage(packageName) ?: return
        launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
        val expanded = buildSet {
            add(packageName)
            addAll(currentAllowedApps)
            // Gemini(com.google.android.apps.bard)는 실제 실행 시 Google 앱(googlequicksearchbox)으로 핸드오프됨
            if (packageName == "com.google.android.apps.bard" || "com.google.android.apps.bard" in currentAllowedApps) {
                add("com.google.android.googlequicksearchbox")
            }
            launchIntent.resolveActivity(packageManager)?.packageName?.let { add(it) }
        }
        val launched = runCatching { startActivity(launchIntent) }.isSuccess
        if (LockSafetyDecisions.shouldPublishForegroundPackage(launched)) {
            AllowedAppSessionTracker.enterAllowedApp(packageName)
            LockAccessibilityService.currentForegroundPackage = packageName
            hideOverlayForTemporaryPackage(expanded, isCall = false)
        }
    }

    private fun launchEmergencyDialer() {
        val intent = Intent("com.android.phone.EmergencyDialer.DIAL").apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val fallbackIntent = Intent(Intent.ACTION_DIAL, Uri.parse("tel:112")).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val targetIntent = if (intent.resolveActivity(packageManager) != null) intent else fallbackIntent
        val dialerPackages = buildSet {
            targetIntent.resolveActivity(packageManager)?.packageName?.let { add(it) }
            getSystemService(TelecomManager::class.java)?.defaultDialerPackage?.let { add(it) }
            add("com.android.phone")
            add("com.samsung.android.dialer")
            add("com.samsung.android.incallui")
            add("com.google.android.dialer")
            add("com.android.server.telecom")
        }
        // 긴급 통화 화면이 실제로 열렸을 때만 오버레이를 숨긴다. 실행이 실패하면 잠금을 그대로 둔다.
        val started = runCatching { startActivity(targetIntent) }.isSuccess
        if (LockStabilitySafety.shouldHideOverlayAfterEmergencyDialerLaunch(started)) {
            publishDialerLaunch(targetIntent)
            hideOverlayForTemporaryPackage(dialerPackages, isCall = true)
        }
    }

    private fun appLabel(pkg: String): String =
        runCatching { packageManager.getApplicationLabel(packageManager.getApplicationInfo(pkg, 0)).toString() }.getOrDefault(pkg)

    /** 전화: the dialer, always reachable while locked (hidden like a call, so the lock comes back after). */
    private fun launchPhoneApp() {
        val intent = Intent(Intent.ACTION_DIAL).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        val packages = buildSet {
            intent.resolveActivity(packageManager)?.packageName?.let { add(it) }
            getSystemService(TelecomManager::class.java)?.defaultDialerPackage?.let { add(it) }
            add("com.android.server.telecom")
            add("com.samsung.android.incallui")
        }
        val started = runCatching { startActivity(intent) }.isSuccess
        if (LockStabilitySafety.shouldHideOverlayAfterEmergencyDialerLaunch(started)) {
            publishDialerLaunch(intent)
            hideOverlayForTemporaryPackage(packages, isCall = true)
        }
    }

    /**
     * Like an allowed app's launch: the dialer is in front now, and the launcher frame on the way there is a
     * transition, not HOME (a dialer is no call any more, so nothing else keeps that frame from restoring).
     */
    private fun publishDialerLaunch(intent: Intent) {
        val dialerPackage = LockStabilitySafety.dialerLaunchPackage(
            resolvedPackage = intent.resolveActivity(packageManager)?.packageName,
            defaultDialerPackage = getSystemService(TelecomManager::class.java)?.defaultDialerPackage,
        ) ?: return
        AllowedAppSessionTracker.startLaunchGrace(dialerPackage)
        LockAccessibilityService.currentForegroundPackage = dialerPackage
    }

    /** 알람: the clock app's alarm list, always reachable while locked. */
    private fun launchAlarmApp() {
        val intent = Intent(android.provider.AlarmClock.ACTION_SHOW_ALARMS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        val target = intent.resolveActivity(packageManager)?.packageName ?: return
        val started = runCatching { startActivity(intent) }.isSuccess
        if (LockSafetyDecisions.shouldPublishForegroundPackage(started)) {
            AllowedAppSessionTracker.enterAllowedApp(target)
            LockAccessibilityService.currentForegroundPackage = target
            hideOverlayForTemporaryPackage(setOf(target), isCall = false)
        }
    }

    private fun queryForegroundPackage(): String? =
        AppUsageCalculator.queryForegroundPackage(this, lookbackMs = 3_000L)

    override fun onTaskRemoved(rootIntent: Intent?) {
        super.onTaskRemoved(rootIntent)
        // 통화 중 '모두 닫기' 등으로 태스크가 제거돼도 활성 잠금이 남아 있으면 즉시 잠금 서비스 재기동!
        val timer = currentTimerState.value
        if (timer != null && timer.isActive()) {
            val restartIntent = Intent(applicationContext, LockScreenService::class.java)
            runCatching { startForegroundService(restartIntent) }
        }
    }

    override fun onDestroy() {
        AllowedAppSessionTracker.onRequestImmediateOverlayRestore = null
        AllowedAppSessionTracker.reset()
        watchReturnJob?.cancel()
        shizukuWatchdogJob?.cancel()
        shizukuWatchdogJob = null
        currentTemporaryAllowedPackages = emptySet()
        tempAllowGraceUntilMs = 0L
        isPhoneCallActive = false
        isLockOverlayActive = false
        isOverlayCurrentlyVisible = false
        ringSafetyJob?.cancel()
        FriendAlarmLive.setLockOverlayShowing(this, false)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            (callStateCallbackApi31 as? TelephonyCallback)?.let { cb ->
                runCatching { telephonyManager?.unregisterTelephonyCallback(cb) }
            }
            callStateCallbackApi31 = null
        } else {
            @Suppress("DEPRECATION")
            legacyPhoneListener?.let { l ->
                runCatching { telephonyManager?.listen(l, android.telephony.PhoneStateListener.LISTEN_NONE) }
            }
            legacyPhoneListener = null
        }
        displayManager.unregisterDisplayListener(displayListener)
        overlayView?.let { view ->
            runCatching { windowManager.removeViewImmediate(view) }
        }
        overlayView = null
        super.onDestroy()
    }

    companion object {
        const val ACTION_RESTORE_OVERLAY = "pony.tothemoon.focusguard.ACTION_RESTORE_OVERLAY"
        const val ACTION_ALLOW_FRIEND_ALARM_RING = "pony.tothemoon.focusguard.ACTION_ALLOW_FRIEND_ALARM_RING"
        const val ACTION_ALLOW_CALL_OVERLAY = "pony.tothemoon.focusguard.ACTION_ALLOW_CALL_OVERLAY"
        const val ACTION_ALLOW_SYSTEM_PACKAGE_OVERLAY = "pony.tothemoon.focusguard.ACTION_ALLOW_SYSTEM_PACKAGE_OVERLAY"
        const val EXTRA_SYSTEM_PACKAGE = "extra_system_package"
        private const val SYSTEM_PACKAGE_REFRESH_MS = 30_000L

        @Volatile
        var currentTemporaryAllowedPackages: Set<String> = emptySet()

        @Volatile
        var tempAllowGraceUntilMs: Long = 0L

        @Volatile
        var isPhoneCallActive: Boolean = false

        @Volatile
        var isLockOverlayActive: Boolean = false

        @Volatile
        var isOverlayCurrentlyVisible: Boolean = false

        val CALL_OVERLAY_PACKAGES = setOf(
            "com.android.phone",
            "com.samsung.android.dialer",
            "com.samsung.android.incallui",
            "com.android.incallui",
            "com.android.dialer",
            "com.google.android.dialer",
            "com.android.server.telecom",
        )

        private val ALLOWED_INPUT_AND_CALL_PACKAGES = setOf(
            "com.android.phone",
            "com.samsung.android.dialer",
            "com.samsung.android.incallui",
            "com.android.incallui",
            "com.android.dialer",
            "com.google.android.dialer",
            "com.android.server.telecom",
            "com.android.systemui",
            "com.sec.android.app.clockpackage",
            "com.google.android.deskclock",
            "com.samsung.android.globalactions",
            "com.samsung.android.sidekey",
            "android",
        )

        fun requestRestoreOverlay(context: Context) {
            val intent = Intent(context, LockScreenService::class.java).apply {
                action = ACTION_RESTORE_OVERLAY
            }
            runCatching {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    ContextCompat.startForegroundService(context, intent)
                } else {
                    context.startService(intent)
                }
            }
        }

        fun requestAllowCallOverlay(context: Context, packageName: String? = null) {
            val intent = Intent(context, LockScreenService::class.java).apply {
                action = ACTION_ALLOW_CALL_OVERLAY
                packageName?.let { putExtra(EXTRA_SYSTEM_PACKAGE, it) }
            }
            runCatching {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    ContextCompat.startForegroundService(context, intent)
                } else {
                    context.startService(intent)
                }
            }
        }

        fun requestAllowSystemPackageOverlay(context: Context, packageName: String) {
            val intent = Intent(context, LockScreenService::class.java).apply {
                action = ACTION_ALLOW_SYSTEM_PACKAGE_OVERLAY
                putExtra(EXTRA_SYSTEM_PACKAGE, packageName)
            }
            runCatching {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    ContextCompat.startForegroundService(context, intent)
                } else {
                    context.startService(intent)
                }
            }
        }
    }
}

private val AUTO_STUDY_QUOTES = listOf(
    "지금의 1시간이 내일의 격차를 만듭니다.",
    "깊은 몰입은 가장 조용한 곳에서 시작됩니다.",
    "오늘 끝까지 해낸 집중이 나를 단단하게 만듭니다.",
    "방해받지 않는 시간은 스스로 지켜내는 것입니다.",
    "잠깐의 딴짓을 참아낸 순간 실력이 쌓입니다.",
    "남들이 쉴 때 집중하는 사람이 결국 이깁니다.",
)

/**
 * 긴급 통화 옆의 대기형 비상 해제. 길게 누르면(1.2초) 30분 대기가 시작되고, 대기가 끝나면
 * 해제할 수 있다. 대기 중에는 언제든 취소할 수 있다. 긴급 통화는 항상 그대로 열려 있다.
 */
@Composable
private fun EmergencyActions(
    timer: TimerInfo,
    onEmergencyCall: () -> Unit,
    onBeginEmergencyWait: () -> Unit,
    onCancelEmergencyWait: () -> Unit,
    onEmergencyUnlock: () -> Unit,
    fontSizeSp: Int,
    horizontalPaddingDp: Int,
    verticalPaddingDp: Int,
) {
    var state by remember(timer.emergencyWait) { mutableStateOf<EmergencyUnlockState>(EmergencyUnlockState.Idle) }
    LaunchedEffect(timer.emergencyWait) {
        while (true) {
            state = EmergencyUnlockPolicy.stateOf(
                timer.emergencyWait,
                System.currentTimeMillis(),
                android.os.SystemClock.elapsedRealtime(),
                BootSession.currentBootCount,
            )
            if (timer.emergencyWait == null || state == EmergencyUnlockState.Ready) break
            delay(1_000L)
        }
    }

    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        LiquidGlassPill(
            active = false,
            onClick = onEmergencyCall,
        ) {
            Text(
                text = "긴급 통화",
                color = FocusColors.TextSecondary,
                fontSize = fontSizeSp.sp,
                fontWeight = FontWeight.Medium,
                modifier = Modifier.padding(horizontal = horizontalPaddingDp.dp, vertical = verticalPaddingDp.dp),
            )
        }
        Spacer(modifier = Modifier.height(10.dp))
        when (val current = state) {
            EmergencyUnlockState.Idle -> {
                var pressed by remember { mutableStateOf(false) }
                Text(
                    text = if (pressed) "계속 누르세요…" else "비상 해제 (1.2초 길게 누르기)",
                    color = FocusColors.TextSecondary,
                    fontSize = (fontSizeSp - 1).sp,
                    modifier = Modifier
                        .pointerInput(Unit) {
                            detectTapGestures(
                                onPress = {
                                    pressed = true
                                    val startMs = android.os.SystemClock.uptimeMillis()
                                    val released = withTimeoutOrNull(EmergencyUnlockPolicy.HOLD_MS) { tryAwaitRelease() }
                                    val heldMs = if (released == null) {
                                        EmergencyUnlockPolicy.HOLD_MS
                                    } else {
                                        android.os.SystemClock.uptimeMillis() - startMs
                                    }
                                    pressed = false
                                    if (EmergencyUnlockPolicy.isHoldComplete(heldMs)) onBeginEmergencyWait()
                                },
                            )
                        }
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                )
            }
            is EmergencyUnlockState.Waiting -> {
                val sec = (current.remainingMs / 1000L).coerceAtLeast(0L)
                Text(
                    text = String.format("비상 해제까지 %02d:%02d · 눌러서 취소", sec / 60, sec % 60),
                    color = FocusColors.TextSecondary,
                    fontSize = (fontSizeSp - 1).sp,
                    modifier = Modifier
                        .clickable(onClick = onCancelEmergencyWait)
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                )
            }
            EmergencyUnlockState.Ready -> {
                Text(
                    text = "지금 해제하기 (이번 세션은 중단으로 기록돼요)",
                    color = FocusColors.PureWhite,
                    fontSize = (fontSizeSp - 1).sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier
                        .clickable(onClick = onEmergencyUnlock)
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                )
            }
        }
    }
}

@Composable
private fun LiquidGlassLockOverlay(
    timer: TimerInfo,
    settings: AppSettingsSnapshot,
    onEmergencyCall: () -> Unit,
    onBeginEmergencyWait: () -> Unit,
    onCancelEmergencyWait: () -> Unit,
    onEmergencyUnlock: () -> Unit,
    onLaunchAllowedApp: (String) -> Unit,
    onAdvancePomodoroPhase: (TimerInfo) -> Unit,
    onRecordCompletion: () -> Unit,
    onDismissCompletion: () -> Unit,
    face: LockFaceInputs,
) {
    val context = LocalContext.current
    val powerManager = remember(context) {
        context.getSystemService(Context.POWER_SERVICE) as? android.os.PowerManager
    }
    var remainingMs by remember(timer) { mutableLongStateOf(timer.remainingMillis()) }
    var isCompleted by remember(timer.startWallTimeMs, timer.pomoCurrentRound, timer.pomoIsBreakPhase) { mutableStateOf(false) }

    LaunchedEffect(timer) {
        while (true) {
            val isInteractive = powerManager?.isInteractive == true
            if (LockSafetyDecisions.shouldUpdateOverlay(isInteractive)) {
                val left = timer.remainingMillis()
                remainingMs = left
                if (left <= 0L) {
                if (timer.isPomodoro) {
                    if (!timer.pomoIsBreakPhase && timer.pomoCurrentRound < timer.pomoTotalRounds) {
                        // 집중 완료 -> 휴식 시간(자유 사용 + 상단 플로팅 배너)으로 자동 전환!
                        val breakTimer = timer.copy(
                            startWallTimeMs = System.currentTimeMillis(),
                            startElapsedRealtimeMs = android.os.SystemClock.elapsedRealtime(),
                            durationMs = timer.pomoBreakMinutes.coerceAtLeast(1) * 60_000L,
                            pomoIsBreakPhase = true,
                            checkpoint = null,
                        )
                        onAdvancePomodoroPhase(breakTimer)
                        break
                    } else if (timer.pomoIsBreakPhase) {
                        // 휴식 완료 -> 다음 라운드 집중 시간(전체 화면 잠금)으로 자동 복귀!
                        val nextFocus = timer.copy(
                            startWallTimeMs = System.currentTimeMillis(),
                            startElapsedRealtimeMs = android.os.SystemClock.elapsedRealtime(),
                            durationMs = timer.pomoFocusMinutes.coerceAtLeast(1) * 60_000L,
                            pomoCurrentRound = timer.pomoCurrentRound + 1,
                            pomoIsBreakPhase = false,
                            checkpoint = null,
                        )
                        onAdvancePomodoroPhase(nextFocus)
                        break
                    }
                }
                if (!isCompleted) {
                    isCompleted = true
                    onRecordCompletion()
                }
                break
                }
            }
            delay(LockSafetyDecisions.overlayPollingIntervalMs(isInteractive))
        }
    }

    // 뽀모도로 휴식 시간: 화면 상단에 심플하게 떠 있는 플로팅 휴식 타이머 (아래 모든 앱 자유 사용 가능!)
    if (timer.isPomodoro && timer.pomoIsBreakPhase && !isCompleted) {
        val breakSec = (remainingMs / 1000L).coerceAtLeast(0L)
        val breakText = String.format("%02d:%02d", breakSec / 60, breakSec % 60)
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(999.dp))
                .background(Color(0xE8171A22))
                .padding(horizontal = 18.dp, vertical = 10.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(FocusColors.AccentBlue),
                )
                Text(
                    text = "휴식 시간  $breakText  (${timer.pomoCurrentRound}/${timer.pomoTotalRounds})",
                    color = FocusColors.PureWhite,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                )
            }
        }
        return
    }

    val durationMs = timer.durationMs.coerceAtLeast(1000L)
    val elapsedMs = (durationMs - remainingMs).coerceIn(0L, durationMs)
    val rawProgress = (elapsedMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
    val animatedProgress by androidx.compose.animation.core.animateFloatAsState(
        targetValue = rawProgress,
        animationSpec = androidx.compose.animation.core.tween(
            durationMillis = 120,
            easing = androidx.compose.animation.core.LinearEasing,
        ),
        label = "lock_ring_smooth",
    )
    val progressPct = (rawProgress * 100).toInt()
    val elapsedSec = (elapsedMs / 1000L).toInt()
    val elapsedMinutes = (elapsedMs / 60_000L).toInt()
    val elapsedLabel = if (elapsedMinutes == 0) "${elapsedSec}초 집중 중" else "${elapsedMinutes}분 집중 중"

    val totalSec = (remainingMs / 1000L).coerceAtLeast(0L)
    val timeText = String.format("%02d:%02d:%02d", totalSec / 3600, (totalSec % 3600) / 60, totalSec % 60)
    val currentClock = remember(totalSec / 30) {
        LocalTime.now().format(DateTimeFormatter.ofPattern("HH:mm"))
    }

    val startQuoteIdx = remember(timer) { kotlin.random.Random.nextInt(DEEPOFF_QUOTES.size) }
    val quoteStep = (elapsedMs / 45_000L).toInt()
    val currentQuote = remember(startQuoteIdx, quoteStep) {
        DEEPOFF_QUOTES[(startQuoteIdx + quoteStep) % DEEPOFF_QUOTES.size]
    }

    LiquidGlassBackdrop {
        androidx.compose.animation.Crossfade(
            targetState = isCompleted,
            animationSpec = androidx.compose.animation.core.tween(durationMillis = 650),
            label = "lock_to_complete",
        ) { finished ->
            if (finished) {
                val totalMins = (timer.durationMs / 60_000L).toInt().coerceAtLeast(1)
                val h = totalMins / 60
                val m = totalMins % 60
                val durText = when {
                    h > 0 && m > 0 -> "${h}시간 ${m}분"
                    h > 0 -> "${h}시간"
                    else -> "${m}분"
                }
                val cheerMessage = remember {
                    listOf(
                        "끝까지 자리를 지켜낸 오늘의 집중이 내일의 격차를 만듭니다.",
                        "유혹을 이겨내고 약속한 시간을 완주했습니다. 정말 수고했어요!",
                        "오늘 쌓아 올린 깊은 몰입이 당신을 한 걸음 더 성장시켰습니다.",
                    ).random()
                }
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 32.dp, vertical = 56.dp),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Box(
                        modifier = Modifier
                            .size(84.dp)
                            .clip(CircleShape)
                            .background(FocusColors.AccentBlue.copy(alpha = 0.22f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Default.Check,
                            contentDescription = "완료",
                            tint = FocusColors.AccentBlue,
                            modifier = Modifier.size(44.dp),
                        )
                    }
                    Spacer(modifier = Modifier.height(24.dp))
                    Text(
                        text = "정말 수고했어요!",
                        color = FocusColors.PureWhite,
                        fontSize = 28.sp,
                        fontWeight = FontWeight.Bold,
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = "$durText 집중 완료",
                        color = FocusColors.AccentBlue,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Spacer(modifier = Modifier.height(18.dp))
                    Text(
                        text = cheerMessage,
                        color = FocusColors.SilverGlow,
                        fontSize = 15.sp,
                        textAlign = TextAlign.Center,
                        lineHeight = 23.sp,
                    )
                    Spacer(modifier = Modifier.height(42.dp))
                    LiquidGlassPill(
                        active = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(54.dp),
                        onClick = onDismissCompletion,
                    ) {
                        Text(
                            text = "확인",
                            color = FocusColors.PureWhite,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.align(Alignment.Center),
                        )
                    }
                }
            } else {
                DeepOffLockFace(
                    timer = timer,
                    remainingMs = remainingMs,
                    line = currentQuote.text,
                    face = face,
                    onEmergencyCall = onEmergencyCall,
                    onBeginEmergencyWait = onBeginEmergencyWait,
                    onCancelEmergencyWait = onCancelEmergencyWait,
                    onEmergencyUnlock = onEmergencyUnlock,
                    onLaunchAllowedApp = onLaunchAllowedApp,
                )
            }
        }
    }
}

/** What the redesigned lock face needs besides the timer. */
internal data class LockFaceInputs(
    val characterVariant: Int,
    val emergency: pony.tothemoon.core.safety.EmergencyUnlockSettings,
    val usage: pony.tothemoon.core.usage.UsageSnapshot,
    val openApps: List<pony.tothemoon.focusguard.ui.screens.SheetApp>,
    val onPhone: () -> Unit,
    val onAlarm: () -> Unit,
)

/** The lock and emergency-wait screens (lock.html, emergency-wait.html) on the running timer. */
@Composable
private fun DeepOffLockFace(
    timer: TimerInfo,
    remainingMs: Long,
    line: String,
    face: LockFaceInputs,
    onEmergencyCall: () -> Unit,
    onBeginEmergencyWait: () -> Unit,
    onCancelEmergencyWait: () -> Unit,
    onEmergencyUnlock: () -> Unit,
    onLaunchAllowedApp: (String) -> Unit,
) {
    var state by remember(timer.emergencyWait) { mutableStateOf<EmergencyUnlockState>(EmergencyUnlockState.Idle) }
    LaunchedEffect(timer.emergencyWait) {
        while (true) {
            state = EmergencyUnlockPolicy.stateOf(
                timer.emergencyWait,
                System.currentTimeMillis(),
                android.os.SystemClock.elapsedRealtime(),
                BootSession.currentBootCount,
            )
            if (timer.emergencyWait == null || state == EmergencyUnlockState.Ready) break
            delay(1_000L)
        }
    }
    val now = LocalTime.now()
    val usage = face.usage
    val today = (usage.totalMs / 60_000L).toInt()
    pony.tothemoon.focusguard.ui.screens.LockOverlayScreen(
        model = pony.tothemoon.focusguard.ui.screens.LockScreenModel(
            characterVariant = face.characterVariant,
            remainingMs = remainingMs,
            totalMs = timer.durationMs,
            // From the timer at one instant: a 1 s-old remainingMs (or whole seconds) could read a minute early.
            endClock = System.currentTimeMillis().let { nowMs ->
                pony.tothemoon.focusguard.ui.screens.model.KoreanText.lockEnd(nowMs, timer.remainingMillis(nowWallMs = nowMs), java.time.ZoneId.systemDefault())
            },
            line = line,
            control = pony.tothemoon.focusguard.ui.screens.model.LockOverlayDisplay.control(face.emergency),
            waitMinutes = face.emergency.waitMinutes,
            emergency = state,
            hourly = usage.hourlyMinutes.takeIf { usage.accessGranted },
            todayMinutes = today,
            vsYesterdayMinutes = if (usage.accessGranted && usage.yesterdayTotalMs != null) today - (usage.yesterdaySameTimeMs / 60_000L).toInt() else null,
            openApps = face.openApps,
            nowHour = now.hour,
        ),
        onAlwaysOpen = {
            when (it) {
                pony.tothemoon.focusguard.ui.screens.model.AlwaysOpen.EMERGENCY_CALL -> onEmergencyCall()
                pony.tothemoon.focusguard.ui.screens.model.AlwaysOpen.PHONE -> face.onPhone()
                pony.tothemoon.focusguard.ui.screens.model.AlwaysOpen.ALARM -> face.onAlarm()
            }
        },
        onOpenApp = onLaunchAllowedApp,
        onBeginWait = onBeginEmergencyWait,
        onCancelWait = onCancelEmergencyWait,
        onUnlock = onEmergencyUnlock,
    )
}
