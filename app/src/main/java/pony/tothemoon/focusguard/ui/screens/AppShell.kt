package pony.tothemoon.focusguard.ui.screens

import pony.tothemoon.focusguard.ui.theme.DeepOff
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.background
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Brush
import android.Manifest
import android.app.AlarmManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LifecycleResumeEffect
import pony.tothemoon.core.database.ReservedLockEntity
import pony.tothemoon.core.friendalarm.FriendAlarmLocalStore
import pony.tothemoon.core.friendalarm.ProfileCharacter
import pony.tothemoon.core.friendalarm.StoredAlarm
import pony.tothemoon.core.model.LockType
import pony.tothemoon.core.safety.EmergencyUnlockSettings
import pony.tothemoon.core.safety.EmergencyUnlockState
import pony.tothemoon.core.usage.UsageAccess
import pony.tothemoon.focusguard.BuildConfig
import pony.tothemoon.focusguard.MainViewModel
import pony.tothemoon.focusguard.ui.ProtectionSettingsTab
import pony.tothemoon.focusguard.ui.BlockTab
import pony.tothemoon.focusguard.ui.ReservationEditorScreen
import pony.tothemoon.focusguard.ui.StatsTab
import pony.tothemoon.focusguard.ui.components.FloatingTabBar
import pony.tothemoon.focusguard.ui.components.ToastItem
import pony.tothemoon.focusguard.ui.screens.model.HomeCards
import pony.tothemoon.focusguard.ui.screens.model.PermissionRow
import pony.tothemoon.focusguard.ui.screens.model.PermissionScreen
import pony.tothemoon.focusguard.ui.screens.model.PermissionStatus
import pony.tothemoon.focusguard.ui.screens.model.PermissionSwitches
import pony.tothemoon.feature.timer.service.ShizukuConnectionStatus
import pony.tothemoon.feature.timer.service.ShizukuGrayscaleController
import pony.tothemoon.focusguard.ui.screens.model.KoreanText
import pony.tothemoon.focusguard.ui.screens.model.LockConfirmPolicy
import pony.tothemoon.focusguard.ui.screens.model.LockOverlayDisplay
import pony.tothemoon.focusguard.ui.screens.model.LockRun
import pony.tothemoon.focusguard.ui.screens.model.LockScope
import pony.tothemoon.focusguard.ui.screens.model.ScheduleText
import pony.tothemoon.focusguard.ui.theme.GlassBackdrop
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import kotlinx.coroutines.delay
import pony.tothemoon.focusguard.ui.screens.model.LockStart

/** Screens above the five tabs. */
enum class SubRoute { PROFILE, GOALS, ALARMS, ALARM_SEND, STATS, ADVANCED, BLOCK_MORE }

private fun tabFor(screen: String?): Int = when (screen) {
    "schedule" -> 1
    "blocks", "blocks-apps" -> 2
    "friends" -> 3
    "settings" -> 4
    else -> 0
}

private fun routeFor(screen: String?): SubRoute? = when (screen) {
    "profile" -> SubRoute.PROFILE
    "goals" -> SubRoute.GOALS
    "alarms" -> SubRoute.ALARMS
    "alarm-send" -> SubRoute.ALARM_SEND
    else -> null
}

/**
 * The redesigned app: five tabs under the floating tab bar (홈 · 예약 · 차단 · 친구 · 설정), the sub
 * screens above them, and the lock-confirm sheet in front of every manual lock (DESIGN.md §9).
 * [debug] (debug builds only) opens a given screen with sample data for screenshots.
 */
