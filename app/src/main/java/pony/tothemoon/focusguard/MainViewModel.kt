package pony.tothemoon.focusguard

import android.app.AppOpsManager
import android.app.admin.DevicePolicyManager
import android.app.usage.UsageStatsManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Process
import android.provider.Settings
import android.util.Base64
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import pony.tothemoon.core.alarm.LockScheduler
import pony.tothemoon.core.database.LockUsageDao
import pony.tothemoon.core.database.LockUsageEntity
import pony.tothemoon.core.database.PromiseAppEntity
import pony.tothemoon.core.database.PromiseContractEntity
import pony.tothemoon.core.database.PromiseDao
import pony.tothemoon.core.database.ReservedLockDao
import pony.tothemoon.core.database.ReservedLockEntity
import pony.tothemoon.core.datastore.AppIndividualLock
import pony.tothemoon.core.datastore.AppSettingPreference
import pony.tothemoon.core.datastore.AppSettingsSnapshot
import pony.tothemoon.core.datastore.SiteVisitEntry
import pony.tothemoon.core.datastore.TimerPreference
import pony.tothemoon.core.datastore.WebsiteBlockStore
import pony.tothemoon.core.model.AppInfo
import pony.tothemoon.core.model.EmergencyDismissMission
import pony.tothemoon.core.model.LockTrigger
import pony.tothemoon.core.model.LockType
import pony.tothemoon.core.model.ShortFormPlatform
import pony.tothemoon.core.model.TimerInfo
import pony.tothemoon.core.usage.AppUsageCalculator
import pony.tothemoon.feature.setting.AdminReceiver
import pony.tothemoon.feature.timer.service.LockAccessibilityService
import pony.tothemoon.feature.timer.service.LockController
import pony.tothemoon.feature.timer.service.ShizukuGrayscaleController
import pony.tothemoon.focusguard.auth.AuthRepository
import pony.tothemoon.focusguard.auth.AuthUser
import pony.tothemoon.focusguard.auth.EmailNotVerifiedException
import pony.tothemoon.focusguard.data.RemoteControlRepository
import pony.tothemoon.focusguard.data.RemoteControlState
import pony.tothemoon.focusguard.social.ActivityStatus
import pony.tothemoon.focusguard.social.FriendLeaderboardEntry
import pony.tothemoon.focusguard.social.FriendRequestItem
import pony.tothemoon.focusguard.social.LeaderboardRepository
import pony.tothemoon.focusguard.update.AppUpdateManager
import pony.tothemoon.focusguard.update.UpdatePolicy
import pony.tothemoon.focusguard.update.ChangelogEntry
import pony.tothemoon.focusguard.update.UpdateUiState
import pony.tothemoon.focusguard.update.WhatsNewSlide
import java.io.ByteArrayOutputStream
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import javax.inject.Inject

data class PermissionStatus(
    val overlay: Boolean = false,
    val usageStats: Boolean = false,
    val accessibility: Boolean = false,
    val deviceAdmin: Boolean = false,
    val isDefaultHomeLauncher: Boolean = false,
)

data class MainUiState(
    val activeTimer: TimerInfo? = null,
    val settings: AppSettingsSnapshot = AppSettingsSnapshot(),
    val reservedLocks: List<ReservedLockEntity> = emptyList(),
    val promises: List<PromiseContractEntity> = emptyList(),
    val promiseAppsMap: Map<Int, List<PromiseAppEntity>> = emptyMap(),
    val todayAppUsageMinutes: Map<String, Int> = emptyMap(),
    val todayAppUsageMs: Map<String, Long> = emptyMap(),
    val todayAppLaunchCounts: Map<String, Int> = emptyMap(),
    val todayScreenTimeMinutes: Int = 0,
    val avgScreenTimeMinutes7Days: Int = 0,
    val dailyScreenTime7Days: List<Pair<String, Int>> = emptyList(),
    val topUsedAppsToday: List<Pair<AppInfo, Int>> = emptyList(),
    val recentUsages: List<LockUsageEntity> = emptyList(),
    val totalLockedMillis7Days: Long = 0L,
    val todayFocusMinutes: Int = 0,
    val dailyFocusMinutes7Days: List<Pair<String, Int>> = emptyList(),
    val streakDays: Int = 0,
    val installedApps: List<AppInfo> = emptyList(),
    val permissions: PermissionStatus = PermissionStatus(),
)

data class ScreenTimeSnapshot(
    val todayAppUsageMinutes: Map<String, Int> = emptyMap(),
    val todayAppUsageMs: Map<String, Long> = emptyMap(),
    val todayAppLaunchCounts: Map<String, Int> = emptyMap(),
    val todayTotalMinutes: Int = 0,
    val avg7DayMinutes: Int = 0,
    val daily7Days: List<Pair<String, Int>> = emptyList(),
)

