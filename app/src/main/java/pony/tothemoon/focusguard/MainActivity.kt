package pony.tothemoon.focusguard

import android.Manifest
import android.content.Intent
import android.os.Bundle
import android.content.pm.PackageManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.launch
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.EventRepeat
import androidx.compose.material.icons.rounded.Group
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import dagger.hilt.android.AndroidEntryPoint
import pony.tothemoon.core.safety.LockSafetyDecisions
import pony.tothemoon.feature.timer.service.LockController
import pony.tothemoon.focusguard.ui.AuthGateScreen
import pony.tothemoon.focusguard.ui.BlockTab
import pony.tothemoon.focusguard.ui.DeepOffOnboardingScreen
import pony.tothemoon.focusguard.ui.DumbPhoneHomeScreen
import pony.tothemoon.focusguard.ui.FocusGuardProTheme
import pony.tothemoon.focusguard.ui.screens.DebugLaunch
import pony.tothemoon.focusguard.ui.screens.DeepOffAppShell
import pony.tothemoon.focusguard.ui.screens.ScreensViewModel
import pony.tothemoon.focusguard.ui.theme.ThemeMode
import pony.tothemoon.focusguard.ui.theme.ThemeSettings
import pony.tothemoon.core.datastore.AppSettingPreference
import javax.inject.Inject
import pony.tothemoon.focusguard.ui.ImmediateLockTab
import pony.tothemoon.focusguard.ui.LiquidGlassBackdrop
import pony.tothemoon.focusguard.ui.LiquidGlassCard
import pony.tothemoon.focusguard.ui.LocalContentBackdrop
import pony.tothemoon.focusguard.ui.LocalDeepOffPalette
import pony.tothemoon.focusguard.ui.TabularTextStyle
import pony.tothemoon.focusguard.ui.LocalIsLandscapeLayout
import pony.tothemoon.focusguard.ui.ProtectionSettingsTab
import pony.tothemoon.focusguard.ui.ReservedLockTab
import pony.tothemoon.focusguard.ui.SlidingLiquidGlassDroplet
import pony.tothemoon.focusguard.ui.StatsTab
import pony.tothemoon.focusguard.ui.WhatsNewShowcaseDialog
import pony.tothemoon.focusguard.ui.layerBackdrop
import pony.tothemoon.focusguard.ui.rememberLayerBackdrop

private data class NavTabItem(
    val id: Int,
    val label: String,
    val icon: ImageVector,
)