@Composable
fun DeepOffAppShell(main: MainViewModel, screens: ScreensViewModel, debug: DebugLaunch?) {
    val context = LocalContext.current
    val sample = debug?.sample == true
    val state by main.uiState.collectAsState()
    val theme by screens.theme.collectAsState()
    val emergencyStored by screens.emergencySettings.collectAsState()
    val confirmBeforeLock by screens.confirmBeforeLock.collectAsState()
    val goals by screens.goals.collectAsState()
    val usageLive by screens.usage.collectAsState()
    val emotionLive by screens.emotion.collectAsState()
    val focusLive by screens.focusDays.collectAsState()
    val blockedLive by screens.blocked.collectAsState()
    val lockApps by screens.lockApps.collectAsState()
    val characterId by main.myCharacterId.collectAsState()
    val username by main.myUsername.collectAsState()
    val friendCode by main.myFriendCode.collectAsState()
    val entriesLive by main.leaderboardEntries.collectAsState()
    val requestsLive by main.incomingFriendRequests.collectAsState()
    val sentLive by main.sentAlarms.collectAsState()
    val friendStatus by main.leaderboardStatus.collectAsState()
    val updateState by main.updateState.collectAsState()

    // Debug theme overrides are written to the real setting so the whole app (and the overlay) follows.
    LaunchedEffect(debug) {
        if (debug != null && (debug.palette != null || debug.mode != null || debug.shape != null)) {
            screens.setTheme(theme.copy(palette = debug.palette ?: theme.palette, mode = debug.mode ?: theme.mode, homeCardShape = debug.shape ?: theme.homeCardShape))
        }
    }

    var tab by rememberSaveable { mutableIntStateOf(tabFor(debug?.screen)) }
    val routes = remember { mutableStateListOf<SubRoute>().apply { routeFor(debug?.screen)?.let { add(it) } } }
    var focusLock by remember { mutableIntStateOf(0) }
    var alarmTarget by remember { mutableStateOf<String?>(null) }
    var editing by remember { mutableStateOf<ReservedLockEntity?>(null) }
    var newReservation by remember { mutableStateOf(false) }
    var pickingLockApps by remember { mutableStateOf(false) }
    var pendingLock by remember {
        mutableStateOf(if (debug?.screen == "confirm" || debug?.screen == "confirm-off") LockChoice(60, false, LockScope.WHOLE_PHONE) else null)
    }
    val emergency = if (debug?.screen == "confirm-off" || debug?.screen == "lock-off") EmergencyUnlockSettings(enabled = false, waitMinutes = emergencyStored.waitMinutes) else emergencyStored
    // The confirm sheet's "now": re-read on every minute while it is open, on every resume (the minute
    // ticks pause while the device sleeps), and set to the hold's instant at the end.
    var sheetNowMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var sheetHeld by remember { mutableStateOf(false) }
    var sheetResumes by remember { mutableIntStateOf(0) }
    var permTick by remember { mutableIntStateOf(0) }
    var alarmTick by remember { mutableIntStateOf(0) }

    LaunchedEffect(characterId) { LocalCharacter.set(context, characterId) }
    LifecycleResumeEffect(Unit) {
        main.refreshPermissions()
        main.refreshFriends()
        main.refreshSentAlarms()
        screens.refreshUsage()
        permTick++
        alarmTick++
        sheetResumes++
        onPauseOrDispose { }
    }
    BackHandler(enabled = routes.isNotEmpty()) { routes.removeAt(routes.lastIndex) }

    // Data, real or the gallery's sample.
    val usage = if (sample) remember { GallerySample.usage() } else usageLive
    val emotion = if (sample) GallerySample.emotion(debug?.stage) else emotionLive
    val focusDays = if (sample) remember { GallerySample.focusDays() } else focusLive
    val blocked = if (sample) remember { GallerySample.blocked() } else blockedLive
    val entries = if (sample) GallerySample.friends else entriesLive
    val requests = if (sample) GallerySample.requests else requestsLive
    val sent = if (sample) remember { GallerySample.sent() } else sentLive
    val myEntry = entries.firstOrNull { it.isMe }
    val me = if (sample) GallerySample.me else MyProfile(myEntry?.nickname?.ifBlank { null } ?: username, username.ifBlank { friendCode }, characterId)
    val character = ProfileCharacter.fromId(me.characterId)
    val labels = remember(state.installedApps) { state.installedApps.associate { it.packageName to it.name } }
    val appLabel: (String) -> String = { pkg -> labels[pkg] ?: usage.appLabels[pkg] ?: knownAppLabel(pkg) }

    val store = remember { FriendAlarmLocalStore(context) }
    val received: List<StoredAlarm> = if (sample) remember { GallerySample.received() } else remember(alarmTick) { store.activeAlarms().mapNotNull { store.alarm(it.id) } }
    val ringing = if (sample) setOf("a1") else remember(alarmTick) { store.state().ringing }
    var dismissedNews by remember { mutableStateOf(setOf<Long>()) }
    val alarmNews = received.filter { it.alarm.fireAtMs !in dismissedNews }.map {
        ToastItem(it.alarm.fireAtMs, "${it.senderName}님이 알람을 보냈어요", it.alarm.content.displayText(), it.senderName.take(1))
    }

    val zone = ZoneId.systemDefault()
    val today = LocalDate.now()
    val now = LocalTime.now()
    val runs = remember(state.recentUsages) { state.recentUsages.map { LockRun(it.startAt, it.endedEarly, it.lockTrigger == "RESERVED") } }
    val reservations = if (sample) GallerySample.reservations else remember(state.reservedLocks, runs, today) {
        state.reservedLocks.sortedWith(compareByDescending<ReservedLockEntity> { it.isEnabled }.thenBy { it.startHour * 60 + it.startMinute }).map { lock ->
            ReservationRow(lock, if (!lock.isEnabled) null else ScheduleText.keptPercent(today, now, lock.startHour, lock.startMinute, { main.isLockScheduledOn(lock, it) }, runs, zone))
        }
    }
    val nextLabel = if (sample) "내일 오전 9:00" else remember(state.reservedLocks, today) {
        val nowMs = System.currentTimeMillis()
        state.reservedLocks.filter { it.isEnabled }.flatMap { lock ->
            (0..7).map { today.plusDays(it.toLong()) }.filter { main.isLockScheduledOn(lock, it) }
                .map { it.atTime(lock.startHour, lock.startMinute).atZone(zone).toInstant().toEpochMilli() }
        }.filter { it > nowMs }.minOrNull()?.let { ScheduleText.nextLabel(it, nowMs, zone) }
    }

    fun startLock(choice: LockChoice, start: LockStart? = null) {
        val apps = choice.scope == LockScope.APPS_ONLY
        main.startImmediateLock(choice.minutes, if (apps) LockType.APP_LOCK else LockType.PHONE_LOCK, if (apps) lockApps else emptySet(), start)
    }
    fun requestLock(choice: LockChoice) {
        when {
            choice.scope == LockScope.APPS_ONLY && lockApps.isEmpty() -> pickingLockApps = true
            LockConfirmPolicy.shouldAsk(emergency.enabled, confirmBeforeLock) -> {
                sheetNowMs = System.currentTimeMillis()
                sheetHeld = false
                pendingLock = choice
            }
            else -> startLock(choice)
        }
    }

    if (debug?.screen == "alarm-ring") {
        pony.tothemoon.core.friendalarm.RingScreen(
            id = "sample", stored = GallerySample.received().first(), lockActive = false,
            onShown = {}, onDismiss = {}, onSnooze = {}, onReply = {}, onClose = {},
        )
        return
    }

    // ── Lock overlay previews (gallery only): the same composable the service shows.
    if (debug?.screen?.startsWith("lock") == true) {
        val waiting = when (debug.screen) {
            "lock-wait" -> EmergencyUnlockState.Waiting(27 * 60_000L + 14_000L)
            "lock-ready" -> EmergencyUnlockState.Ready
            else -> EmergencyUnlockState.Idle
        }
        val u = GallerySample.usage()
        LockOverlayScreen(
            LockScreenModel(
                characterVariant = character.ordinal, remainingMs = 42 * 60_000L + 17_000L, totalMs = 60 * 60_000L,
                endClock = KoreanText.clock(now.plusMinutes(42)), line = "지금은 쉬는 시간이에요. 화면은 나중에 봐요",
                control = LockOverlayDisplay.control(emergency), waitMinutes = emergency.waitMinutes, emergency = waiting,
                hourly = u.hourlyMinutes, todayMinutes = (u.totalMs / 60_000L).toInt(), vsYesterdayMinutes = -27,
                openApps = listOf(SheetApp("com.kakao.talk", "카카오톡"), SheetApp("com.google.android.apps.maps", "지도")),
                nowHour = now.hour,
            ),
            onAlwaysOpen = {}, onOpenApp = {}, onBeginWait = {}, onCancelWait = {}, onUnlock = {},
        )
        return
    }

    Box(Modifier.fillMaxSize()) {
        GlassBackdrop(Modifier.fillMaxSize()) {
            val top = routes.lastOrNull()
            AnimatedContent(top to tab, transitionSpec = { fadeIn() togetherWith fadeOut() }, label = "shell") { (route, t) ->
                when (route) {
                    SubRoute.PROFILE -> ProfileScreen(
                        me, onBack = { routes.removeAt(routes.lastIndex) },
                        onPick = { main.updateCharacter(it) }, onSaveNickname = { main.updateUserProfile(it, friendCode) },
                        onAlarms = { routes.add(SubRoute.ALARMS) },
                    )
                    SubRoute.GOALS -> GoalsScreen(
                        character.ordinal, emotion, usage, goals, onBack = { routes.removeAt(routes.lastIndex) },
                        onDaily = screens::setDailyGoal, onApp = screens::setAppGoal, stageOverride = debug?.stage,
                    )
                    SubRoute.ALARMS -> AlarmsScreen(
                        received, ringing, sent,
                        friendName = { uid -> entries.firstOrNull { it.uid == uid }?.nickname ?: "친구" },
                        friendCharacter = { uid -> entries.firstOrNull { it.uid == uid }?.characterId },
                        onBack = { routes.removeAt(routes.lastIndex) },
                        onSend = { alarmTarget = null; routes.add(SubRoute.ALARM_SEND) },
                    )
                    SubRoute.ALARM_SEND -> AlarmSendScreen(
                        entries.filter { !it.isMe }, alarmTarget, onBack = { routes.removeAt(routes.lastIndex) },
                        onSend = { uid, content, at, done -> main.sendFriendAlarm(uid, content, at, done) },
                    )
                    SubRoute.STATS -> LegacyPage("통계", { routes.removeAt(routes.lastIndex) }) { StatsTab(state, main) }
                    SubRoute.ADVANCED -> LegacyPage("고급 설정", { routes.removeAt(routes.lastIndex) }) { ProtectionSettingsTab(state, main) }
                    SubRoute.BLOCK_MORE -> LegacyPage("더 많은 차단", { routes.removeAt(routes.lastIndex) }) { BlockTab(state, main) }
                    null -> when (t) {
                        0 -> HomeScreen(
                            characterVariant = character.ordinal, characterName = character.koreanName, emotion = emotion,
                            usage = usage, goals = goals, focusDays = focusDays, blocked = blocked, appLabel = appLabel,
                            activeTimer = if (sample) null else state.activeTimer,
                            cardShape = theme.homeCardShape, bellPip = received.isNotEmpty() || requests.isNotEmpty(),
                            selectedAppCount = lockApps.size, initialFront = debug?.card ?: HomeCards.all.first(),
                            stageOverride = debug?.stage, focusLock = focusLock, initialView = if (debug?.screen == "week") 1 else 0,
                            onProfile = { routes.add(SubRoute.PROFILE) }, onBell = { routes.add(SubRoute.ALARMS) },
                            onGoals = { routes.add(SubRoute.GOALS) }, onGrantUsage = { UsageAccess.openSettings(context) },
                            onPickApps = { pickingLockApps = true }, onLockNow = ::requestLock,
                            onShowActiveLock = { main.refreshPermissions() },
                        )
                        1 -> ScheduleScreen(reservations, nextLabel, onOpen = { editing = it }, onAdd = { newReservation = true })
                        2 -> BlocksScreen(
                            blockedShortForms = state.settings.blockedShortForms, inAppBrowserBlock = state.settings.inAppBrowserBlockEnabled,
                            allowedApps = state.settings.allowedApps, installedApps = state.installedApps,
                            initialTab = if (debug?.screen == "blocks-apps") 1 else 0,
                            onShortForm = { p, on -> main.setShortFormBlock(p, on) }, onInAppBrowser = screens::setInAppBrowserBlock,
                            onToggleAllowed = { main.toggleAllowedApp(it) }, onMore = { routes.add(SubRoute.BLOCK_MORE) },
                        )
                        3 -> FriendsScreen(
                            me, entries, requests, alarmNews, alarmPip = received.isNotEmpty(), status = friendStatus,
                            onAlarms = { routes.add(SubRoute.ALARMS) }, onProfile = { routes.add(SubRoute.PROFILE) },
                            onAddFriend = { main.sendFriendRequest(it) }, onAccept = { main.acceptFriendRequest(it) },
                            onReject = { main.rejectFriendRequest(it) }, onRemove = { main.removeFriend(it) },
                            onSendAlarm = { alarmTarget = it?.uid; routes.add(SubRoute.ALARM_SEND) },
                            onDismissNews = { dismissedNews = dismissedNews + it.id },
                        )
                        else -> {
                            val permissionState = remember(permTick, state.permissions) {
                                permissionStatus(context, state.permissions.accessibility, state.permissions.overlay, state.permissions.usageStats)
                            }
                            SettingsScreen(
                                me = me, versionName = BuildConfig.VERSION_NAME, hasUpdate = updateState.hasUpdate,
                                emergency = emergency, confirmBeforeLock = confirmBeforeLock,
                                permissions = remember(permissionState) { PermissionSwitches.rows(permissionState) },
                                theme = theme, onProfile = { routes.add(SubRoute.PROFILE) },
                                onEmergency = screens::setEmergencyEnabled, onEmergencyWait = screens::setEmergencyWait,
                                onConfirmBeforeLock = screens::setConfirmBeforeLock,
                                onPermission = { row -> openPermission(context, row, permissionState.shizuku) { permTick++ } },
                                onTheme = screens::setTheme, onMore = { routes.add(SubRoute.ADVANCED) }, onStats = { routes.add(SubRoute.STATS) },
                                onUpdate = { main.checkForAppUpdate(silent = false, force = true) }, onSignOut = { main.signOut() },
                            )
                        }
                    }
                }
            }
        }
        if (routes.isEmpty()) {
            // Android has no backdrop blur here, so fade the page out under the bar instead of
            // letting list text show through the glass.
            Box(
                Modifier.align(Alignment.BottomCenter).fillMaxWidth().navigationBarsPadding().height(96.dp)
                    .background(Brush.verticalGradient(listOf(Color.Transparent, DeepOff.colors.ground.copy(alpha = 0.92f)))),
            )
            FloatingTabBar(
                selectedIndex = tab,
                onSelect = { tab = it },
                onLockNow = { tab = 0; focusLock++ },
                modifier = Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 10.dp),
            )
        }
    }

    LaunchedEffect(pendingLock, sheetResumes) {
        while (pendingLock != null && !sheetHeld) {
            sheetNowMs = System.currentTimeMillis()
            delay(LockConfirmPolicy.nextTickDelayMs(sheetNowMs))
        }
    }
    pendingLock?.let { choice ->
        val apps = choice.scope == LockScope.APPS_ONLY
        LockConfirmSheet(
            model = LockConfirmPolicy.sheet(choice.minutes, choice.scope, lockApps.size, sheetNowMs, ZoneId.systemDefault(), emergency),
            characterVariant = character.ordinal,
            lockedApps = if (apps) lockApps.map { SheetApp(it, appLabel(it)) } else emptyList(),
            openApps = state.settings.allowedApps.map { SheetApp(it, appLabel(it)) },
            onDismiss = { pendingLock = null },
            onHeld = { sheetHeld = true; sheetNowMs = it.wallMs },
            onConfirmed = { skip, start ->
                pendingLock = null
                screens.afterConfirmedLock(skip)
                startLock(choice, start)
            },
        )
    }
    if (pickingLockApps) {
        AppPickerSheet("잠글 앱", state.installedApps, lockApps, screens::toggleLockApp, onDismiss = { pickingLockApps = false })
    }
    if (editing != null || newReservation) {
        ReservationEditor(main, state, editing, onClose = { editing = null; newReservation = false })
    }
}