@HiltViewModel
class MainViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val timerPreference: TimerPreference,
    private val appSettingPreference: AppSettingPreference,
    private val reservedLockDao: ReservedLockDao,
    private val lockUsageDao: LockUsageDao,
    private val promiseDao: PromiseDao,
    private val lockScheduler: LockScheduler,
    private val lockController: LockController,
    private val authRepository: AuthRepository,
    private val leaderboardRepository: LeaderboardRepository,
    private val websiteBlockStore: WebsiteBlockStore,
    private val remoteControlRepository: RemoteControlRepository,
) : ViewModel() {

    private val featurePrefs by lazy {
        context.getSharedPreferences("deepoff_feature_access_prefs", Context.MODE_PRIVATE)
    }
    private var prefetchingVersionCode: Int = -1
    private var forceOtaAttemptedVersionCode: Int = -1
    private var lastRemoteTriggeredVersionPair: Pair<Int, Int> = 0 to 0

    private val _updateState = MutableStateFlow(loadInitialUpdateState())
    val updateState: StateFlow<UpdateUiState> = _updateState.asStateFlow()

    val remoteControlState: StateFlow<RemoteControlState> = remoteControlRepository.state

    // ── Auth State (v6.0) ───────────────────────────────────────────
    val currentUser: StateFlow<AuthUser?> = authRepository.currentUserFlow

    private val _authLoading = MutableStateFlow(false)
    val authLoading: StateFlow<Boolean> = _authLoading.asStateFlow()

    private val _authError = MutableStateFlow<String?>(null)
    val authError: StateFlow<String?> = _authError.asStateFlow()

    // ── Friends Leaderboard State (v6.0) ────────────────────────────
    private val _myFriendCode = MutableStateFlow("")
    val myFriendCode: StateFlow<String> = _myFriendCode.asStateFlow()

    private val _myUsername = MutableStateFlow("")
    val myUsername: StateFlow<String> = _myUsername.asStateFlow()

    private val _myCharacterId = MutableStateFlow<String?>(null)
    /** The profile character the user picked (null = default cube). Friends see it. */
    val myCharacterId: StateFlow<String?> = _myCharacterId.asStateFlow()

    private val _myPhotoBase64 = MutableStateFlow("")
    val myPhotoBase64: StateFlow<String> = _myPhotoBase64.asStateFlow()

    private val _leaderboardEntries = MutableStateFlow<List<FriendLeaderboardEntry>>(emptyList())
    val leaderboardEntries: StateFlow<List<FriendLeaderboardEntry>> = _leaderboardEntries.asStateFlow()

    private val _incomingFriendRequests = MutableStateFlow<List<FriendRequestItem>>(emptyList())
    val incomingFriendRequests: StateFlow<List<FriendRequestItem>> = _incomingFriendRequests.asStateFlow()

    private val _leaderboardLoading = MutableStateFlow(false)
    val leaderboardLoading: StateFlow<Boolean> = _leaderboardLoading.asStateFlow()

    private val _leaderboardStatus = MutableStateFlow<String?>(null)
    val leaderboardStatus: StateFlow<String?> = _leaderboardStatus.asStateFlow()

    // ── Website & Per-App Lock State (v6.0) ─────────────────────────
    val blockedHosts: StateFlow<Set<String>> = websiteBlockStore.blockedHostsFlow
    val blockedExactPaths: StateFlow<Set<String>> = websiteBlockStore.blockedExactPathsFlow
    val recent7DayVisits: StateFlow<List<SiteVisitEntry>> = websiteBlockStore.recentVisitsFlow
    val appIndividualLocks: StateFlow<List<AppIndividualLock>> = websiteBlockStore.appIndividualLocksFlow
    val siteBlockCounts: StateFlow<Map<String, Int>> = websiteBlockStore.siteBlockCountsFlow

    // ── v6.0 Settings Flows ─────────────────────────────────────────
    val fullScreenGrayscaleEnabled: StateFlow<Boolean> = appSettingPreference.fullScreenGrayscaleEnabledFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000L), false)

    val userEnableDumbPhone: StateFlow<Boolean> = appSettingPreference.userEnableDumbPhoneFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000L), false)

    val darkThemeEnabled: StateFlow<Boolean> = appSettingPreference.darkThemeEnabledFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000L), true)

    // ── 24-Hour Stats Chart (v6.0) ──────────────────────────────────
    private val _hourlyFocusMinutesToday = MutableStateFlow(IntArray(24))
    val hourlyFocusMinutesToday: StateFlow<IntArray> = _hourlyFocusMinutesToday.asStateFlow()

    // ── What's New & Changelog (v6.0) ───────────────────────────────
    val shouldShowWhatsNew: StateFlow<Boolean> = combine(
        _updateState,
        appSettingPreference.lastSeenWhatsNewVersionFlow,
    ) { update, lastSeen ->
        val info = update.latestInfo
        info != null && info.showWhatsNew && info.versionCode > lastSeen
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000L), false)

    val whatsNewSlides: StateFlow<List<WhatsNewSlide>> = _updateState
        .map { state ->
            state.latestInfo?.whatsNewSlides?.takeIf { it.isNotEmpty() }
                ?: AppUpdateManager.DEFAULT_V6_WHATS_NEW_SLIDES
        }
        .stateIn(
            viewModelScope,
            SharingStarted.WhileSubscribed(5_000L),
            AppUpdateManager.DEFAULT_V6_WHATS_NEW_SLIDES,
        )

    val changelogHistory: StateFlow<List<ChangelogEntry>> = _updateState
        .map { state ->
            state.latestInfo?.changelogHistory?.takeIf { it.isNotEmpty() }
                ?: AppUpdateManager.DEFAULT_CHANGELOG_HISTORY
        }
        .stateIn(
            viewModelScope,
            SharingStarted.WhileSubscribed(5_000L),
            AppUpdateManager.DEFAULT_CHANGELOG_HISTORY,
        )

    private fun loadInitialUpdateState(): UpdateUiState {
        val code = AppUpdateManager.getDeviceCode(context)
        val resDefault = featurePrefs.getBoolean("allow_reservation", false) &&
            featurePrefs.getBoolean("user_enable_reservation", true)
        val statsDefault = featurePrefs.getBoolean("allow_stats", false) &&
            featurePrefs.getBoolean("user_enable_stats", true)
        val grayDefault = featurePrefs.getBoolean("allow_grayscale", false) &&
            featurePrefs.getBoolean("user_enable_grayscale", true)
        return UpdateUiState(
            deviceCode = code,
            allowReservation = true,
            allowStats = true,
            allowGrayscale = true,
            userEnableReservation = featurePrefs.getBoolean("v2_user_enable_reservation", resDefault),
            userEnableStats = featurePrefs.getBoolean("v2_user_enable_stats", statsDefault),
            userEnableGrayscale = featurePrefs.getBoolean("v2_user_enable_grayscale", grayDefault),
        )
    }

    fun setUserFeatureToggle(featureKey: String, enabled: Boolean) {
        val prefKey = "v2_user_enable_$featureKey"
        featurePrefs.edit().putBoolean(prefKey, enabled).apply()
        val cur = _updateState.value
        _updateState.value = when (featureKey) {
            "reservation" -> cur.copy(userEnableReservation = enabled)
            "stats" -> cur.copy(userEnableStats = enabled)
            "grayscale" -> {
                if (!enabled) setSnsLowStimulusEnabled(false)
                cur.copy(userEnableGrayscale = enabled)
            }
            else -> cur
        }
    }

    private val installedAppsFlow = MutableStateFlow<List<AppInfo>>(emptyList())
    private val permissionFlow = MutableStateFlow(PermissionStatus())
    private val screenTimeFlow = MutableStateFlow(ScreenTimeSnapshot())

    private fun currentSevenDaysAgoMs(): Long =
        System.currentTimeMillis() - 7L * 24 * 60 * 60 * 1000L

    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    private val totalLockedMillis7DaysFlow = combine(
        lockUsageDao.observeRecent(),
        screenTimeFlow,
    ) { _, _ ->
        (currentSevenDaysAgoMs() / 60_000L) * 60_000L
    }.distinctUntilChanged().flatMapLatest { sinceMs ->
        lockUsageDao.observeTotalLockedMillisSince(sinceMs)
    }

    val uiState: StateFlow<MainUiState> = combine(
        combine(
            timerPreference.activeTimerFlow,
            appSettingPreference.settingsFlow,
            reservedLockDao.observeAll(),
            promiseDao.observeContracts(),
            promiseDao.observeAllPromiseApps(),
        ) { timer, settings, reserved, promises, allPromiseApps ->
            Quint(timer, settings, reserved, promises, allPromiseApps)
        },
        lockUsageDao.observeRecent(),
        totalLockedMillis7DaysFlow,
        combine(installedAppsFlow, permissionFlow, screenTimeFlow) { a, b, c -> Triple(a, b, c) },
    ) { q, recentUsages, total7d, extra ->
        val streak = computeStreakDays(recentUsages)
        val dailyChart = computeDailyFocus7Days(recentUsages)
        val todayMins = dailyChart.lastOrNull()?.second ?: 0
        val screenTime = extra.third
        val appByPkg = extra.first.associateBy { it.packageName }
        val topApps = screenTime.todayAppUsageMinutes.entries
            .filter { it.value > 0 && it.key in appByPkg }
            .sortedByDescending { it.value }
            .take(25)
            .mapNotNull { (pkg, mins) -> appByPkg[pkg]?.let { it to mins } }
        MainUiState(
            activeTimer = q.a?.takeIf { it.isActive() },
            settings = q.b,
            reservedLocks = q.c,
            promises = q.d,
            promiseAppsMap = q.e.groupBy { it.contractId },
            todayAppUsageMinutes = screenTime.todayAppUsageMinutes,
            todayAppUsageMs = screenTime.todayAppUsageMs,
            todayAppLaunchCounts = screenTime.todayAppLaunchCounts,
            todayScreenTimeMinutes = screenTime.todayTotalMinutes,
            avgScreenTimeMinutes7Days = screenTime.avg7DayMinutes,
            dailyScreenTime7Days = screenTime.daily7Days,
            topUsedAppsToday = topApps,
            recentUsages = recentUsages,
            totalLockedMillis7Days = total7d,
            todayFocusMinutes = todayMins,
            dailyFocusMinutes7Days = dailyChart,
            streakDays = streak,
            installedApps = extra.first,
            permissions = extra.second,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = MainUiState(),
    )

    private data class Quint<A, B, C, D, E>(val a: A, val b: B, val c: C, val d: D, val e: E)

    init {
        refreshPermissions()
        loadInstalledApps()
        if (BuildConfig.UPDATE_MANIFEST_URL.isNotBlank()) {
            // 앱 시작 시 1회 ETag 304 캐시 기반 업데이트 확인 (5초 GitHub 폴링 완전 제거)
            checkForAppUpdate(silent = true, force = false)
        }
        startRemoteControlListener()
        observeAuthAndSyncLeaderboard()
        observeActiveLockForLeaderboardSync()
    }

    private fun startRemoteControlListener() {
        viewModelScope.launch {
            remoteControlRepository.state.collect { rc ->
                val needsUpdateCheck = rc.latestVersionCode > BuildConfig.VERSION_CODE ||
                    (rc.forceUpdate && rc.minSupportedVersionCode > BuildConfig.VERSION_CODE) ||
                    rc.minSupportedVersionCode > BuildConfig.VERSION_CODE
                val versionPair = rc.latestVersionCode to rc.minSupportedVersionCode
                if (needsUpdateCheck && versionPair != lastRemoteTriggeredVersionPair) {
                    lastRemoteTriggeredVersionPair = versionPair
                    checkForAppUpdate(silent = true, force = true)
                }
            }
        }
    }

    private fun observeAuthAndSyncLeaderboard() {
        viewModelScope.launch {
            authRepository.currentUserFlow.collect { user ->
                if (user == null) {
                    _myFriendCode.value = ""
                    _myUsername.value = ""
                    _myPhotoBase64.value = ""
                    _myCharacterId.value = null
                    _leaderboardEntries.value = emptyList()
                    _incomingFriendRequests.value = emptyList()
                    _leaderboardStatus.value = null
                } else {
                    val safeDisplayName = user.displayName.trim()
                        .takeIf { it.isNotBlank() && !it.contains("@") }
                        .orEmpty()
                    _myUsername.value = safeDisplayName
                    _myFriendCode.value = leaderboardRepository.getCachedFriendCode(user.uid)
                    withContext(Dispatchers.IO) {
                        leaderboardRepository.ensureUserProfile(user.uid, user.displayName)
                            .onSuccess { code -> _myFriendCode.value = code }
                        // The sign-up username could not be claimed: say so instead of leaving the user guessing.
                        leaderboardRepository.usernameNotice.value?.let { notice ->
                            _leaderboardStatus.value = notice
                            _profileStatusMessage.value = notice
                        }
                        val (loadedUsername, loadedPhoto) = leaderboardRepository.getMyProfileFields(user.uid)
                        _myUsername.value = loadedUsername
                            .takeIf { it.isNotBlank() && !it.contains("@") }
                            ?: safeDisplayName
                        _myPhotoBase64.value = loadedPhoto
                        _myCharacterId.value = leaderboardRepository.getMyCharacterId(user.uid)
                    }
                    syncFocusStatsInternal(user)
                    refreshFriends()
                }
            }
        }
    }

    private fun observeActiveLockForLeaderboardSync() {
        viewModelScope.launch {
            timerPreference.activeTimerFlow
                .map { timer ->
                    val active = timer?.takeIf { it.isActive() }
                    (active != null) to (active?.startWallTimeMs ?: 0L)
                }
                .distinctUntilChanged()
                .collect {
                    val user = currentUser.value ?: return@collect
                    syncFocusStatsInternal(user)
                }
        }
    }

    private suspend fun syncFocusStatsInternal(user: AuthUser) {
        val snapshot = uiState.value
        val active = snapshot.activeTimer
        val todayMins = snapshot.todayFocusMinutes
        val weekMins = (snapshot.totalLockedMillis7Days / 60_000L).toInt().coerceAtLeast(todayMins)
        val dailyFocus7d = if (snapshot.dailyFocusMinutes7Days.size == 7) {
            snapshot.dailyFocusMinutes7Days.map { it.second.coerceIn(0, 1440) }
        } else {
            List(7) { if (it == 6) todayMins.coerceIn(0, 1440) else 0 }
        }
        withContext(Dispatchers.IO) {
            val fgPkg = if (active != null) null else resolveCurrentForegroundPackage()
            val activityStatus = ActivityStatus.categorizePackage(
                pkg = fgPkg,
                isFocusing = active != null,
            )

            val dailyUsage7d = if (snapshot.dailyScreenTime7Days.size == 7) {
                snapshot.dailyScreenTime7Days.map { it.second.coerceIn(0, 1440) }
            } else {
                computeDailyUsage7DaysFallback()
            }
            val todayUsageMins = if (snapshot.dailyScreenTime7Days.size == 7) {
                snapshot.todayScreenTimeMinutes
            } else {
                dailyUsage7d.lastOrNull() ?: snapshot.todayScreenTimeMinutes
            }

            leaderboardRepository.syncMyStats(
                uid = user.uid,
                nickname = user.displayName,
                todayFocusMinutes = todayMins,
                todayUsageMinutes = todayUsageMins,
                weekFocusMinutes = weekMins,
                streakDays = snapshot.streakDays,
                isFocusingNow = active != null,
                focusStartEpochMs = active?.startWallTimeMs ?: 0L,
                dailyUsageMinutes = dailyUsage7d,
                dailyFocusMinutes = dailyFocus7d,
                activityStatus = activityStatus,
            )
        }
    }

    private fun resolveCurrentForegroundPackage(): String? {
        val fgPkg = AppUsageCalculator.queryForegroundPackage(context)
            ?: AppUsageCalculator.queryForegroundPackage(context, lookbackMs = 60_000L)
            ?: return null
        if (fgPkg == context.packageName || fgPkg == "com.android.systemui") return null
        val homeIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
        val defaultHomePkg = runCatching {
            context.packageManager.resolveActivity(homeIntent, 0)?.activityInfo?.packageName
        }.getOrNull()
        if (fgPkg == defaultHomePkg || fgPkg.contains("launcher", ignoreCase = true)) return null
        return fgPkg
    }

    private fun resolveAppLabel(packageName: String): String {
        if (packageName.isBlank()) return ""
        installedAppsFlow.value.firstOrNull { it.packageName == packageName }?.name
            ?.trim()
            ?.takeIf { it.isNotBlank() }
            ?.let { return it.take(60) }
        return runCatching {
            val pm = context.packageManager
            val ai = pm.getApplicationInfo(packageName, 0)
            pm.getApplicationLabel(ai).toString().trim().take(60)
        }.getOrDefault("")
    }

    private fun computeDailyUsage7DaysFallback(): List<Int> {
        val zone = ZoneId.systemDefault()
        val today = LocalDate.now(zone)
        val now = System.currentTimeMillis()
        val launcherPkgs = installedAppsFlow.value.map { it.packageName }.toSet()
        return (6 downTo 0).map { offset ->
            val d = today.minusDays(offset.toLong())
            val dayStart = d.atStartOfDay(zone).toInstant().toEpochMilli()
            val dayEnd = if (offset == 0) now else d.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
            val raw = if (offset == 0) {
                AppUsageCalculator.getTodayUsageMsMap(context, now)
            } else {
                AppUsageCalculator.getUsageMapForRange(context, dayStart, dayEnd)
            }
            val filtered = if (launcherPkgs.isNotEmpty()) {
                raw.filterKeys { it in launcherPkgs || it == context.packageName }
            } else {
                raw
            }
            (filtered.values.sum() / 60_000L).toInt().coerceIn(0, 1440)
        }
    }

    private val _authInfoMessage = MutableStateFlow<String?>(null)
    val authInfoMessage: StateFlow<String?> = _authInfoMessage.asStateFlow()

    /** A pending unverified account exists (also true after a restart). */
    private val _emailVerificationSent = MutableStateFlow(authRepository.hasUnverifiedEmailUser())
    val emailVerificationSent: StateFlow<Boolean> = _emailVerificationSent.asStateFlow()

    /** A verification mail was actually sent in this session; false for an account that was never mailed. */
    private val _verificationMailSent = MutableStateFlow(false)
    val verificationMailSent: StateFlow<Boolean> = _verificationMailSent.asStateFlow()

    val savedLoginId: String
        get() = authRepository.getSavedLoginId()

    val initialKeepLoggedIn: Boolean
        get() = authRepository.isKeepLoggedInEnabled()

    // ── Auth Actions ────────────────────────────────────────────────
    fun signInWithGoogle(activityContext: Context, keepLoggedIn: Boolean = true) {
        if (_authLoading.value) return
        viewModelScope.launch {
            _authLoading.value = true
            _authError.value = null
            _authInfoMessage.value = null
            authRepository.signInWithGoogle(activityContext, keepLoggedIn = keepLoggedIn)
                .onSuccess { _emailVerificationSent.value = false }
                .onFailure { err ->
                    _authError.value = err.message ?: "Google 로그인에 실패했습니다."
                }
            _authLoading.value = false
        }
    }

    fun signInWithEmail(emailAddress: String, password: String, keepLoggedIn: Boolean) {
        if (_authLoading.value) return
        viewModelScope.launch {
            _authLoading.value = true
            _authError.value = null
            _authInfoMessage.value = null
            authRepository.signInWithEmail(emailAddress, password, keepLoggedIn)
                .onSuccess {
                    _emailVerificationSent.value = false
                    _verificationMailSent.value = false
                }
                .onFailure { err ->
                    if (err is EmailNotVerifiedException) {
                        _emailVerificationSent.value = true
                        _verificationMailSent.value = true
                        _authInfoMessage.value = "인증 메일을 확인해 주세요. 링크를 누른 뒤 인증 확인을 눌러 주세요."
                    } else {
                        _authError.value = err.message ?: "로그인에 실패했습니다."
                    }
                }
            _authLoading.value = false
        }
    }

    fun requestEmailVerificationSignUp(loginId: String, email: String, password: String, keepLoggedIn: Boolean) {
        if (_authLoading.value) return
        viewModelScope.launch {
            _authLoading.value = true
            _authError.value = null
            _authInfoMessage.value = null
            authRepository.requestEmailVerificationSignUp(loginId, email, password, keepLoggedIn)
                .onSuccess { msg ->
                    _emailVerificationSent.value = true
                    _verificationMailSent.value = true
                    _authInfoMessage.value = msg
                }
                .onFailure { err -> _authError.value = err.message ?: "인증 메일 발송에 실패했습니다." }
            _authLoading.value = false
        }
    }

    fun resendEmailVerification() {
        if (_authLoading.value) return
        viewModelScope.launch {
            _authLoading.value = true
            _authError.value = null
            authRepository.resendEmailVerification()
                .onSuccess { msg ->
                    _verificationMailSent.value = true
                    _authInfoMessage.value = msg
                }
                .onFailure { err -> _authError.value = err.message ?: "인증 메일 재전송에 실패했어요." }
            _authLoading.value = false
        }
    }

    fun confirmEmailVerificationAndFinish(keepLoggedIn: Boolean) {
        if (_authLoading.value) return
        viewModelScope.launch {
            _authLoading.value = true
            _authError.value = null
            authRepository.confirmEmailVerificationAndFinish(keepLoggedIn)
                .onSuccess {
                    _emailVerificationSent.value = false
                    _verificationMailSent.value = false
                    _authInfoMessage.value = null
                }
                .onFailure { err -> _authError.value = err.message ?: "이메일 인증 확인에 실패했어요." }
            _authLoading.value = false
        }
    }

    fun sendPasswordReset(emailAddress: String) {
        if (_authLoading.value) return
        viewModelScope.launch {
            _authLoading.value = true
            _authError.value = null
            _authInfoMessage.value = null
            authRepository.sendPasswordReset(emailAddress)
                .onSuccess { msg -> _authInfoMessage.value = msg }
                .onFailure { err -> _authError.value = err.message ?: "비밀번호 재설정 메일 발송에 실패했습니다." }
            _authLoading.value = false
        }
    }

    fun changePassword(
        currentPassword: String,
        newPassword: String,
        onResult: (Boolean, String) -> Unit,
    ) {
        viewModelScope.launch {
            val result = authRepository.changePassword(currentPassword, newPassword)
            result.onSuccess {
                onResult(true, "비밀번호가 변경되었습니다.")
            }.onFailure { err ->
                onResult(false, err.message ?: "비밀번호 변경에 실패했습니다.")
            }
        }
    }

    fun updateProfilePhoto(
        uri: Uri,
        onResult: (Boolean, String) -> Unit,
    ) {
        val user = currentUser.value
        if (user == null) {
            onResult(false, "로그인이 필요합니다.")
            return
        }
        viewModelScope.launch {
            val bytesRes = withContext(Dispatchers.IO) {
                runCatching {
                    context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                        ?: throw IllegalStateException("선택한 이미지를 열 수 없습니다.")
                }
            }
            val bytes = bytesRes.getOrElse { err ->
                onResult(false, "이미지 읽기 실패: ${err.message ?: "알 수 없는 오류"}")
                return@launch
            }
            updateProfilePhotoBytes(bytes, onResult)
        }
    }

    fun updateProfilePhotoBytes(
        imageBytes: ByteArray,
        onResult: (Boolean, String) -> Unit,
    ) {
        val user = currentUser.value
        if (user == null) {
            onResult(false, "로그인이 필요합니다.")
            return
        }
        if (imageBytes.isEmpty()) {
            onResult(false, "이미지 읽기 실패: 빈 이미지 파일입니다.")
            return
        }
        viewModelScope.launch {
            val encodeRes = withContext(Dispatchers.IO) {
                runCatching {
                    val boundsOpts = BitmapFactory.Options().apply {
                        inJustDecodeBounds = true
                    }
                    BitmapFactory.decodeByteArray(imageBytes, 0, imageBytes.size, boundsOpts)
                    val rawW = boundsOpts.outWidth
                    val rawH = boundsOpts.outHeight
                    if (rawW <= 0 || rawH <= 0) {
                        throw IllegalStateException("지원하지 않는 이미지 형식입니다.")
                    }

                    var sampleSize = 1
                    val targetPreCrop = 320
                    while ((rawW / (sampleSize * 2)) >= targetPreCrop &&
                        (rawH / (sampleSize * 2)) >= targetPreCrop
                    ) {
                        sampleSize *= 2
                    }

                    val decodeOpts = BitmapFactory.Options().apply {
                        inSampleSize = sampleSize
                        inPreferredConfig = Bitmap.Config.ARGB_8888
                    }
                    val decoded = BitmapFactory.decodeByteArray(imageBytes, 0, imageBytes.size, decodeOpts)
                        ?: throw IllegalStateException("이미지를 디코딩할 수 없습니다.")

                    val size = minOf(decoded.width, decoded.height).coerceAtLeast(1)
                    val x = (decoded.width - size) / 2
                    val y = (decoded.height - size) / 2
                    val cropped = Bitmap.createBitmap(decoded, x, y, size, size)
                    if (cropped != decoded) decoded.recycle()

                    var workingBitmap = Bitmap.createScaledBitmap(cropped, 160, 160, true)
                    if (workingBitmap != cropped) cropped.recycle()

                    val maxBase64Len = 36_000
                    val qualities = intArrayOf(75, 55, 40, 25)
                    val baos = ByteArrayOutputStream()
                    var base64 = ""

                    for (q in qualities) {
                        baos.reset()
                        workingBitmap.compress(Bitmap.CompressFormat.JPEG, q, baos)
                        base64 = Base64.encodeToString(baos.toByteArray(), Base64.NO_WRAP)
                        if (base64.length <= maxBase64Len) break
                    }

                    if (base64.length > maxBase64Len) {
                        val smaller = Bitmap.createScaledBitmap(workingBitmap, 120, 120, true)
                        if (smaller != workingBitmap) workingBitmap.recycle()
                        workingBitmap = smaller
                        for (q in qualities) {
                            baos.reset()
                            workingBitmap.compress(Bitmap.CompressFormat.JPEG, q, baos)
                            base64 = Base64.encodeToString(baos.toByteArray(), Base64.NO_WRAP)
                            if (base64.length <= maxBase64Len) break
                        }
                    }

                    workingBitmap.recycle()
                    if (base64.isBlank() || base64.length > maxBase64Len) {
                        throw IllegalStateException("이미지 용량을 줄일 수 없습니다.")
                    }
                    base64
                }
            }
            val base64 = encodeRes.getOrElse { err ->
                onResult(false, "이미지 읽기 실패: ${err.message ?: "프로필 사진 처리에 실패했습니다."}")
                return@launch
            }
            val uploadRes = leaderboardRepository.updateProfilePhoto(user.uid, base64)
            uploadRes.onSuccess {
                _myPhotoBase64.value = base64
                refreshFriends()
                onResult(true, "프로필 사진이 변경되었습니다.")
            }.onFailure { err ->
                onResult(false, "서버 저장 실패: ${err.message ?: "프로필 사진 저장에 실패했습니다."}")
            }
        }
    }

    fun updateCharacter(characterId: String, onResult: (Boolean, String) -> Unit = { _, _ -> }) {
        val user = currentUser.value ?: run { onResult(false, "로그인이 필요합니다."); return }
        val previous = _myCharacterId.value
        _myCharacterId.value = characterId
        viewModelScope.launch {
            leaderboardRepository.updateCharacter(user.uid, characterId)
                .onSuccess { refreshFriends(); onResult(true, "캐릭터를 바꿨어요.") }
                .onFailure { err ->
                    _myCharacterId.value = previous
                    onResult(false, err.message ?: "캐릭터를 저장하지 못했어요.")
                }
        }
    }

    private val friendAlarmRepository = pony.tothemoon.core.friendalarm.FriendAlarmRepository()

    private val _sentAlarms = MutableStateFlow<List<pony.tothemoon.core.friendalarm.FriendAlarm>>(emptyList())
    /** Alarms this user sent, newest first, with the status the recipient's phone reported. */
    val sentAlarms: StateFlow<List<pony.tothemoon.core.friendalarm.FriendAlarm>> = _sentAlarms.asStateFlow()

    fun refreshSentAlarms() {
        val user = currentUser.value ?: return
        viewModelScope.launch {
            _sentAlarms.value = friendAlarmRepository.fetchSent(user.uid).sortedByDescending { it.createdAtMs }
        }
    }

    /** [fireAtMs] null = now. Only friends can be reached; the rules refuse anyone else. */
    fun sendFriendAlarm(
        toUid: String,
        content: pony.tothemoon.core.friendalarm.AlarmContent,
        fireAtMs: Long?,
        onResult: (Boolean, String) -> Unit,
    ) {
        val user = currentUser.value ?: run { onResult(false, "로그인이 필요합니다."); return }
        viewModelScope.launch {
            friendAlarmRepository.send(user.uid, toUid, content, fireAtMs)
                .onSuccess { refreshSentAlarms(); onResult(true, "알람을 보냈어요") }
                .onFailure { err -> onResult(false, err.message ?: "알람을 보내지 못했어요.") }
        }
    }

    fun removeProfilePhoto(onResult: (Boolean, String) -> Unit) {
        val user = currentUser.value
        if (user == null) {
            onResult(false, "로그인이 필요합니다.")
            return
        }
        viewModelScope.launch {
            val result = leaderboardRepository.updateProfilePhoto(user.uid, "")
            result.onSuccess {
                _myPhotoBase64.value = ""
                refreshFriends()
                onResult(true, "프로필 사진이 삭제되었습니다.")
            }.onFailure { err ->
                onResult(false, err.message ?: "프로필 사진 삭제에 실패했습니다.")
            }
        }
    }

    fun signOut() {
        authRepository.signOut()
        _authError.value = null
        _authInfoMessage.value = null
        _emailVerificationSent.value = false
        _verificationMailSent.value = false
    }

    fun clearAuthError() {
        _authError.value = null
        _authInfoMessage.value = null
    }

    private val _profileStatusMessage = MutableStateFlow<String?>(null)
    val profileStatusMessage: StateFlow<String?> = _profileStatusMessage.asStateFlow()

    fun clearProfileStatusMessage() {
        _profileStatusMessage.value = null
    }

    fun updateUserProfile(newNickname: String, newFriendCode: String) {
        val user = currentUser.value ?: return
        val cleanNick = newNickname.trim().take(24)
        val cleanCode = newFriendCode.trim()
        if (cleanNick.isBlank()) {
            _profileStatusMessage.value = "닉네임을 입력해 주세요."
            return
        }
        viewModelScope.launch {
            _authLoading.value = true
            val authRes = withContext(Dispatchers.IO) {
                authRepository.updateDisplayName(cleanNick)
            }
            if (authRes.isFailure) {
                _authLoading.value = false
                _profileStatusMessage.value = authRes.exceptionOrNull()?.message ?: "프로필 수정 실패"
                return@launch
            }
            val codeToSave = cleanCode.ifBlank {
                _myFriendCode.value.ifBlank {
                    leaderboardRepository.getCachedFriendCode(user.uid)
                }
            }
            val socialRes = withContext(Dispatchers.IO) {
                leaderboardRepository.updateProfileAndFriendId(user.uid, cleanNick, codeToSave)
            }
            _authLoading.value = false
            socialRes.onSuccess { updatedCode ->
                _myFriendCode.value = updatedCode
                _myUsername.value = updatedCode.lowercase(java.util.Locale.US).take(40)
                _profileStatusMessage.value = "프로필이 저장되었습니다 ($cleanNick · $updatedCode)"
                refreshLeaderboard()
            }.onFailure { err ->
                // Auth displayName은 반영됐더라도 Firestore 미활성/중복 코드 등 안내
                _profileStatusMessage.value = err.message ?: "아이디 변경 중 오류가 발생했습니다."
            }
        }
    }

    // ── Friends & Mutual Requests Actions ───────────────────────────
    fun refreshFriends() {
        val user = currentUser.value ?: return
        viewModelScope.launch {
            _leaderboardLoading.value = true
            syncFocusStatsInternal(user)
            val (friendsRes, requestsRes) = withContext(Dispatchers.IO) {
                val f = leaderboardRepository.fetchLeaderboard(user.uid)
                val r = leaderboardRepository.getIncomingFriendRequests(user.uid)
                f to r
            }
            friendsRes.onSuccess { entries ->
                _leaderboardEntries.value = entries
            }.onFailure { err ->
                _leaderboardStatus.value = err.message ?: "친구 목록을 불러오지 못했습니다."
            }
            requestsRes.onSuccess { reqs ->
                _incomingFriendRequests.value = reqs
            }
            _leaderboardLoading.value = false
        }
    }

    fun refreshLeaderboard() = refreshFriends()

    fun sendFriendRequest(identifier: String) {
        val user = currentUser.value ?: return
        val trimmed = identifier.trim()
        if (trimmed.isBlank()) {
            _leaderboardStatus.value = "친구 아이디 또는 QR 코드를 입력해 주세요."
            return
        }
        viewModelScope.launch {
            _leaderboardLoading.value = true
            val result = withContext(Dispatchers.IO) {
                leaderboardRepository.sendFriendRequest(trimmed, user.uid)
            }
            result.onSuccess { targetName ->
                _leaderboardStatus.value = "${targetName}님에게 친구 요청을 보냈습니다."
                refreshFriends()
            }.onFailure { err ->
                _leaderboardStatus.value = err.message ?: "친구 요청 전송에 실패했습니다."
                _leaderboardLoading.value = false
            }
        }
    }

    fun addFriendByCode(code: String) = sendFriendRequest(code)

    fun acceptFriendRequest(fromUid: String) {
        val user = currentUser.value ?: return
        viewModelScope.launch {
            _leaderboardLoading.value = true
            val result = withContext(Dispatchers.IO) {
                leaderboardRepository.acceptFriendRequest(fromUid, user.uid)
            }
            result.onSuccess {
                _leaderboardStatus.value = "친구 요청을 수락했습니다."
                refreshFriends()
            }.onFailure { err ->
                _leaderboardStatus.value = err.message ?: "친구 요청 수락에 실패했습니다."
                _leaderboardLoading.value = false
            }
        }
    }

    fun rejectFriendRequest(fromUid: String) {
        val user = currentUser.value ?: return
        viewModelScope.launch {
            _leaderboardLoading.value = true
            val result = withContext(Dispatchers.IO) {
                leaderboardRepository.rejectFriendRequest(fromUid, user.uid)
            }
            result.onSuccess {
                _leaderboardStatus.value = "친구 요청을 거절했습니다."
                refreshFriends()
            }.onFailure { err ->
                _leaderboardStatus.value = err.message ?: "친구 요청 거절에 실패했습니다."
                _leaderboardLoading.value = false
            }
        }
    }

    fun removeFriend(friendUid: String) {
        val user = currentUser.value ?: return
        viewModelScope.launch {
            _leaderboardLoading.value = true
            val result = withContext(Dispatchers.IO) {
                leaderboardRepository.removeFriendMutual(friendUid, user.uid)
            }
            result.onSuccess {
                _leaderboardStatus.value = "친구를 양쪽 목록에서 삭제했습니다."
                refreshFriends()
            }.onFailure { err ->
                _leaderboardStatus.value = err.message ?: "친구 삭제에 실패했습니다."
                _leaderboardLoading.value = false
            }
        }
    }

    fun clearLeaderboardStatus() {
        _leaderboardStatus.value = null
    }

    // ── Website & Per-App Individual Lock Actions ───────────────────
    fun addBlockedHost(host: String) {
        websiteBlockStore.addBlockedHost(host)
    }

    fun removeBlockedHost(host: String) {
        viewModelScope.launch {
            websiteBlockStore.removeBlockedHost(host, isBlockSettingsLockedNow())
        }
    }

    fun addBlockedExactPath(exact: String) {
        websiteBlockStore.addBlockedExactPath(exact)
    }

    fun removeBlockedExactPath(exact: String) {
        viewModelScope.launch {
            websiteBlockStore.removeBlockedExactPath(exact, isBlockSettingsLockedNow())
        }
    }

    fun upsertAppIndividualLock(lockEntry: AppIndividualLock) {
        viewModelScope.launch {
            websiteBlockStore.upsertAppIndividualLock(lockEntry, isBlockSettingsLockedNow())
        }
    }

    fun removeAppIndividualLock(packageName: String) {
        viewModelScope.launch {
            websiteBlockStore.removeAppIndividualLock(packageName, isBlockSettingsLockedNow())
        }
    }

    fun getAutoBlockedShortFormRules(): List<Pair<String, String>> =
        WebsiteBlockStore.getShortFormBlockedRules(uiState.value.settings.blockedShortForms)

    fun getAutoBlockedAppDomains(): List<Pair<String, String>> {
        val state = uiState.value
        val blockedPkgs = linkedSetOf<String>()
        val activeTimer = state.activeTimer
        if (activeTimer != null && activeTimer.isActive() && activeTimer.lockType == LockType.APP_LOCK) {
            activeTimer.blockedApps.forEach { blockedPkgs.add(it.packageName) }
        }
        val nowMs = System.currentTimeMillis()
        appIndividualLocks.value.forEach { lockEntry ->
            if (lockEntry.isLockedNow(nowMs)) {
                blockedPkgs.add(lockEntry.packageName)
            }
        }
        state.promises.forEach { contract ->
            val limitMins = contract.dailyMinutes
            if (limitMins <= 0) return@forEach
            val apps = state.promiseAppsMap[contract.id].orEmpty()
            if (apps.isEmpty()) return@forEach
            val limitMs = limitMins * 60_000L
            if (contract.mode == "SHARED_DURATION") {
                val totalUsedMs = apps.sumOf { app ->
                    state.todayAppUsageMs[app.packageName]
                        ?: ((state.todayAppUsageMinutes[app.packageName] ?: 0) * 60_000L)
                }
                if (totalUsedMs >= limitMs) {
                    apps.forEach { blockedPkgs.add(it.packageName) }
                }
            } else {
                apps.forEach { app ->
                    val usedMs = state.todayAppUsageMs[app.packageName]
                        ?: ((state.todayAppUsageMinutes[app.packageName] ?: 0) * 60_000L)
                    if (usedMs >= limitMs) {
                        blockedPkgs.add(app.packageName)
                    }
                }
            }
        }
        if (blockedPkgs.isEmpty()) return emptyList()
        return websiteBlockStore.getLinkedDomainPairs(context, blockedPkgs)
            .map { (domain, pkgOrLabel) ->
                domain to resolveAppLabel(pkgOrLabel).ifBlank { pkgOrLabel }
            }
    }

    // ── v6.0 Settings Actions ───────────────────────────────────────
    fun setFullScreenGrayscaleEnabled(enabled: Boolean) {
        viewModelScope.launch {
            appSettingPreference.setFullScreenGrayscaleEnabled(enabled)
            withContext(Dispatchers.IO) {
                ShizukuGrayscaleController.setFullScreenGrayscaleMode(context, enabled)
            }
        }
    }

    fun setUserEnableDumbPhone(enabled: Boolean) {
        viewModelScope.launch {
            if (!enabled && uiState.value.settings.isDumbPhoneActive()) return@launch
            appSettingPreference.setUserEnableDumbPhone(enabled)
            DumbPhoneHomeActivity.setHomeLauncherComponentEnabled(context, enabled)
            if (!enabled) {
                appSettingPreference.setDumbPhoneMode(false)
            }
            refreshPermissions()
        }
    }

    fun setDarkThemeEnabled(enabled: Boolean) {
        viewModelScope.launch {
            appSettingPreference.setDarkThemeEnabled(enabled)
        }
    }

    fun dismissWhatsNew() {
        viewModelScope.launch {
            val targetVersion = maxOf(
                BuildConfig.VERSION_CODE,
                _updateState.value.latestInfo?.versionCode ?: 0,
            )
            appSettingPreference.setLastSeenWhatsNewVersion(targetVersion)
        }
    }

    private fun computeDailyFocus7Days(usages: List<LockUsageEntity>): List<Pair<String, Int>> {
        val zone = ZoneId.systemDefault()
        val today = LocalDate.now()
        val dayNames = mapOf(
            DayOfWeek.MONDAY to "월",
            DayOfWeek.TUESDAY to "화",
            DayOfWeek.WEDNESDAY to "수",
            DayOfWeek.THURSDAY to "목",
            DayOfWeek.FRIDAY to "금",
            DayOfWeek.SATURDAY to "토",
            DayOfWeek.SUNDAY to "일",
        )
        val byDate = usages.groupBy {
            Instant.ofEpochMilli(it.startAt).atZone(zone).toLocalDate()
        }
        return (6 downTo 0).map { offset ->
            val d = today.minusDays(offset.toLong())
            val mins = byDate[d].orEmpty().sumOf { ((it.endAt - it.startAt) / 60_000L).coerceAtLeast(0L) }.toInt()
            (dayNames[d.dayOfWeek] ?: "") to mins
        }
    }

    fun refreshTodayAppUsage() {
        viewModelScope.launch {
            val (snap, hourly) = withContext(Dispatchers.IO) {
                val usm = context.getSystemService(Context.USAGE_STATS_SERVICE) as? UsageStatsManager
                val zone = ZoneId.systemDefault()
                val today = LocalDate.now(zone)
                val now = System.currentTimeMillis()
                val dayNames = mapOf(
                    DayOfWeek.MONDAY to "월",
                    DayOfWeek.TUESDAY to "화",
                    DayOfWeek.WEDNESDAY to "수",
                    DayOfWeek.THURSDAY to "목",
                    DayOfWeek.FRIDAY to "금",
                    DayOfWeek.SATURDAY to "토",
                    DayOfWeek.SUNDAY to "일",
                )
                val launcherPkgs = installedAppsFlow.value.map { it.packageName }.toSet()

                var todayMsMap = emptyMap<String, Long>()
                var todayMinMap = emptyMap<String, Int>()
                var todayLaunchMap = emptyMap<String, Int>()

                val dailyList = (6 downTo 0).map { offset ->
                    val d = today.minusDays(offset.toLong())
                    val dayStart = d.atStartOfDay(zone).toInstant().toEpochMilli()
                    val dayEnd = if (offset == 0) now else d.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
                    // Single Source of Truth (AppUsageCalculator) so 100% blocking == 100% UI display
                    val raw = if (offset == 0) {
                        AppUsageCalculator.getTodayUsageMsMap(context, now)
                    } else {
                        AppUsageCalculator.getUsageMapForRange(context, dayStart, dayEnd)
                    }
                    val filtered = if (launcherPkgs.isNotEmpty()) {
                        raw.filterKeys { it in launcherPkgs || it == context.packageName }
                    } else {
                        raw
                    }
                    if (offset == 0) {
                        todayMsMap = raw
                        todayMinMap = raw.mapValues { (_, ms) -> (ms / 60_000L).toInt() }
                        val launches = mutableMapOf<String, Int>()
                        val evs = usm?.let { runCatching { it.queryEvents(dayStart, dayEnd) }.getOrNull() }
                        if (evs != null) {
                            val ev = android.app.usage.UsageEvents.Event()
                            while (evs.hasNextEvent()) {
                                evs.getNextEvent(ev)
                                if (ev.eventType == android.app.usage.UsageEvents.Event.ACTIVITY_RESUMED) {
                                    val p = ev.packageName ?: continue
                                    launches[p] = (launches[p] ?: 0) + 1
                                }
                            }
                        }
                        todayLaunchMap = launches
                    }
                    val totalDayMins = (filtered.values.sum() / 60_000L).toInt().coerceAtMost(24 * 60)
                    (dayNames[d.dayOfWeek] ?: "") to totalDayMins
                }

                val todayTotal = dailyList.lastOrNull()?.second ?: 0
                val nonZeroDays = dailyList.count { it.second > 0 }.coerceAtLeast(1)
                val avg7d = dailyList.sumOf { it.second } / nonZeroDays

                val hourlyArr = AppUsageCalculator.getHourlyFocusMinutesToday(context, now)

                ScreenTimeSnapshot(
                    todayAppUsageMinutes = todayMinMap,
                    todayAppUsageMs = todayMsMap,
                    todayAppLaunchCounts = todayLaunchMap,
                    todayTotalMinutes = todayTotal,
                    avg7DayMinutes = avg7d,
                    daily7Days = dailyList,
                ) to hourlyArr
            }
            screenTimeFlow.value = snap
            _hourlyFocusMinutesToday.value = hourly
        }
    }

    /**
     * 앱 사용 시간 제한 생성 (해제 방지 잠금 중에도 신규 추가는 제한 강화이므로 항상 허용):
     * - shareTime = false: 선택한 앱마다 개별 제한 규칙/카드를 각각 추가
     * - shareTime = true: 선택한 앱들이 하루 제한 시간을 함께 공유(합산)하는 그룹 제한 1개 추가
     */
    fun createDailyAppLimit(
        dailyMinutes: Int,
        targetPackages: Set<String>,
        shareTime: Boolean = false,
    ) {
        viewModelScope.launch {
            val clampedMinutes = dailyMinutes.coerceIn(1, 24 * 60)
            val locked = isBlockSettingsLockedNow()
            if (!appSettingPreference.canTightenDailyAppLimit(null, clampedMinutes, locked)) return@launch

            val selectedApps = installedAppsFlow.value.filter { it.packageName in targetPackages }
            if (selectedApps.isEmpty()) return@launch

            if (shareTime && selectedApps.size > 1) {
                val targetSet = selectedApps.map { it.packageName }.toSet()
                val alreadyExists = uiState.value.promises.any { p ->
                    p.dailyMinutes == clampedMinutes &&
                        uiState.value.promiseAppsMap[p.id].orEmpty().map { it.packageName }.toSet() == targetSet
                }
                if (alreadyExists) return@launch
                val contractId = promiseDao.insertContract(
                    PromiseContractEntity(
                        dailyCount = 1,
                        minutesPerUse = clampedMinutes,
                        dailyMinutes = clampedMinutes,
                        mode = "SHARED_DURATION",
                        activeDays = "1,2,3,4,5,6,7",
                        signedAt = System.currentTimeMillis(),
                        signature = "",
                    ),
                ).toInt()
                promiseDao.insertApps(selectedApps.map { PromiseAppEntity(contractId, it.packageName, it.name) })
            } else {
                for (app in selectedApps) {
                    val alreadyExists = uiState.value.promises.any { p ->
                        p.dailyMinutes == clampedMinutes &&
                            uiState.value.promiseAppsMap[p.id].orEmpty().let { list ->
                                list.size == 1 && list.first().packageName == app.packageName
                            }
                    }
                    if (alreadyExists) continue
                    val contractId = promiseDao.insertContract(
                        PromiseContractEntity(
                            dailyCount = 1,
                            minutesPerUse = clampedMinutes,
                            dailyMinutes = clampedMinutes,
                            mode = "DURATION",
                            activeDays = "1,2,3,4,5,6,7",
                            signedAt = System.currentTimeMillis(),
                            signature = "",
                        ),
                    ).toInt()
                    promiseDao.insertApps(listOf(PromiseAppEntity(contractId, app.packageName, app.name)))
                }
            }
            refreshTodayAppUsage()
        }
    }

    private fun computeStreakDays(usages: List<LockUsageEntity>): Int {
        val completed = pony.tothemoon.core.database.SessionHistory.streakEligible(usages)
        if (completed.isEmpty()) return 0
        val zone = ZoneId.systemDefault()
        val dates = completed.map { Instant.ofEpochMilli(it.startAt).atZone(zone).toLocalDate() }.toSet()
        var streak = 0
        var cursor = LocalDate.now()
        while (cursor in dates) {
            streak++
            cursor = cursor.minusDays(1)
        }
        return streak
    }

    fun checkForUpdates(force: Boolean = false) = checkForAppUpdate(silent = false, force = force)

    fun checkForAppUpdate(silent: Boolean = false, force: Boolean = false) {
        if ((_updateState.value.isChecking && !force) || _updateState.value.isDownloading) return
        val manifestUrl = BuildConfig.UPDATE_MANIFEST_URL.trim()
        if (manifestUrl.isBlank()) {
            if (!silent) {
                _updateState.value = _updateState.value.copy(
                    isChecking = false,
                    hasUpdate = false,
                    statusMessage = "현재 최신 버전(v${BuildConfig.VERSION_NAME})을 사용 중입니다.",
                    errorMessage = null,
                )
            }
            return
        }
        viewModelScope.launch {
            _updateState.value = _updateState.value.copy(
                isChecking = true,
                errorMessage = if (silent) _updateState.value.errorMessage else null,
            )
            runCatching {
                AppUpdateManager.fetchLatestInfo(
                    manifestUrl = manifestUrl,
                    context = context,
                    force = force,
                )
            }.onSuccess { info ->
                if (info == null) {
                    _updateState.value = _updateState.value.copy(
                        isChecking = false,
                        hasUpdate = false,
                        statusMessage = "현재 최신 버전(v${BuildConfig.VERSION_NAME})입니다.",
                    )
                } else {
                    val rc = remoteControlRepository.state.value
                    val hasNew = UpdatePolicy.isNewerVersion(BuildConfig.VERSION_CODE, info.versionCode, info.apkUrl)
                    val remoteForce = rc.forceUpdate &&
                        (rc.latestVersionCode > BuildConfig.VERSION_CODE || rc.minSupportedVersionCode > BuildConfig.VERSION_CODE)
                    val remoteMinRequired = rc.minSupportedVersionCode > 0 &&
                        BuildConfig.VERSION_CODE < rc.minSupportedVersionCode
                    val forceRequired = hasNew && (
                        info.forceUpdate ||
                            (info.minSupportedVersionCode > 0 && BuildConfig.VERSION_CODE < info.minSupportedVersionCode) ||
                            remoteForce ||
                            remoteMinRequired
                        )
                    val devCode = _updateState.value.deviceCode.ifBlank {
                        AppUpdateManager.getDeviceCode(context)
                    }
                    val cachedReady = hasNew &&
                        AppUpdateManager.getCachedApkIfReady(context, info.versionCode) != null
                    _updateState.value = _updateState.value.copy(
                        isChecking = false,
                        latestInfo = info,
                        hasUpdate = hasNew,
                        isUpdateReadyToInstall = cachedReady,
                        isForceUpdateRequired = forceRequired,
                        isServicePaused = info.servicePaused,
                        pauseTitle = info.pauseTitle,
                        pauseMessage = info.pauseMessage,
                        deviceCode = devCode,
                        allowReservation = true,
                        allowStats = true,
                        allowGrayscale = true,
                        statusMessage = when {
                            cachedReady -> "신규 버전 v${info.versionName} 설치 준비 완료"
                            hasNew -> "신규 버전 v${info.versionName} 확인됨"
                            else -> "현재 최신 버전(v${BuildConfig.VERSION_NAME})입니다."
                        },
                        errorMessage = if (silent) _updateState.value.errorMessage else null,
                    )

                    // 강제 OTA가 필요한 상태에서 활성 잠금이 진행 중인 경우 처리
                    val isLockActive = uiState.value.activeTimer != null
                    if (forceRequired && isLockActive && forceOtaAttemptedVersionCode != info.versionCode) {
                        forceOtaAttemptedVersionCode = info.versionCode
                        handleForceOtaDuringActiveLock(info)
                    } else if (hasNew && !cachedReady && prefetchingVersionCode != info.versionCode) {
                        prefetchingVersionCode = info.versionCode
                        viewModelScope.launch {
                            runCatching {
                                AppUpdateManager.downloadApk(
                                    context = context,
                                    versionCode = info.versionCode,
                                    rawApkUrl = info.apkUrl,
                                    expectedSha256 = info.apkSha256,
                                    onProgress = {},
                                )
                            }.onSuccess {
                                _updateState.value = _updateState.value.copy(
                                    isUpdateReadyToInstall = true,
                                    downloadProgress = 100,
                                    statusMessage = "신규 버전 v${info.versionName} 설치 준비 완료",
                                )
                            }.onFailure {
                                prefetchingVersionCode = -1
                            }
                        }
                    }
                }
            }.onFailure { err ->
                _updateState.value = _updateState.value.copy(
                    isChecking = false,
                    errorMessage = if (silent) _updateState.value.errorMessage else "업데이트 확인 실패: ${err.message?.take(60) ?: "네트워크 오류"}",
                )
            }
        }
    }

    private fun handleForceOtaDuringActiveLock(info: pony.tothemoon.focusguard.update.AppUpdateInfo) {
        viewModelScope.launch {
            val hasShizuku = withContext(Dispatchers.IO) {
                ShizukuGrayscaleController.hasShizukuPermission()
            }
            if (hasShizuku) {
                runCatching {
                    val file = AppUpdateManager.downloadApk(
                        context = context,
                        versionCode = info.versionCode,
                        rawApkUrl = info.apkUrl,
                                    expectedSha256 = info.apkSha256,
                        onProgress = {},
                    )
                    AppUpdateManager.installApkSmart(context, file) {
                        LockAccessibilityService.allowForceOtaInstallerUntilMs =
                            System.currentTimeMillis() + 90_000L
                    }
                }
            } else {
                val downloaded = AppUpdateManager.preDownloadForPendingInstall(
                    context = context,
                    apkUrl = info.apkUrl,
                    versionCode = info.versionCode,
                    expectedSha256 = info.apkSha256,
                )
                if (downloaded != null) {
                    _updateState.value = _updateState.value.copy(
                        isUpdateReadyToInstall = true,
                        downloadProgress = 100,
                        statusMessage = "필수 업데이트 v${info.versionName} 사전 다운로드 완료",
                    )
                }
            }
        }
    }

    fun startApkUpdateDownload(activityContext: Context) {
        val info = _updateState.value.latestInfo ?: return
        if (info.apkUrl.isBlank() || _updateState.value.isDownloading) return

        val onBeforeLaunchInstaller: () -> Unit = {
            LockAccessibilityService.allowForceOtaInstallerUntilMs =
                System.currentTimeMillis() + 90_000L
        }

        val cached = AppUpdateManager.getCachedApkIfReady(context, info.versionCode)
        if (cached != null) {
            viewModelScope.launch {
                val hasShizuku = ShizukuGrayscaleController.hasShizukuPermission()
                if (hasShizuku) {
                    _updateState.value = _updateState.value.copy(
                        isDownloading = true,
                        downloadProgress = 100,
                        errorMessage = null,
                        statusMessage = "Shizuku로 즉시 자동 설치 중...",
                    )
                }
                val result = AppUpdateManager.installApkSmart(
                    context = activityContext,
                    apkFile = cached,
                    onBeforeLaunch = onBeforeLaunchInstaller,
                )
                _updateState.value = _updateState.value.copy(
                    isDownloading = false,
                    downloadProgress = 100,
                    errorMessage = null,
                    statusMessage = when (result) {
                        "SHIZUKU_INSTALLED" -> "Shizuku 자동 설치 완료"
                        "SYSTEM_INSTALLER" -> "다운로드된 파일로 즉시 설치를 실행합니다."
                        else -> "'이 출처 허용'을 켠 뒤 다시 설치 버튼을 눌러주세요."
                    },
                )
            }
            return
        }

        viewModelScope.launch {
            _updateState.value = _updateState.value.copy(
                isDownloading = true,
                downloadProgress = 0,
                errorMessage = null,
                statusMessage = "신규 버전 APK 다운로드 중...",
            )
            runCatching {
                AppUpdateManager.downloadApk(
                    context = context,
                    versionCode = info.versionCode,
                    rawApkUrl = info.apkUrl,
                                    expectedSha256 = info.apkSha256,
                    onProgress = { pct ->
                        _updateState.value = _updateState.value.copy(downloadProgress = pct)
                    },
                )
            }.onSuccess { file ->
                val result = AppUpdateManager.installApkSmart(
                    context = activityContext,
                    apkFile = file,
                    onBeforeLaunch = onBeforeLaunchInstaller,
                )
                _updateState.value = _updateState.value.copy(
                    isDownloading = false,
                    downloadProgress = 100,
                    isUpdateReadyToInstall = true,
                    statusMessage = when (result) {
                        "SHIZUKU_INSTALLED" -> "Shizuku 자동 설치 완료"
                        "SYSTEM_INSTALLER" -> "다운로드 완료 · 설치 화면을 실행합니다."
                        else -> "'이 출처 허용'을 켠 뒤 다시 설치 버튼을 눌러주세요."
                    },
                )
            }.onFailure { err ->
                _updateState.value = _updateState.value.copy(
                    isDownloading = false,
                    errorMessage = "다운로드 오류: ${err.message?.take(60) ?: "네트워크 확인 필요"}",
                )
            }
        }
    }

    fun refreshPermissions() {
        val overlay = Settings.canDrawOverlays(context)
        val appOps = context.getSystemService(Context.APP_OPS_SERVICE) as AppOpsManager
        @Suppress("DEPRECATION")
        val usageMode = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.Q) {
            appOps.unsafeCheckOpNoThrow(
                AppOpsManager.OPSTR_GET_USAGE_STATS,
                Process.myUid(),
                context.packageName,
            )
        } else {
            appOps.checkOpNoThrow(
                AppOpsManager.OPSTR_GET_USAGE_STATS,
                Process.myUid(),
                context.packageName,
            )
        }
        val usageStats = usageMode == AppOpsManager.MODE_ALLOWED

        val enabledServices = Settings.Secure.getString(
            context.contentResolver,
            Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES,
        ).orEmpty()
        val expectedService = "${context.packageName}/${LockAccessibilityService::class.java.name}"
        val accessibility = enabledServices.contains(expectedService) ||
            enabledServices.contains("${context.packageName}/.feature.timer.service.LockAccessibilityService")
        if (accessibility) {
            context.getSharedPreferences("deepoff_terms_prefs", Context.MODE_PRIVATE)
                .edit()
                .putBoolean("accessibility_was_enabled", true)
                .apply()
        }

        val dpm = context.getSystemService(Context.DEVICE_POLICY_SERVICE) as DevicePolicyManager
        val admin = dpm.isAdminActive(ComponentName(context, AdminReceiver::class.java))

        val homeIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
        val defaultHomePkg = context.packageManager.resolveActivity(homeIntent, 0)?.activityInfo?.packageName
        val isDefaultHome = defaultHomePkg == context.packageName

        // NOTE: 삼성 One UI 커스텀 위젯/배경화면 초기화 방지를 위해
        // refreshPermissions()에서는 절대 DumbPhoneHomeActivity 컴포넌트를 변경하지 않는다.
        // 오직 사용자가 설정 > 추가 기능 관리에서 setUserEnableDumbPhone()을 명시적으로 토글할 때만 변경한다.

        permissionFlow.value = PermissionStatus(
            overlay = overlay,
            usageStats = usageStats,
            accessibility = accessibility,
            deviceAdmin = admin,
            isDefaultHomeLauncher = isDefaultHome,
        )
    }

    private fun loadInstalledApps() {
        viewModelScope.launch {
            val apps = withContext(Dispatchers.IO) {
                val pm = context.packageManager
                val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
                pm.queryIntentActivities(intent, 0)
                    .mapNotNull { ri ->
                        val pkg = ri.activityInfo?.packageName ?: return@mapNotNull null
                        if (pkg == context.packageName) return@mapNotNull null
                        AppInfo(
                            name = ri.loadLabel(pm).toString(),
                            packageName = pkg,
                        )
                    }
                    .distinctBy { it.packageName }
                    .sortedBy { it.name }
            }
            installedAppsFlow.value = apps
            refreshTodayAppUsage()
            withContext(Dispatchers.IO) {
                pony.tothemoon.focusguard.ui.AppIconCache.preload(context, apps.map { it.packageName })
            }
        }
    }

    fun startImmediateLock(minutes: Int, lockType: LockType, selectedPackages: Set<String>) {
        if (minutes <= 0) return
        viewModelScope.launch {
            val dangerMode = appSettingPreference.settingsFlow.first().dangerModeEnabled
            val maxMinutes = if (dangerMode) MAX_SEVEN_DAYS_MINUTES.toInt() else MAX_NORMAL_LOCK_MINUTES
            val clampedMinutes = minutes.coerceIn(1, maxMinutes)
            val blocked = if (lockType == LockType.APP_LOCK) {
                installedAppsFlow.value.filter { it.packageName in selectedPackages }
            } else {
                emptyList()
            }
            val timer = TimerInfo(
                hours = clampedMinutes / 60,
                minutes = clampedMinutes % 60,
                lockType = lockType,
                lockTrigger = LockTrigger.IMMEDIATE,
                blockedApps = blocked,
                durationMs = clampedMinutes * 60_000L,
            )
            lockController.startLock(timer)
            currentUser.value?.let { syncFocusStatsInternal(it) }
        }
    }

    fun setDangerModeEnabled(enabled: Boolean) {
        if (!enabled && uiState.value.activeTimer != null) return
        viewModelScope.launch { appSettingPreference.setDangerModeEnabled(enabled) }
    }

    fun upgradeToPhoneLock() {
        viewModelScope.launch { lockController.upgradeToPhoneLock() }
    }

    fun isLockScheduledOn(lock: ReservedLockEntity, date: LocalDate): Boolean {
        return lockScheduler.isScheduledOn(lock, date)
    }

    fun setPreventEditReservedLock(enabled: Boolean) {
        viewModelScope.launch {
            if (!enabled) {
                val snap = appSettingPreference.settingsFlow.first()
                if (snap.isBlockSettingsLocked() || isAnyReservationImminent()) return@launch
            }
            appSettingPreference.setPreventEditReservedLock(enabled, 60)
        }
    }

    fun isAnyReservationImminent(): Boolean {
        val snap = uiState.value.settings
        return uiState.value.reservedLocks.any { lock ->
            lock.isEnabled && lockScheduler.isEditLocked(lock, snap.preventEditMinutesBefore)
        }
    }

    fun ensureActiveLockRestored() {
        viewModelScope.launch {
            val active = timerPreference.activeTimerFlow.first()
            if (active != null && active.isActive()) {
                val needsRestore = when (active.lockType) {
                    LockType.PHONE_LOCK -> !pony.tothemoon.feature.timer.service.LockScreenService.isLockOverlayActive
                    LockType.APP_LOCK -> !pony.tothemoon.app_lock.AppLockService.isRunning
                }
                if (needsRestore) {
                    lockController.restoreActiveLock(active)
                }
            }
            val metaPrefs = context.getSharedPreferences("deepoff_terms_prefs", Context.MODE_PRIVATE)
            val hadAccessibility = metaPrefs.getBoolean("accessibility_was_enabled", false)
            val strictOn = appSettingPreference.settingsFlow.first().shizukuStrictLockEnabled
            if ((hadAccessibility || strictOn) &&
                !ShizukuGrayscaleController.isAccessibilityEnabledLocally(context) &&
                ShizukuGrayscaleController.hasShizukuPermission()
            ) {
                val healed = withContext(Dispatchers.IO) {
                    ShizukuGrayscaleController.ensureAccessibilityEnabledViaShizuku(context)
                }
                if (healed) refreshPermissions()
            }
        }
    }

    fun addReservedLock(
        label: String,
        startHour: Int,
        startMinute: Int,
        endHour: Int,
        endMinute: Int,
        repeatType: String = "WEEKLY",
        daysOfWeek: Set<Int> = setOf(1, 2, 3, 4, 5, 6, 7),
        specificDates: Set<LocalDate> = emptySet(),
        repeatStartDate: String? = null,
        repeatEndDate: String? = null,
        blockedPackages: Set<String> = emptySet(),
        isDumbPhone: Boolean = false,
    ) {
        viewModelScope.launch {
            val blockedAppsList = if (!isDumbPhone && blockedPackages.isNotEmpty()) {
                installedAppsFlow.value.filter { it.packageName in blockedPackages }
            } else {
                emptyList()
            }
            val blackAppsJson = if (blockedAppsList.isNotEmpty()) {
                kotlinx.serialization.json.Json.encodeToString(
                    kotlinx.serialization.builtins.ListSerializer(AppInfo.serializer()),
                    blockedAppsList,
                )
            } else {
                "[]"
            }
            val defaultLabel = when {
                isDumbPhone -> "예약 바보폰"
                blockedAppsList.isNotEmpty() -> "예약 앱 잠금"
                else -> "예약 집중"
            }
            val entity = ReservedLockEntity(
                label = label.ifBlank { defaultLabel },
                startHour = startHour,
                startMinute = startMinute,
                endHour = endHour,
                endMinute = endMinute,
                daysOfWeek = daysOfWeek.sorted().joinToString(","),
                repeatType = repeatType,
                specificDates = specificDates.sorted().joinToString(",") { it.toString() },
                anchorDate = repeatStartDate?.takeIf { it.isNotBlank() } ?: LocalDate.now().toString(),
                repeatStartDate = repeatStartDate?.takeIf { it.isNotBlank() },
                repeatEndDate = repeatEndDate?.takeIf { it.isNotBlank() },
                isEnabled = true,
                blackApps = blackAppsJson,
                isPomodoro = false,
                isDumbPhone = isDumbPhone,
            )
            val id = reservedLockDao.upsert(entity).toInt()
            lockScheduler.scheduleReservedLock(entity.copy(id = id))
        }
    }

    fun addBlockedSite(site: String) {
        val clean = site.trim()
        if (clean.isBlank()) return
        websiteBlockStore.addBlockedHost(clean)
        viewModelScope.launch {
            val current = appSettingPreference.settingsFlow.first().blockedSites
            appSettingPreference.setBlockedSites(current + clean)
        }
    }

    private suspend fun isBlockSettingsLockedNow(): Boolean =
        appSettingPreference.settingsFlow.first().isBlockSettingsLocked()

    fun setBlockSettingsLock(durationMinutes: Long) {
        val clamped = durationMinutes.coerceIn(1L, MAX_SEVEN_DAYS_MINUTES)
        viewModelScope.launch {
            val until = System.currentTimeMillis() + clamped * 60_000L
            appSettingPreference.setBlockSettingsLockedUntil(until)
        }
    }

    fun lockBlockSettingsForMinutes(minutes: Int) {
        if (minutes <= 0) return
        setBlockSettingsLock(minutes.toLong())
    }

    fun setUiThemeStyle(style: String) {
        viewModelScope.launch { appSettingPreference.setUiThemeStyle(style) }
    }

    fun startDumbPhoneForMinutes(minutes: Int) {
        if (minutes <= 0) return
        viewModelScope.launch {
            val endAt = System.currentTimeMillis() + minutes * 60_000L
            appSettingPreference.setDumbPhoneMode(enabled = true, endAtMillis = endAt)
        }
    }

    fun removeBlockedSite(site: String) {
        viewModelScope.launch {
            val snap = appSettingPreference.settingsFlow.first()
            if (snap.isBlockSettingsLocked()) return@launch
            websiteBlockStore.removeBlockedHost(site, antiBypassActive = false)
            appSettingPreference.setBlockedSites(snap.blockedSites - site)
        }
    }

    fun toggleBehaviorPreset(presetId: String) {
        viewModelScope.launch {
            val snap = appSettingPreference.settingsFlow.first()
            val current = snap.blockedBehaviorPresets
            if (presetId in current && snap.isBlockSettingsLocked()) return@launch
            val next = if (presetId in current) current - presetId else current + presetId
            appSettingPreference.setBlockedBehaviorPresets(next)
        }
    }

    fun addCustomBehaviorKeyword(keyword: String) {
        val clean = keyword.trim()
        if (clean.isBlank()) return
        viewModelScope.launch {
            val current = appSettingPreference.settingsFlow.first().customBehaviorKeywords
            appSettingPreference.setCustomBehaviorKeywords(current + clean)
        }
    }

    fun removeCustomBehaviorKeyword(keyword: String) {
        viewModelScope.launch {
            val snap = appSettingPreference.settingsFlow.first()
            if (snap.isBlockSettingsLocked()) return@launch
            appSettingPreference.setCustomBehaviorKeywords(snap.customBehaviorKeywords - keyword)
        }
    }

    fun addBlockedInputKeyword(keyword: String) {
        val clean = keyword.trim()
        if (clean.isBlank()) return
        viewModelScope.launch {
            val current = appSettingPreference.settingsFlow.first().blockedInputKeywords
            appSettingPreference.setBlockedInputKeywords(current + clean)
        }
    }

    fun removeBlockedInputKeyword(keyword: String) {
        viewModelScope.launch {
            val snap = appSettingPreference.settingsFlow.first()
            if (snap.isBlockSettingsLocked()) return@launch
            appSettingPreference.setBlockedInputKeywords(snap.blockedInputKeywords - keyword)
        }
    }

    fun setBlockIncognito(enabled: Boolean) {
        viewModelScope.launch {
            if (!enabled && isBlockSettingsLockedNow()) return@launch
            appSettingPreference.setBlockIncognito(enabled)
        }
    }

    fun setAutoLockOnCharging(enabled: Boolean) {
        viewModelScope.launch { appSettingPreference.setAutoLockOnCharging(enabled) }
    }

    fun setQuoteCategory(category: String) {
        viewModelScope.launch { appSettingPreference.setQuoteCategory(category) }
    }

    fun setCustomQuote(message: String) {
        viewModelScope.launch { appSettingPreference.setLockScreenMessage(message) }
    }

    fun toggleSkipReservedLockOnDate(lock: ReservedLockEntity, date: LocalDate) {
        viewModelScope.launch {
            val snap = appSettingPreference.settingsFlow.first()
            if (snap.preventEditReservedLock &&
                lockScheduler.isEditLocked(lock, snap.preventEditMinutesBefore)
            ) {
                return@launch
            }
            val iso = date.toString()
            val current = lock.skippedDate
                ?.split(",")
                ?.map { it.trim() }
                ?.filter { it.isNotBlank() }
                ?.toMutableSet()
                ?: mutableSetOf()
            if (iso in current) current.remove(iso) else current.add(iso)
            val updated = lock.copy(skippedDate = current.sorted().joinToString(",").ifBlank { null })
            reservedLockDao.update(updated)
            lockScheduler.scheduleReservedLock(updated)
        }
    }

    fun toggleReservedLock(lock: ReservedLockEntity) {
        viewModelScope.launch {
            val snap = uiState.value.settings
            if (snap.preventEditReservedLock && lockScheduler.isEditLocked(lock, snap.preventEditMinutesBefore)) {
                return@launch
            }
            val updated = lock.copy(isEnabled = !lock.isEnabled)
            reservedLockDao.update(updated)
            if (updated.isEnabled) {
                lockScheduler.scheduleReservedLock(updated)
            } else {
                lockScheduler.cancelReservedLock(updated.id)
            }
        }
    }

    fun deleteReservedLock(lock: ReservedLockEntity) {
        viewModelScope.launch {
            val snap = uiState.value.settings
            if (snap.preventEditReservedLock && lockScheduler.isEditLocked(lock, snap.preventEditMinutesBefore)) {
                return@launch
            }
            lockScheduler.cancelReservedLock(lock.id)
            reservedLockDao.delete(lock)
        }
    }

    fun createPromiseContract(dailyCount: Int, minutesPerUse: Int, signature: String, targetPackages: Set<String>) {
        viewModelScope.launch {
            val contractId = promiseDao.insertContract(
                PromiseContractEntity(
                    dailyCount = dailyCount,
                    minutesPerUse = minutesPerUse,
                    activeDays = "1,2,3,4,5,6,7",
                    signedAt = System.currentTimeMillis(),
                    signature = signature.ifBlank { "집중 약속 서명" },
                ),
            ).toInt()
            val apps = installedAppsFlow.value
                .filter { it.packageName in targetPackages }
                .map { PromiseAppEntity(contractId, it.packageName, it.name) }
            if (apps.isNotEmpty()) {
                promiseDao.insertApps(apps)
            }
        }
    }

    fun deletePromise(contractId: Int) {
        viewModelScope.launch {
            if (isBlockSettingsLockedNow()) return@launch
            promiseDao.deleteContract(contractId)
        }
    }

    fun updateDailyAppLimit(
        contractId: Int,
        dailyMinutes: Int,
        updatedPackages: Set<String>? = null,
    ) {
        viewModelScope.launch {
            val clamped = dailyMinutes.coerceIn(1, 24 * 60)
            val locked = isBlockSettingsLockedNow()
            val existing = uiState.value.promises.firstOrNull { it.id == contractId }
            if (updatedPackages != null) {
                if (updatedPackages.isEmpty()) return@launch
                val existingAppEntities = uiState.value.promiseAppsMap[contractId].orEmpty()
                val existingPackages = existingAppEntities.map { it.packageName }.toSet()
                if (locked) {
                    val existingMins = existing?.dailyMinutes ?: return@launch
                    val containsAllExisting = updatedPackages.containsAll(existingPackages)
                    val notLoosened = clamped <= existingMins
                    val tightened = clamped < existingMins || updatedPackages.size > existingPackages.size
                    if (!containsAllExisting || !notLoosened || !tightened) {
                        return@launch
                    }
                }
                val installedByPkg = uiState.value.installedApps.associateBy { it.packageName }
                val existingByPkg = existingAppEntities.associateBy { it.packageName }
                val newApps = updatedPackages.map { pkg ->
                    val name = installedByPkg[pkg]?.name ?: existingByPkg[pkg]?.name ?: pkg
                    PromiseAppEntity(
                        contractId = contractId,
                        packageName = pkg,
                        name = name,
                    )
                }
                promiseDao.deleteAppsForContract(contractId)
                promiseDao.insertApps(newApps)
            } else {
                if (!appSettingPreference.canTightenDailyAppLimit(existing?.dailyMinutes, clamped, locked)) {
                    return@launch
                }
            }
            promiseDao.updateDailyMinutes(contractId, clamped)
            refreshTodayAppUsage()
        }
    }

    fun updateReservedLock(
        id: Int,
        label: String,
        startHour: Int,
        startMinute: Int,
        endHour: Int,
        endMinute: Int,
        repeatType: String,
        daysOfWeek: Set<Int>,
        specificDates: Set<LocalDate>,
        repeatStartDate: String? = null,
        repeatEndDate: String? = null,
        blockedPackages: Set<String>? = null,
        isDumbPhone: Boolean? = null,
    ) {
        viewModelScope.launch {
            val existing = uiState.value.reservedLocks.firstOrNull { it.id == id } ?: return@launch
            val snap = uiState.value.settings
            if (snap.preventEditReservedLock && lockScheduler.isEditLocked(existing, snap.preventEditMinutesBefore)) {
                return@launch
            }
            val resolvedDumbPhone = isDumbPhone ?: existing.isDumbPhone
            val resolvedBlackAppsJson = if (blockedPackages != null) {
                if (resolvedDumbPhone || blockedPackages.isEmpty()) {
                    "[]"
                } else {
                    val blockedAppsList = installedAppsFlow.value.filter { it.packageName in blockedPackages }
                    kotlinx.serialization.json.Json.encodeToString(
                        kotlinx.serialization.builtins.ListSerializer(AppInfo.serializer()),
                        blockedAppsList,
                    )
                }
            } else {
                existing.blackApps
            }
            val updated = existing.copy(
                label = label.ifBlank { existing.label },
                startHour = startHour,
                startMinute = startMinute,
                endHour = endHour,
                endMinute = endMinute,
                daysOfWeek = daysOfWeek.sorted().joinToString(","),
                repeatType = repeatType,
                specificDates = specificDates.sorted().joinToString(",") { it.toString() },
                repeatStartDate = repeatStartDate?.takeIf { it.isNotBlank() },
                repeatEndDate = repeatEndDate?.takeIf { it.isNotBlank() },
                blackApps = resolvedBlackAppsJson,
                isDumbPhone = resolvedDumbPhone,
            )
            reservedLockDao.update(updated)
            lockScheduler.cancelReservedLock(updated.id)
            if (updated.isEnabled) {
                lockScheduler.scheduleReservedLock(updated)
            }
        }
    }

    fun updateReservedLock(lock: ReservedLockEntity) {
        viewModelScope.launch {
            val existing = uiState.value.reservedLocks.firstOrNull { it.id == lock.id } ?: return@launch
            val snap = uiState.value.settings
            if (snap.preventEditReservedLock && lockScheduler.isEditLocked(existing, snap.preventEditMinutesBefore)) {
                return@launch
            }
            reservedLockDao.update(lock)
            lockScheduler.cancelReservedLock(lock.id)
            if (lock.isEnabled) {
                lockScheduler.scheduleReservedLock(lock)
            }
        }
    }

    fun setIronWall(enabled: Boolean) {
        viewModelScope.launch { appSettingPreference.setIronWall(enabled) }
    }

    fun setShortFormBlock(platform: ShortFormPlatform, enabled: Boolean) {
        viewModelScope.launch {
            if (!enabled && isBlockSettingsLockedNow()) return@launch
            appSettingPreference.setShortFormBlock(platform, enabled)
        }
    }

    fun setEmergencyMission(mission: EmergencyDismissMission) {
        viewModelScope.launch { appSettingPreference.setEmergencyMission(mission) }
    }

    private suspend fun isAnyProtectionActiveNow(): Boolean {
        val activeTimer = timerPreference.activeTimerFlow.first()?.takeIf { it.isActive() }
        val settings = appSettingPreference.settingsFlow.first()
        return activeTimer != null || settings.isBlockSettingsLocked() || settings.isDumbPhoneActive()
    }

    fun setDumbPhoneMode(enabled: Boolean) {
        viewModelScope.launch {
            if (!enabled && appSettingPreference.settingsFlow.first().isDumbPhoneActive()) return@launch
            appSettingPreference.setDumbPhoneMode(enabled)
        }
    }

    fun setSnsLowStimulusEnabled(enabled: Boolean) {
        viewModelScope.launch { appSettingPreference.setSnsLowStimulusEnabled(enabled) }
    }

    fun setSnsLowStimulusLevel(level: Int) {
        viewModelScope.launch { appSettingPreference.setSnsLowStimulusLevel(level) }
    }

    fun setSnsLowStimulusApps(apps: Set<String>) {
        viewModelScope.launch { appSettingPreference.setSnsLowStimulusApps(apps) }
    }

    fun setShizukuStrictLockEnabled(enabled: Boolean) {
        viewModelScope.launch {
            if (!enabled && isAnyProtectionActiveNow()) return@launch
            appSettingPreference.setShizukuStrictLockEnabled(enabled)
        }
    }

    fun setStudyNudgeEnabled(enabled: Boolean) {
        viewModelScope.launch { appSettingPreference.setStudyNudgeEnabled(enabled) }
    }

    fun setStudyNudgeTone(tone: String) {
        viewModelScope.launch { appSettingPreference.setStudyNudgeTone(tone) }
    }

    fun toggleAllowedApp(packageName: String) {
        viewModelScope.launch {
            if (isAnyProtectionActiveNow()) return@launch
            val current = appSettingPreference.settingsFlow.first().allowedApps
            val next = if (packageName in current) current - packageName else current + packageName
            appSettingPreference.setAllowedApps(next)
        }
    }

    fun seedDefaultAllowedAppsForNewUser() {
        viewModelScope.launch(Dispatchers.IO) {
            val prefs = context.getSharedPreferences("deepoff_terms_prefs", Context.MODE_PRIVATE)
            if (prefs.getBoolean("default_allowed_seeded_v1", false)) return@launch

            val current = appSettingPreference.settingsFlow.first().allowedApps
            if (current.isNotEmpty()) {
                prefs.edit().putBoolean("default_allowed_seeded_v1", true).apply()
                return@launch
            }

            val pm = context.packageManager
            val defaults = linkedSetOf<String>()

            fun addIfLaunchable(pkg: String?) {
                if (pkg.isNullOrBlank()) return
                if (pm.getLaunchIntentForPackage(pkg) != null) {
                    defaults.add(pkg)
                }
            }

            val defaultDialer = runCatching {
                val tm = context.getSystemService(Context.TELECOM_SERVICE) as? android.telecom.TelecomManager
                tm?.defaultDialerPackage
            }.getOrNull()
            addIfLaunchable(defaultDialer)
            if (defaults.isEmpty()) {
                val resolvedDial = runCatching {
                    pm.resolveActivity(
                        Intent(Intent.ACTION_DIAL),
                        android.content.pm.PackageManager.MATCH_DEFAULT_ONLY,
                    )?.activityInfo?.packageName
                }.getOrNull()
                addIfLaunchable(resolvedDial)
            }
            if (defaults.isEmpty()) {
                listOf("com.samsung.android.dialer", "com.google.android.dialer", "com.android.dialer")
                    .firstOrNull { pm.getLaunchIntentForPackage(it) != null }
                    ?.let { defaults.add(it) }
            }

            val beforeSmsCount = defaults.size
            val defaultSms = runCatching {
                android.provider.Telephony.Sms.getDefaultSmsPackage(context)
            }.getOrNull()
            addIfLaunchable(defaultSms)
            if (defaults.size == beforeSmsCount) {
                val resolvedSms = runCatching {
                    pm.resolveActivity(
                        Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_APP_MESSAGING),
                        android.content.pm.PackageManager.MATCH_DEFAULT_ONLY,
                    )?.activityInfo?.packageName
                }.getOrNull()
                addIfLaunchable(resolvedSms)
            }
            if (defaults.size == beforeSmsCount) {
                listOf("com.samsung.android.messaging", "com.google.android.apps.messaging", "com.android.mms")
                    .firstOrNull { pm.getLaunchIntentForPackage(it) != null }
                    ?.let { defaults.add(it) }
            }

            if (defaults.isNotEmpty()) {
                appSettingPreference.setAllowedApps(defaults)
            }
            prefs.edit().putBoolean("default_allowed_seeded_v1", true).apply()
        }
    }

    fun toggleDumbPhoneApp(packageName: String) {
        viewModelScope.launch {
            val current = appSettingPreference.settingsFlow.first().dumbPhoneApps
            val next = if (packageName in current) current - packageName else current + packageName
            appSettingPreference.setDumbPhoneApps(next)
        }
    }

    companion object {
        const val MAX_NORMAL_LOCK_MINUTES = 24 * 60 // 1440 (24시간)
        const val MAX_SEVEN_DAYS_MINUTES = 7L * 24L * 60L // 10080 (7일)
    }
}
