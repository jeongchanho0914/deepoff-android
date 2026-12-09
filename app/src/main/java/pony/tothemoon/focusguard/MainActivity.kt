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
import pony.tothemoon.focusguard.ui.theme.ThemeMode
import pony.tothemoon.focusguard.ui.theme.ThemeSettings
import pony.tothemoon.core.datastore.AppSettingPreference
import javax.inject.Inject
import pony.tothemoon.focusguard.ui.FriendsLeaderboardScreen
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

    @Inject
    lateinit var appSettingPreference: AppSettingPreference
    @javax.inject.Inject lateinit var usageRepository: pony.tothemoon.core.usage.UsageRepository
    private var blockReasonDialog by mutableStateOf<String?>(null)

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        intent.getStringExtra(LockController.EXTRA_BLOCK_REASON)?.let {
            blockReasonDialog = it
        }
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
        intent?.getStringExtra(LockController.EXTRA_BLOCK_REASON)?.let {
            blockReasonDialog = it
        }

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
                        !onboardingCompleted -> {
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

                        currentUser == null -> {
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
                            val activeTabId = selectedTab.coerceIn(0, tabs.lastIndex)
                            BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                                val isLandscapeLayout = maxWidth >= 600.dp || maxWidth > maxHeight
                                CompositionLocalProvider(LocalIsLandscapeLayout provides isLandscapeLayout) {
                                    if (isLandscapeLayout) {
                                        // 가로모드 · 태블릿: 좌측 솔리드 6-탭 네비게이션 레일 (세로 스크롤 지원)
                                        Row(modifier = Modifier.fillMaxSize()) {
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxHeight()
                                                    .background(palette.surface)
                                                    .statusBarsPadding()
                                                    .navigationBarsPadding()
                                                    .displayCutoutPadding(),
                                            ) {
                                                Column(
                                                    modifier = Modifier
                                                        .width(76.dp)
                                                        .fillMaxHeight()
                                                        .verticalScroll(rememberScrollState())
                                                        .padding(vertical = 12.dp),
                                                    horizontalAlignment = Alignment.CenterHorizontally,
                                                    verticalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterVertically),
                                                ) {
                                                    tabs.forEach { tab ->
                                                        val isSelected = activeTabId == tab.id
                                                        Column(
                                                            modifier = Modifier
                                                                .fillMaxWidth()
                                                                .padding(horizontal = 8.dp)
                                                                .clip(RoundedCornerShape(12.dp))
                                                                .background(
                                                                    if (isSelected) palette.accentSoft else palette.surface,
                                                                )
                                                                .clickable(
                                                                    indication = null,
                                                                    interactionSource = remember { MutableInteractionSource() },
                                                                ) { selectedTab = tab.id }
                                                                .padding(vertical = 10.dp),
                                                            horizontalAlignment = Alignment.CenterHorizontally,
                                                            verticalArrangement = Arrangement.Center,
                                                        ) {
                                                            Icon(
                                                                imageVector = tab.icon,
                                                                contentDescription = tab.label,
                                                                tint = if (isSelected) palette.accent else palette.textTertiary,
                                                                modifier = Modifier.size(22.dp),
                                                            )
                                                            Spacer(modifier = Modifier.height(3.dp))
                                                            Text(
                                                                text = tab.label,
                                                                fontSize = 10.5.sp,
                                                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                                                color = if (isSelected) palette.accent else palette.textTertiary,
                                                                maxLines = 1,
                                                                softWrap = false,
                                                                overflow = TextOverflow.Ellipsis,
                                                            )
                                                        }
                                                    }
                                                }
                                                Box(
                                                    modifier = Modifier
                                                        .width(0.5.dp)
                                                        .fillMaxHeight()
                                                        .background(palette.divider),
                                                )
                                            }

                                            Box(
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .fillMaxHeight()
                                                    .imePadding(),
                                            ) {
                                                Crossfade(
                                                    targetState = activeTabId,
                                                    animationSpec = tween(180),
                                                    label = "main_tab_crossfade",
                                                ) { tabId ->
                                                    when (tabId) {
                                                        0 -> ImmediateLockTab(state, viewModel)
                                                        1 -> ReservedLockTab(state, viewModel)
                                                        2 -> BlockTab(state, viewModel)
                                                        3 -> StatsTab(state, viewModel)
                                                        4 -> FriendsLeaderboardScreen(
                                                            myFriendCode = myUsername.ifBlank { myFriendCode },
                                                            entries = leaderboardEntries,
                                                            incomingRequests = incomingFriendRequests,
                                                            isLoading = leaderboardLoading,
                                                            statusMessage = leaderboardStatus,
                                                            onRefresh = { viewModel.refreshFriends() },
                                                            onSendFriendRequest = { viewModel.sendFriendRequest(it) },
                                                            onAcceptRequest = { viewModel.acceptFriendRequest(it) },
                                                            onRejectRequest = { viewModel.rejectFriendRequest(it) },
                                                            onRemoveFriend = { viewModel.removeFriend(it) },
                                                            onClearStatus = { viewModel.clearLeaderboardStatus() },
                                                            sentAlarms = sentAlarms,
                                                            onSendAlarm = { toUid, content, fireAt, done -> viewModel.sendFriendAlarm(toUid, content, fireAt, done) },
                                                            onOpenAlarmSend = { viewModel.refreshSentAlarms() },
                                                        )
                                                        else -> ProtectionSettingsTab(state, viewModel)
                                                    }
                                                }
                                            }
                                        }
                                    } else {
                                        // 세로모드: v5.4.6 플로팅 캡슐 하단 네비게이션 바 (6-탭 + 슬라이딩 글래스 필 + 바운스)
                                        val contentBackdrop = rememberLayerBackdrop()
                                        val navBarBounce = remember { Animatable(1f) }
                                        val navDropletBounce = remember { Animatable(1f) }
                                        LaunchedEffect(activeTabId) {
                                            navBarBounce.snapTo(1.02f)
                                            navBarBounce.animateTo(
                                                targetValue = 1f,
                                                animationSpec = spring(dampingRatio = 0.50f, stiffness = Spring.StiffnessMediumLow),
                                            )
                                        }
                                        LaunchedEffect(activeTabId) {
                                            navDropletBounce.snapTo(1.05f)
                                            navDropletBounce.animateTo(
                                                targetValue = 1f,
                                                animationSpec = spring(dampingRatio = 0.52f, stiffness = Spring.StiffnessMediumLow),
                                            )
                                        }
                                        val imeVisible = WindowInsets.ime.getBottom(LocalDensity.current) > 0

                                        Box(modifier = Modifier.fillMaxSize()) {
                                            Box(
                                                modifier = Modifier
                                                    .fillMaxSize()
                                                    .then(
                                                        if (imeVisible) {
                                                            Modifier.imePadding()
                                                        } else {
                                                            Modifier
                                                                .navigationBarsPadding()
                                                                .padding(bottom = 84.dp)
                                                        },
                                                    )
                                                    .layerBackdrop(contentBackdrop),
                                            ) {
                                                Crossfade(
                                                    targetState = activeTabId,
                                                    animationSpec = tween(180),
                                                    label = "main_tab_crossfade",
                                                ) { tabId ->
                                                    when (tabId) {
                                                        0 -> ImmediateLockTab(state, viewModel)
                                                        1 -> ReservedLockTab(state, viewModel)
                                                        2 -> BlockTab(state, viewModel)
                                                        3 -> StatsTab(state, viewModel)
                                                        4 -> FriendsLeaderboardScreen(
                                                            myFriendCode = myUsername.ifBlank { myFriendCode },
                                                            entries = leaderboardEntries,
                                                            incomingRequests = incomingFriendRequests,
                                                            isLoading = leaderboardLoading,
                                                            statusMessage = leaderboardStatus,
                                                            onRefresh = { viewModel.refreshFriends() },
                                                            onSendFriendRequest = { viewModel.sendFriendRequest(it) },
                                                            onAcceptRequest = { viewModel.acceptFriendRequest(it) },
                                                            onRejectRequest = { viewModel.rejectFriendRequest(it) },
                                                            onRemoveFriend = { viewModel.removeFriend(it) },
                                                            onClearStatus = { viewModel.clearLeaderboardStatus() },
                                                            sentAlarms = sentAlarms,
                                                            onSendAlarm = { toUid, content, fireAt, done -> viewModel.sendFriendAlarm(toUid, content, fireAt, done) },
                                                            onOpenAlarmSend = { viewModel.refreshSentAlarms() },
                                                        )
                                                        else -> ProtectionSettingsTab(state, viewModel)
                                                    }
                                                }
                                            }

                                            if (!imeVisible) {
                                                Box(
                                                    modifier = Modifier
                                                        .align(Alignment.BottomCenter)
                                                        .fillMaxWidth()
                                                        .background(
                                                            Brush.verticalGradient(
                                                                colors = listOf(
                                                                    Color.Transparent,
                                                                    palette.canvas.copy(alpha = 0.92f),
                                                                    palette.canvas,
                                                                ),
                                                            ),
                                                        )
                                                        .navigationBarsPadding()
                                                        .padding(horizontal = 12.dp, vertical = 10.dp),
                                                ) {
                                                    CompositionLocalProvider(LocalContentBackdrop provides contentBackdrop) {
                                                        LiquidGlassCard(
                                                            modifier = Modifier
                                                                .fillMaxWidth()
                                                                .height(64.dp)
                                                                .graphicsLayer {
                                                                    scaleX = navBarBounce.value
                                                                    scaleY = 1f + (navBarBounce.value - 1f) * 1.35f
                                                                },
                                                            cornerRadius = 32.dp,
                                                        ) {
                                                            BoxWithConstraints(
                                                                modifier = Modifier
                                                                    .fillMaxSize()
                                                                    .padding(horizontal = 6.dp, vertical = 5.dp),
                                                            ) {
                                                                val tabWidth = maxWidth / tabs.size
                                                                val maxOffset = (maxWidth - tabWidth).coerceAtLeast(0.dp)
                                                                val targetOffset = (tabWidth * activeTabId).coerceIn(0.dp, maxOffset)
                                                                val pillOffset by animateDpAsState(
                                                                    targetValue = targetOffset,
                                                                    animationSpec = spring(
                                                                        dampingRatio = 0.62f,
                                                                        stiffness = Spring.StiffnessMediumLow,
                                                                    ),
                                                                    label = "bottom_nav_glass_slide",
                                                                )
                                                                val clampedOffset = pillOffset.coerceIn(0.dp, maxOffset)

                                                                // 1. 슬라이딩 선택 필
                                                                SlidingLiquidGlassDroplet(
                                                                    modifier = Modifier
                                                                        .offset(x = clampedOffset)
                                                                        .width(tabWidth)
                                                                        .fillMaxHeight(),
                                                                    cornerRadius = 28.dp,
                                                                    bounceScale = navDropletBounce.value,
                                                                )

                                                                // 2. 6-탭 아이콘 + 텍스트
                                                                Row(
                                                                    modifier = Modifier.fillMaxSize(),
                                                                    verticalAlignment = Alignment.CenterVertically,
                                                                ) {
                                                                    tabs.forEach { tab ->
                                                                        val isSelected = activeTabId == tab.id
                                                                        Column(
                                                                            modifier = Modifier
                                                                                .weight(1f)
                                                                                .fillMaxHeight()
                                                                                .clickable(
                                                                                    indication = null,
                                                                                    interactionSource = remember { MutableInteractionSource() },
                                                                                ) { selectedTab = tab.id },
                                                                            horizontalAlignment = Alignment.CenterHorizontally,
                                                                            verticalArrangement = Arrangement.Center,
                                                                        ) {
                                                                            Icon(
                                                                                imageVector = tab.icon,
                                                                                contentDescription = tab.label,
                                                                                tint = if (isSelected) palette.accent else palette.textSecondary,
                                                                                modifier = Modifier.size(21.dp),
                                                                            )
                                                                            Spacer(modifier = Modifier.height(2.dp))
                                                                            Text(
                                                                                text = tab.label,
                                                                                fontSize = 10.sp,
                                                                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                                                                color = if (isSelected) palette.accent else palette.textSecondary,
                                                                                maxLines = 1,
                                                                                softWrap = false,
                                                                                overflow = TextOverflow.Ellipsis,
                                                                            )
                                                                        }
                                                                    }
                                                                }
                                                            }
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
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