@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    private val viewModel: MainViewModel by viewModels()
    private val screensViewModel: ScreensViewModel by viewModels()

    /** Debug builds only: open a given screen (and theme, sample data) for screenshots. */
    private var debugLaunch by mutableStateOf<DebugLaunch?>(null)

    @Inject
    lateinit var appSettingPreference: AppSettingPreference
    @javax.inject.Inject lateinit var usageRepository: pony.tothemoon.core.usage.UsageRepository
    private var blockReasonDialog by mutableStateOf<String?>(null)
    /** The app app-lock just sent back (its package), shown on [AppBlockedScreen] until 확인. */
    private var blockedAppPackage by mutableStateOf<String?>(null)

    private fun appLabelOf(pkg: String): String? = runCatching {
        packageManager.getApplicationLabel(packageManager.getApplicationInfo(pkg, 0)).toString()
    }.getOrNull()

    /** 긴급전화 · 전화 · 알람 from the app-lock block screen (app lock never blocks these apps). */
    private fun openAlwaysOpen(item: pony.tothemoon.focusguard.ui.screens.model.AlwaysOpen) {
        val intent = when (item) {
            pony.tothemoon.focusguard.ui.screens.model.AlwaysOpen.EMERGENCY_CALL ->
                Intent("com.android.phone.EmergencyDialer.DIAL").takeIf { it.resolveActivity(packageManager) != null }
                    ?: Intent(Intent.ACTION_DIAL, android.net.Uri.parse("tel:112"))
            pony.tothemoon.focusguard.ui.screens.model.AlwaysOpen.PHONE -> Intent(Intent.ACTION_DIAL)
            pony.tothemoon.focusguard.ui.screens.model.AlwaysOpen.ALARM -> Intent(android.provider.AlarmClock.ACTION_SHOW_ALARMS)
        }
        runCatching { startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        if (BuildConfig.DEBUG) DebugLaunch.from(intent)?.let { debugLaunch = it }
        intent.getStringExtra(LockController.EXTRA_BLOCK_REASON)?.let {
            blockReasonDialog = it
        }
        intent.getStringExtra(LockController.EXTRA_BLOCKED_PACKAGE)?.let { blockedAppPackage = it }
    }

    override fun onStart() {
        super.onStart()
        // "Now" friend alarms ring right away only while this UI is showing; also catch up on scheduled ones.
        pony.tothemoon.core.friendalarm.FriendAlarmLive.setAppUiVisible(this, true)
        lifecycleScope.launch(kotlinx.coroutines.Dispatchers.IO) {
            runCatching { pony.tothemoon.core.friendalarm.FriendAlarmCoordinator.sync(applicationContext) }
        }
    }

    override fun onStop() {
        pony.tothemoon.core.friendalarm.FriendAlarmLive.setAppUiVisible(this, false)
        super.onStop()
    }

    override fun onResume() {
        super.onResume()
        viewModel.refreshPermissions()
        viewModel.refreshTodayAppUsage()
        viewModel.ensureActiveLockRestored()
        // 앱이 보이는 동안에만 사용 시간을 1분 간격으로 갱신한다(백그라운드 폴링 없음).
        usageRepository.setVisible(true)
    }

    override fun onPause() {
        usageRepository.setVisible(false)
        super.onPause()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU) {
            if (androidx.core.content.ContextCompat.checkSelfPermission(
                    this,
                    android.Manifest.permission.POST_NOTIFICATIONS,
                ) != android.content.pm.PackageManager.PERMISSION_GRANTED
            ) {
                requestPermissions(arrayOf(android.Manifest.permission.POST_NOTIFICATIONS), 9101)
            }
        }
        val freshLaunch = pony.tothemoon.focusguard.ui.screens.model.AppBlockScreen.showFromLaunch(
            restored = savedInstanceState != null,
            launchedFromHistory = (intent?.flags ?: 0) and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY != 0,
        )
        if (freshLaunch) {
            intent?.getStringExtra(LockController.EXTRA_BLOCK_REASON)?.let {
                blockReasonDialog = it
            }
            intent?.getStringExtra(LockController.EXTRA_BLOCKED_PACKAGE)?.let { blockedAppPackage = it }
        }
        if (BuildConfig.DEBUG) debugLaunch = DebugLaunch.from(intent)

        setContent {
            val state by viewModel.uiState.collectAsState()
            val updateState by viewModel.updateState.collectAsState()
            val darkThemeEnabled by viewModel.darkThemeEnabled.collectAsState()
            val currentUser by viewModel.currentUser.collectAsState()
            val authLoading by viewModel.authLoading.collectAsState()
            val authError by viewModel.authError.collectAsState()
            val authInfoMessage by viewModel.authInfoMessage.collectAsState()
            val emailVerificationSent by viewModel.emailVerificationSent.collectAsState()
            val verificationMailSent by viewModel.verificationMailSent.collectAsState()
            val myFriendCode by viewModel.myFriendCode.collectAsState()
            val myUsername by viewModel.myUsername.collectAsState()
            val leaderboardEntries by viewModel.leaderboardEntries.collectAsState()
            val sentAlarms by viewModel.sentAlarms.collectAsState()
            val incomingFriendRequests by viewModel.incomingFriendRequests.collectAsState()
            val leaderboardLoading by viewModel.leaderboardLoading.collectAsState()
            val leaderboardStatus by viewModel.leaderboardStatus.collectAsState()
            val shouldShowWhatsNew by viewModel.shouldShowWhatsNew.collectAsState()
            val whatsNewSlides by viewModel.whatsNewSlides.collectAsState()

            val themeSettings by appSettingPreference.themeSettingsFlow.collectAsState(
                initial = ThemeSettings(mode = if (darkThemeEnabled) ThemeMode.DARK else ThemeMode.LIGHT),
            )
            FocusGuardProTheme(settings = themeSettings) {
                val palette = LocalDeepOffPalette.current
                var selectedTab by rememberSaveable { mutableIntStateOf(0) }
                val termsPrefs = remember { getSharedPreferences("deepoff_terms_prefs", MODE_PRIVATE) }
                var onboardingCompleted by remember {
                    mutableStateOf(
                        termsPrefs.getBoolean("onboarding_completed_v1", false) &&
                            termsPrefs.getBoolean("terms_accepted_v1", false),
                    )
                }

                val tabs = remember {
                    listOf(
                        NavTabItem(0, "잠금", Icons.Rounded.Lock),
                        NavTabItem(1, "예약", Icons.Rounded.EventRepeat),
                        NavTabItem(2, "차단", Icons.Rounded.Shield),
                        NavTabItem(3, "통계", Icons.Rounded.BarChart),
                        NavTabItem(4, "친구", Icons.Rounded.Group),
                        NavTabItem(5, "설정", Icons.Rounded.Settings),
                    )
                }

                LiquidGlassBackdrop {
                    when {
                        !onboardingCompleted && debugLaunch?.sample != true -> {
                            DeepOffOnboardingScreen(
                                hasUsageStatsPermission = state.permissions.usageStats,
                                onComplete = {
                                    requestReadPhoneStatePermissionIfNeeded()
                                    termsPrefs.edit()
                                        .putBoolean("onboarding_completed_v1", true)
                                        .putBoolean("terms_accepted_v1", true)
                                        .apply()
                                    onboardingCompleted = true
                                    viewModel.seedDefaultAllowedAppsForNewUser()
                                    viewModel.refreshPermissions()
                                    viewModel.refreshTodayAppUsage()
                                },
                                onDeclineAndExit = { finish() },
                            )
                        }

                        currentUser == null && debugLaunch?.sample != true -> {
                            AuthGateScreen(
                                isLoading = authLoading,
                                errorMessage = authError,
                                infoMessage = authInfoMessage,
                                emailVerificationSent = emailVerificationSent,
                                verificationMailSent = verificationMailSent,
                                initialLoginId = viewModel.savedLoginId,
                                initialKeepLoggedIn = viewModel.initialKeepLoggedIn,
                                onGoogleSignIn = { keep -> viewModel.signInWithGoogle(this@MainActivity, keep) },
                                onSignIn = { email, pw, keep -> viewModel.signInWithEmail(email, pw, keep) },
                                onRequestEmailVerification = { id, email, pw, keep -> viewModel.requestEmailVerificationSignUp(id, email, pw, keep) },
                                onResendEmailVerification = { viewModel.resendEmailVerification() },
                                onConfirmEmailVerification = { keep -> viewModel.confirmEmailVerificationAndFinish(keep) },
                                onCancelEmailVerification = { viewModel.signOut() },
                                onPasswordReset = { idOrEmail -> viewModel.sendPasswordReset(idOrEmail) },
                                onClearError = { viewModel.clearAuthError() },
                            )
                        }

                        state.settings.dumbPhoneModeEnabled -> {
                            DumbPhoneHomeScreen(
                                state = state,
                                onExitDumbPhone = { viewModel.setDumbPhoneMode(false) },
                            )
                        }

                        else -> {
                            DeepOffAppShell(viewModel, screensViewModel, debugLaunch)
                        }
                    }

                    // What's New 쇼케이스 다이얼로그 (원격 showWhatsNew == true 일 때만 표시)
                    val whatsNewInfo = updateState.latestInfo
                    if (shouldShowWhatsNew &&
                        whatsNewInfo != null &&
                        whatsNewInfo.showWhatsNew &&
                        onboardingCompleted &&
                        currentUser != null &&
                        !updateState.isServicePaused &&
                        !updateState.isForceUpdateRequired
                    ) {
                        WhatsNewShowcaseDialog(
                            versionName = whatsNewInfo.versionName.takeIf { it.isNotBlank() }
                                ?: BuildConfig.VERSION_NAME,
                            slides = whatsNewSlides,
                            onDismiss = { viewModel.dismissWhatsNew() },
                        )
                    }

                    // 관리자 원격 제어: 서비스 일시 중단 (최우선 차단)
                    if (updateState.isServicePaused) {
                        AlertDialog(
                            onDismissRequest = {},
                            properties = DialogProperties(
                                dismissOnBackPress = false,
                                dismissOnClickOutside = false,
                            ),
                            containerColor = palette.surface,
                            title = {
                                Text(
                                    text = updateState.pauseTitle.ifBlank { "DeepOff 서비스 일시 중단 안내" },
                                    color = palette.textPrimary,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 17.sp,
                                )
                            },
                            text = {
                                Text(
                                    text = updateState.pauseMessage.ifBlank {
                                        "관리자 점검 및 패치 작업으로 인해 DeepOff 서비스가 잠시 중단되었습니다.\n잠시 후 다시 확인해 주세요."
                                    },
                                    color = palette.textSecondary,
                                    fontSize = 13.5.sp,
                                    lineHeight = 20.sp,
                                )
                            },
                            confirmButton = {
                                Button(
                                    onClick = { viewModel.checkForAppUpdate(silent = false) },
                                    enabled = !updateState.isChecking,
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = palette.accent,
                                        contentColor = palette.onAccent,
                                    ),
                                ) {
                                    Text(
                                        text = if (updateState.isChecking) "확인 중..." else "상태 다시 확인",
                                        fontWeight = FontWeight.Bold,
                                    )
                                }
                            },
                        )
                    } else if (updateState.isForceUpdateRequired && updateState.latestInfo != null) {
                        val latest = updateState.latestInfo!!
                        androidx.compose.runtime.LaunchedEffect(latest.versionCode) {
                            if (!updateState.isDownloading && updateState.errorMessage == null) {
                                viewModel.startApkUpdateDownload(this@MainActivity)
                            }
                        }
                        AlertDialog(
                            onDismissRequest = {},
                            properties = DialogProperties(
                                dismissOnBackPress = false,
                                dismissOnClickOutside = false,
                            ),
                            containerColor = palette.surface,
                            title = {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        text = "필수 업데이트",
                                        color = palette.textPrimary,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 18.sp,
                                    )
                                    Text(
                                        text = "v${latest.versionName}",
                                        style = TabularTextStyle,
                                        color = palette.accent,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Bold,
                                    )
                                }
                            },
                            text = {
                                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                    if (updateState.errorMessage != null) {
                                        Text(
                                            text = updateState.errorMessage!!,
                                            color = palette.danger,
                                            fontSize = 12.5.sp,
                                        )
                                    } else {
                                        Text(
                                            text = if (updateState.isDownloading) {
                                                "다운로드 중... ${updateState.downloadProgress}%"
                                            } else {
                                                "업데이트를 준비하고 있습니다..."
                                            },
                                            style = TabularTextStyle,
                                            color = palette.textSecondary,
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.Medium,
                                        )
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(6.dp)
                                                .clip(RoundedCornerShape(999.dp))
                                                .background(palette.surfaceElevated),
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .fillMaxWidth((updateState.downloadProgress / 100f).coerceIn(0.05f, 1f))
                                                    .fillMaxHeight()
                                                    .clip(RoundedCornerShape(999.dp))
                                                    .background(palette.accent),
                                            )
                                        }
                                    }
                                }
                            },
                            confirmButton = {
                                if (!updateState.isDownloading) {
                                    Button(
                                        onClick = { viewModel.startApkUpdateDownload(this@MainActivity) },
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = palette.accent,
                                            contentColor = palette.onAccent,
                                        ),
                                    ) {
                                        Text(
                                            text = if (updateState.errorMessage != null) "다시 시도" else "설치",
                                            fontWeight = FontWeight.Bold,
                                        )
                                    }
                                }
                            },
                        )
                    }

                    // The lock ended while the block screen was up: nothing is blocked any more.
                    var sawLock by remember(blockedAppPackage) { mutableStateOf(false) }
                    LaunchedEffect(blockedAppPackage, state.activeTimer) {
                        if (state.activeTimer != null) sawLock = true else if (sawLock) blockedAppPackage = null
                    }
                    blockedAppPackage?.let { pkg ->
                        val timer = state.activeTimer
                        val model = remember(pkg, timer) {
                            val nowMs = System.currentTimeMillis()
                            pony.tothemoon.focusguard.ui.screens.model.AppBlockScreen.model(
                                packageName = pkg,
                                label = appLabelOf(pkg),
                                endLine = timer?.let {
                                    pony.tothemoon.focusguard.ui.screens.model.AppBlockScreen.endLine(
                                        nowMs, nowMs + it.remainingMillis(nowWallMs = nowMs), java.time.ZoneId.systemDefault(),
                                    )
                                },
                            )
                        }
                        androidx.compose.ui.window.Dialog(
                            onDismissRequest = { blockedAppPackage = null },
                            properties = androidx.compose.ui.window.DialogProperties(
                                usePlatformDefaultWidth = false,
                                decorFitsSystemWindows = false,
                            ),
                        ) {
                            pony.tothemoon.focusguard.ui.screens.AppBlockedScreen(
                                model = model,
                                onAlwaysOpen = { openAlwaysOpen(it); blockedAppPackage = null },
                                onDismiss = { blockedAppPackage = null },
                            )
                        }
                    }

                    blockReasonDialog?.let { reason ->
                        AlertDialog(
                            onDismissRequest = { blockReasonDialog = null },
                            containerColor = palette.surface,
                            title = {
                                Text(
                                    text = "접근이 차단되었습니다",
                                    color = palette.textPrimary,
                                    fontWeight = FontWeight.Bold,
                                )
                            },
                            text = { Text(reason, color = palette.textSecondary) },
                            confirmButton = {
                                Button(
                                    onClick = { blockReasonDialog = null },
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = palette.accent,
                                        contentColor = palette.onAccent,
                                    ),
                                ) {
                                    Text("확인", fontWeight = FontWeight.Bold)
                                }
                            },
                        )
                    }
                }
            }
        }
    }

    private fun requestReadPhoneStatePermissionIfNeeded() {
        val isGranted = ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.READ_PHONE_STATE,
        ) == PackageManager.PERMISSION_GRANTED
        if (LockSafetyDecisions.shouldRequestReadPhoneState(isGranted)) {
            requestPermissions(arrayOf(Manifest.permission.READ_PHONE_STATE), REQUEST_READ_PHONE_STATE)
        }
    }

    companion object {
        private const val REQUEST_READ_PHONE_STATE = 9102
    }
}