/** An older screen kept reachable from 설정 · 차단, under a back title. */
@Composable
private fun LegacyPage(title: String, onBack: () -> Unit, content: @Composable () -> Unit) {
    Column(Modifier.fillMaxSize().statusBarsPadding()) {
        Box(Modifier.padding(start = ScreenSide, end = ScreenSide, top = 14.dp)) { BackTitle(title, onBack, centered = true) }
        Box(Modifier.weight(1f)) { content() }
    }
}

@Composable
private fun ReservationEditor(main: MainViewModel, state: pony.tothemoon.focusguard.MainUiState, target: ReservedLockEntity?, onClose: () -> Unit) {
    val editLocked = remember(target, state.settings.preventEditReservedLock, state.settings.preventEditMinutesBefore) {
        if (target == null || !state.settings.preventEditReservedLock || !target.isEnabled || !main.isLockScheduledOn(target, LocalDate.now())) {
            false
        } else {
            val now = LocalTime.now()
            (target.startHour * 60 + target.startMinute - (now.hour * 60 + now.minute)) in 0..state.settings.preventEditMinutesBefore
        }
    }
    ReservationEditorScreen(
        editingLock = target,
        initialDate = LocalDate.now(),
        installedApps = state.installedApps,
        userEnableDumbPhone = state.settings.userEnableDumbPhone,
        isEditLocked = editLocked,
        onDismiss = onClose,
        onSave = { label, sh, sm, eh, em, repeatType, days, dates, startDate, endDate, blockedPkgs, isDumb ->
            if (target != null) {
                main.updateReservedLock(
                    id = target.id, label = label, startHour = sh, startMinute = sm, endHour = eh, endMinute = em,
                    repeatType = repeatType, daysOfWeek = days, specificDates = dates, repeatStartDate = startDate,
                    repeatEndDate = endDate, blockedPackages = blockedPkgs, isDumbPhone = isDumb,
                )
            } else {
                main.addReservedLock(
                    label = label, startHour = sh, startMinute = sm, endHour = eh, endMinute = em,
                    repeatType = repeatType, daysOfWeek = days, specificDates = dates, repeatStartDate = startDate,
                    repeatEndDate = endDate, blockedPackages = blockedPkgs, isDumbPhone = isDumb,
                )
            }
            onClose()
        },
        onDelete = if (target != null) ({ lock -> main.deleteReservedLock(lock); onClose() }) else null,
    )
}

/** The phone's permission state, read fresh (on every resume via `permTick`). */
private fun permissionStatus(context: Context, accessibility: Boolean, overlay: Boolean, usage: Boolean) = PermissionStatus(
    accessibility = accessibility,
    overlay = overlay,
    usage = usage,
    exactAlarm = Build.VERSION.SDK_INT < 31 || context.getSystemService(AlarmManager::class.java).canScheduleExactAlarms(),
    phone = ContextCompat.checkSelfPermission(context, Manifest.permission.READ_PHONE_STATE) == PackageManager.PERMISSION_GRANTED,
    battery = context.getSystemService(PowerManager::class.java).isIgnoringBatteryOptimizations(context.packageName),
    shizuku = ShizukuGrayscaleController.getConnectionStatus(context),
)

/** Opens the phone screen for a permission switch ([PermissionSwitches.screen]); [onChanged] re-reads the rows. */
private fun openPermission(context: Context, row: PermissionRow, shizuku: ShizukuConnectionStatus, onChanged: () -> Unit) {
    val pkg = Uri.parse("package:${context.packageName}")
    val intent = when (PermissionSwitches.screen(row.key, row.granted, Build.VERSION.SDK_INT, shizuku) ?: return) {
        PermissionScreen.ACCESSIBILITY -> Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)
        PermissionScreen.OVERLAY -> Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, pkg)
        PermissionScreen.USAGE_ACCESS -> { UsageAccess.openSettings(context); return }
        PermissionScreen.EXACT_ALARM -> Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, pkg)
        PermissionScreen.APP_DETAILS -> Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, pkg)
        PermissionScreen.BATTERY_REQUEST -> Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, pkg)
        PermissionScreen.BATTERY_LIST -> Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
        PermissionScreen.SHIZUKU_PERMISSION -> {
            ShizukuGrayscaleController.requestShizukuPermission { android.os.Handler(android.os.Looper.getMainLooper()).post(onChanged) }
            return
        }
        PermissionScreen.SHIZUKU_APP -> { ShizukuGrayscaleController.openShizukuOrInstall(context); return }
    }
    runCatching { context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
        .onFailure { runCatching { context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, pkg).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } }
}
