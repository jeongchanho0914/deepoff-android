package pony.tothemoon.focusguard.ui

import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Logout
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.delay
import pony.tothemoon.core.database.ReservedLockEntity
import pony.tothemoon.core.datastore.AppIndividualLock
import pony.tothemoon.core.datastore.SiteVisitEntry
import pony.tothemoon.core.model.LockType
import pony.tothemoon.core.model.ShortFormPlatform
import pony.tothemoon.feature.setting.AdminReceiver
import pony.tothemoon.feature.timer.service.DEEPOFF_QUOTES
import pony.tothemoon.feature.timer.service.ShizukuConnectionStatus
import pony.tothemoon.feature.timer.service.ShizukuGrayscaleController
import pony.tothemoon.focusguard.BuildConfig
import pony.tothemoon.focusguard.MainUiState
import pony.tothemoon.focusguard.MainViewModel
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

@Composable
private fun deepOffSwitchColors() = SwitchDefaults.colors(
    checkedThumbColor = LocalDeepOffPalette.current.onAccent,
    checkedTrackColor = LocalDeepOffPalette.current.accent,
    uncheckedThumbColor = LocalDeepOffPalette.current.textSecondary,
    uncheckedTrackColor = LocalDeepOffPalette.current.surfaceElevated,
    uncheckedBorderColor = Color.Transparent,
)

@Composable
private fun ObsidianCard(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    val palette = LocalDeepOffPalette.current
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = palette.surface,
        border = androidx.compose.foundation.BorderStroke(0.5.dp, palette.divider),
    ) {
        Column(content = content)
    }
}

private fun formatMinutesKorean(totalMinutes: Int): String {
    val safe = totalMinutes.coerceAtLeast(0)
    val h = safe / 60
    val m = safe % 60
    return when {
        h > 0 && m > 0 -> "${h}시간 ${m}분"
        h > 0 -> "${h}시간"
        else -> "${m}분"
    }
}

internal fun formatLockEndTime(now: LocalDateTime, end: LocalDateTime): String {
    val timePart = formatTimeAmPm(end.hour, end.minute)
    if (end.toLocalDate() == now.toLocalDate()) return timePart
    val dayOfWeek = when (end.dayOfWeek) {
        java.time.DayOfWeek.MONDAY -> "월"
        java.time.DayOfWeek.TUESDAY -> "화"
        java.time.DayOfWeek.WEDNESDAY -> "수"
        java.time.DayOfWeek.THURSDAY -> "목"
        java.time.DayOfWeek.FRIDAY -> "금"
        java.time.DayOfWeek.SATURDAY -> "토"
        java.time.DayOfWeek.SUNDAY -> "일"
    }
    return when {
        end.year != now.year -> "${end.year}년 ${end.monthValue}월 ${end.dayOfMonth}일($dayOfWeek) $timePart"
        end.monthValue != now.monthValue -> "${end.monthValue}월 ${end.dayOfMonth}일($dayOfWeek) $timePart"
        else -> "${end.dayOfMonth}일($dayOfWeek) $timePart"
    }
}

private fun formatTimeAmPm(hour24: Int, minute: Int): String {
    val period = if (hour24 < 12) "오전" else "오후"
    val h12 = when {
        hour24 == 0 -> 12
        hour24 > 12 -> hour24 - 12
        else -> hour24
    }
    return String.format(Locale.KOREAN, "%s %d:%02d", period, h12, minute)
}

// =========================================================================
// 01. 잠금 탭 (잠금 / 앱 잠금)
// =========================================================================
@Composable
fun ImmediateLockTab(
    state: MainUiState,
    viewModel: MainViewModel,
) {
    val palette = LocalDeepOffPalette.current
    val context = LocalContext.current
    val updateState by viewModel.updateState.collectAsState()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.canvas)
            .statusBarsPadding()
            .padding(horizontal = 20.dp),
    ) {
        Spacer(modifier = Modifier.height(16.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "DeepOff",
                fontSize = 22.sp,
                fontWeight = FontWeight.Bold,
                color = palette.textPrimary,
                letterSpacing = (-0.4).sp,
            )
            if (updateState.hasUpdate && (updateState.isUpdateReadyToInstall || updateState.isDownloading)) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .background(palette.accent)
                        .clickable(enabled = !updateState.isDownloading) {
                            viewModel.startApkUpdateDownload(context)
                        }
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        if (updateState.isDownloading) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(12.dp),
                                color = palette.onAccent,
                                strokeWidth = 2.dp,
                            )
                        }
                        Text(
                            text = if (updateState.isDownloading) "업데이트 중..." else "신규 버전 설치",
                            color = palette.onAccent,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(16.dp))
        ImmediateLockSection(state = state, viewModel = viewModel)
    }
}

@Composable
private fun ImmediateLockSection(
    state: MainUiState,
    viewModel: MainViewModel,
) {
    val palette = LocalDeepOffPalette.current
    val context = LocalContext.current
    val userEnableDumbPhone by viewModel.userEnableDumbPhone.collectAsState()

    var days by rememberSaveable { mutableIntStateOf(0) }
    var hours by rememberSaveable { mutableIntStateOf(0) }
    var minutes by rememberSaveable { mutableIntStateOf(0) }
    var resetTrigger by remember { mutableIntStateOf(0) }
    var modeIdx by rememberSaveable { mutableIntStateOf(0) } // 0 = 폰 전체 잠금, 1 = 선택 앱 잠금
    var selectedBlockedApps by remember { mutableStateOf<Set<String>>(emptySet()) }
    var useDumbPhoneForLock by remember { mutableStateOf(false) }

    var showBlockedAppPicker by remember { mutableStateOf(false) }
    var showAllowedAppPicker by remember { mutableStateOf(false) }
    var showPermissionRequiredDialog by remember { mutableStateOf(false) }
    var showStartConfirmDialog by remember { mutableStateOf(false) }
    var showUpgradeToPhoneLockDialog by remember { mutableStateOf(false) }

    val dangerMode = state.settings.dangerModeEnabled
    val hasRequiredPermissions =
        state.permissions.overlay && state.permissions.usageStats && state.permissions.accessibility

    val effectiveDays = if (dangerMode) days.coerceIn(0, 7) else 0
    val maxTotalMinutes = if (dangerMode) 7 * 24 * 60 else 24 * 60
    val totalMinutes = (effectiveDays * 24 * 60 + hours * 60 + minutes).coerceIn(0, maxTotalMinutes)

    LaunchedEffect(dangerMode) {
        if (!dangerMode && days != 0) {
            days = 0
            resetTrigger += 1
        }
    }

    var nowMinuteTick by remember { mutableLongStateOf(System.currentTimeMillis() / 60_000L) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(15_000L)
            nowMinuteTick = System.currentTimeMillis() / 60_000L
        }
    }

    val endTimeFormatted = remember(totalMinutes, nowMinuteTick) {
        if (totalMinutes <= 0) {
            "잠글 시간을 선택해 주세요"
        } else {
            val now = LocalDateTime.now()
            formatLockEndTime(now, now.plusMinutes(totalMinutes.toLong()))
        }
    }

    fun resetWheelToZero() {
        days = 0
        hours = 0
        minutes = 0
        resetTrigger += 1
    }

    fun addQuickMinutes(delta: Int) {
        val next = (totalMinutes + delta).coerceIn(0, maxTotalMinutes)
        if (dangerMode) {
            days = (next / (24 * 60)).coerceIn(0, 7)
            val rem = next % (24 * 60)
            hours = rem / 60
            minutes = rem % 60
        } else {
            days = 0
            hours = (next / 60).coerceIn(0, 24)
            minutes = if (hours >= 24) 0 else next % 60
        }
        resetTrigger += 1
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        // 활성 잠금 슬림 바
        val activeTimer = state.activeTimer
        if (activeTimer != null) {
            var remainingMs by remember(activeTimer) { mutableLongStateOf(activeTimer.remainingMillis()) }
            LaunchedEffect(activeTimer) {
                while (remainingMs > 0L) {
                    remainingMs = activeTimer.remainingMillis()
                    delay(1000L)
                }
            }
            val sec = (remainingMs / 1000L).coerceAtLeast(0L)
            val timeStr = if (sec >= 86_400L) {
                val d = sec / 86_400L
                val rem = sec % 86_400L
                String.format(Locale.US, "%d일 %02d:%02d:%02d", d, rem / 3600, (rem % 3600) / 60, rem % 60)
            } else {
                String.format(Locale.US, "%02d:%02d:%02d", sec / 3600, (sec % 3600) / 60, sec % 60)
            }
            ObsidianCard {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp, vertical = 14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(7.dp),
                        modifier = Modifier.weight(1f),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(palette.live),
                        )
                        Text(
                            text = "${if (activeTimer.lockType == LockType.PHONE_LOCK) "폰 잠금" else "앱 잠금"} · $timeStr",
                            style = TabularTextStyle,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold,
                            color = palette.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    if (activeTimer.lockType == LockType.APP_LOCK) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(999.dp))
                                .background(palette.accent)
                                .clickable { showUpgradeToPhoneLockDialog = true }
                                .padding(horizontal = 12.dp, vertical = 6.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = "전체 전환",
                                color = palette.onAccent,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                    }
                }
            }
        }

        // 잠금 유형 선택 (잠금 / 앱 잠금)
        SlidingLiquidSegmentedControl(
            items = listOf("잠금", "앱 잠금"),
            selectedIndex = modeIdx,
            onSelect = { modeIdx = it },
        )

        // 시간 휠 피커 카드
        ObsidianCard {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp, vertical = 22.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                DurationWheelPicker(
                    hours = hours,
                    minutes = minutes,
                    onTimeChanged = { newH, newM ->
                        if (dangerMode && days >= 7) {
                            hours = 0
                            minutes = 0
                        } else {
                            hours = newH
                            minutes = if (!dangerMode && newH >= 24) 0 else newM
                        }
                    },
                    showDays = dangerMode,
                    days = days,
                    maxDays = 7,
                    maxTotalMinutes = maxTotalMinutes,
                    onDaysChanged = { newD ->
                        days = newD.coerceIn(0, 7)
                        if (days >= 7) {
                            hours = 0
                            minutes = 0
                        }
                    },
                    resetTrigger = resetTrigger,
                )

                Spacer(modifier = Modifier.height(12.dp))
                Text(
                    text = endTimeFormatted,
                    style = TabularTextStyle,
                    color = if (totalMinutes > 0) palette.accent else palette.textTertiary,
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.SemiBold,
                )

                Spacer(modifier = Modifier.height(14.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    listOf("+1시간" to 60, "+30분" to 30, "+10분" to 10).forEach { (label, delta) ->
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(44.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(palette.surfaceElevated)
                                .clickable { addQuickMinutes(delta) },
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = label,
                                style = TabularTextStyle,
                                color = palette.textPrimary,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                    }
                    Box(
                        modifier = Modifier
                            .size(width = 48.dp, height = 44.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(palette.dangerSoft)
                            .clickable { resetWheelToZero() },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Refresh,
                            contentDescription = "시간 초기화",
                            tint = palette.danger,
                            modifier = Modifier.size(19.dp),
                        )
                    }
                }
            }
        }

        // 잠금 대상 / 허용 앱 설정 카드
        ObsidianCard {
            if (modeIdx == 0) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { showAllowedAppPicker = true }
                        .padding(18.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "잠금 중 허용 앱",
                            color = palette.textPrimary,
                            fontSize = 14.5.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Text(
                            text = "현재 ${state.settings.allowedApps.size}개 앱 허용됨",
                            color = palette.textSecondary,
                            fontSize = 12.sp,
                        )
                    }
                    Icon(
                        imageVector = Icons.Rounded.ChevronRight,
                        contentDescription = null,
                        tint = palette.textTertiary,
                    )
                }

                if (userEnableDumbPhone) {
                    HorizontalDivider(thickness = 0.5.dp, color = palette.divider)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 18.dp, vertical = 14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "바보폰 모드로 잠금",
                                color = palette.textPrimary,
                                fontSize = 14.5.sp,
                                fontWeight = FontWeight.SemiBold,
                            )
                            Text(
                                text = if (state.permissions.isDefaultHomeLauncher) {
                                    "허용 앱만 표시되는 단순 홈 화면으로 전환"
                                } else {
                                    "기본 홈 앱 설정이 필요합니다"
                                },
                                color = palette.textSecondary,
                                fontSize = 12.sp,
                            )
                        }
                        Switch(
                            checked = useDumbPhoneForLock,
                            onCheckedChange = { want ->
                                if (want && !state.permissions.isDefaultHomeLauncher) {
                                    runCatching {
                                        context.startActivity(Intent(Settings.ACTION_HOME_SETTINGS))
                                    }
                                } else {
                                    useDumbPhoneForLock = want
                                }
                            },
                            colors = deepOffSwitchColors(),
                        )
                    }
                }
            } else {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { showBlockedAppPicker = true }
                        .padding(18.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "잠글 앱 선택",
                            color = palette.textPrimary,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Text(
                            text = if (selectedBlockedApps.isEmpty()) {
                                "차단할 앱을 1개 이상 선택해 주세요"
                            } else {
                                "${selectedBlockedApps.size}개 앱 선택됨"
                            },
                            color = if (selectedBlockedApps.isEmpty()) palette.textTertiary else palette.accent,
                            fontSize = 12.sp,
                        )
                    }
                    Icon(
                        imageVector = Icons.Rounded.ChevronRight,
                        contentDescription = null,
                        tint = palette.textTertiary,
                    )
                }
            }
        }

        // 시작 CTA 버튼
        val canStart = totalMinutes > 0 &&
            state.activeTimer == null &&
            (modeIdx == 0 || selectedBlockedApps.isNotEmpty())
        Button(
            onClick = {
                if (!hasRequiredPermissions) {
                    showPermissionRequiredDialog = true
                } else {
                    showStartConfirmDialog = true
                }
            },
            enabled = canStart,
            modifier = Modifier
                .fillMaxWidth()
                .height(54.dp),
            shape = RoundedCornerShape(14.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = palette.accent,
                contentColor = palette.onAccent,
                disabledContainerColor = palette.surfaceElevated,
                disabledContentColor = palette.textTertiary,
            ),
        ) {
            Icon(
                imageVector = Icons.Rounded.Lock,
                contentDescription = null,
                modifier = Modifier.size(18.dp),
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = when {
                    state.activeTimer != null -> "잠금이 이미 진행 중입니다"
                    totalMinutes <= 0 -> "잠글 시간을 선택해 주세요"
                    modeIdx == 1 && selectedBlockedApps.isEmpty() -> "잠글 앱을 선택해 주세요"
                    else -> "${formatDurationKorean(totalMinutes)} 잠금 시작"
                },
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold,
            )
        }

        Spacer(modifier = Modifier.height(116.dp))
    }

    if (showAllowedAppPicker) {
        AppIconGridPickerDialog(
            title = "잠금 중 허용 앱 선택",
            apps = state.installedApps,
            selected = state.settings.allowedApps,
            onToggle = { viewModel.toggleAllowedApp(it) },
            onDismiss = { showAllowedAppPicker = false },
        )
    }

    if (showBlockedAppPicker) {
        AppIconGridPickerDialog(
            title = "잠글 앱 선택",
            apps = state.installedApps,
            selected = selectedBlockedApps,
            onToggle = { pkg ->
                selectedBlockedApps = if (pkg in selectedBlockedApps) {
                    selectedBlockedApps - pkg
                } else {
                    selectedBlockedApps + pkg
                }
            },
            onDismiss = { showBlockedAppPicker = false },
        )
    }

    if (showPermissionRequiredDialog) {
        AlertDialog(
            onDismissRequest = { showPermissionRequiredDialog = false },
            containerColor = palette.surface,
            title = {
                Text(
                    text = "필수 권한이 필요합니다",
                    color = palette.textPrimary,
                    fontWeight = FontWeight.Bold,
                )
            },
            text = {
                Text(
                    text = "잠금 기능을 안정적으로 실행하려면 다른 앱 위에 표시, 사용 정보 접근, 접근성 권한을 모두 허용해야 합니다.\n설정 탭에서 권한을 활성화해 주세요.",
                    color = palette.textSecondary,
                    fontSize = 13.5.sp,
                    lineHeight = 20.sp,
                )
            },
            confirmButton = {
                Button(
                    onClick = { showPermissionRequiredDialog = false },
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

    if (showStartConfirmDialog) {
        AlertDialog(
            onDismissRequest = { showStartConfirmDialog = false },
            containerColor = palette.surface,
            title = {
                Text(
                    text = "${formatDurationKorean(totalMinutes)} 잠금을 시작할까요?",
                    color = palette.textPrimary,
                    fontWeight = FontWeight.Bold,
                    fontSize = 17.sp,
                )
            },
            text = {
                Text(
                    text = "$endTimeFormatted\n시작 후에는 종료 시간까지 중도 해제할 수 없습니다.",
                    color = palette.textSecondary,
                    fontSize = 13.5.sp,
                    lineHeight = 20.sp,
                )
            },
            dismissButton = {
                TextButton(onClick = { showStartConfirmDialog = false }) {
                    Text("취소", color = palette.textSecondary)
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        showStartConfirmDialog = false
                        if (modeIdx == 0 && userEnableDumbPhone && useDumbPhoneForLock) {
                            viewModel.startDumbPhoneForMinutes(totalMinutes)
                        } else {
                            viewModel.startImmediateLock(
                                minutes = totalMinutes,
                                lockType = if (modeIdx == 0) LockType.PHONE_LOCK else LockType.APP_LOCK,
                                selectedPackages = selectedBlockedApps,
                            )
                        }
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = palette.accent,
                        contentColor = palette.onAccent,
                    ),
                ) {
                    Text("잠금 시작", fontWeight = FontWeight.Bold)
                }
            },
        )
    }

    if (showUpgradeToPhoneLockDialog) {
        AlertDialog(
            onDismissRequest = { showUpgradeToPhoneLockDialog = false },
            containerColor = palette.surface,
            title = {
                Text(
                    text = "폰 전체 잠금으로 전환",
                    color = palette.textPrimary,
                    fontWeight = FontWeight.Bold,
                    fontSize = 17.sp,
                )
            },
            text = {
                Text(
                    text = "남은 시간 동안 폰 전체 잠금으로 전환할까요? 전환 후에는 종료 시간까지 중도 해제할 수 없습니다.",
                    color = palette.textSecondary,
                    fontSize = 13.5.sp,
                    lineHeight = 20.sp,
                )
            },
            dismissButton = {
                TextButton(onClick = { showUpgradeToPhoneLockDialog = false }) {
                    Text("취소", color = palette.textSecondary)
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        showUpgradeToPhoneLockDialog = false
                        viewModel.upgradeToPhoneLock()
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = palette.accent,
                        contentColor = palette.onAccent,
                    ),
                ) {
                    Text("전환하기", fontWeight = FontWeight.Bold)
                }
            },
        )
    }
}

// =========================================================================
// 02. 예약 잠금 달력 탭 (v5.4.6 캘린더 + 오늘의 예약 요약 + Speed Dial + FAB)
// =========================================================================
@Composable
fun ReservedLockTab(
    state: MainUiState,
    viewModel: MainViewModel,
) {
    val palette = LocalDeepOffPalette.current
    val userEnableDumbPhone by viewModel.userEnableDumbPhone.collectAsState()
    var showNewEditor by remember { mutableStateOf(false) }
    var editingLock by remember { mutableStateOf<ReservedLockEntity?>(null) }
    var currentMonth by remember { mutableStateOf(YearMonth.now()) }
    var selectedDate by remember { mutableStateOf(LocalDate.now()) }

    val markedDates = remember(currentMonth, state.reservedLocks) {
        (1..currentMonth.lengthOfMonth())
            .map { currentMonth.atDay(it) }
            .filter { date -> state.reservedLocks.any { viewModel.isLockScheduledOn(it, date) } }
            .toSet()
    }

    val locksOnSelectedDate = remember(selectedDate, state.reservedLocks) {
        state.reservedLocks.filter { lock ->
            val isSkipped = lock.skippedDate?.contains(selectedDate.toString()) == true
            viewModel.isLockScheduledOn(lock, selectedDate) || isSkipped
        }
    }

    val isLandscape = LocalIsLandscapeLayout.current
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.canvas),
        contentAlignment = if (isLandscape) Alignment.TopCenter else Alignment.TopStart,
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .then(if (isLandscape) Modifier.widthIn(max = 820.dp) else Modifier)
                .statusBarsPadding()
                .padding(horizontal = 20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            item {
                Spacer(modifier = Modifier.height(16.dp))
                Text(
                    text = "예약 잠금",
                    fontSize = 22.sp,
                    fontWeight = FontWeight.Bold,
                    color = palette.textPrimary,
                    letterSpacing = (-0.4).sp,
                )
            }

            item {
                MonthlyReservationCalendar(
                    yearMonth = currentMonth,
                    selectedDates = setOf(selectedDate),
                    markedDates = markedDates,
                    onChangeMonth = { currentMonth = it },
                    onDateClick = { selectedDate = it },
                )
            }

            item {
                Text(
                    text = "${selectedDate.monthValue}월 ${selectedDate.dayOfMonth}일 일정 (${locksOnSelectedDate.size}건)",
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = palette.textSecondary,
                )
            }

            items(locksOnSelectedDate, key = { "day_${selectedDate}_${it.id}" }) { lock ->
                val isSkipped = lock.skippedDate?.contains(selectedDate.toString()) == true
                ObsidianCard {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .clickable { editingLock = lock },
                        ) {
                            Text(
                                text = if (isSkipped) "${lock.label} (건너뜀)" else lock.label,
                                color = if (isSkipped) palette.textTertiary else palette.textPrimary,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 14.5.sp,
                            )
                            Text(
                                text = String.format(Locale.US, "%02d:%02d ~ %02d:%02d", lock.startHour, lock.startMinute, lock.endHour, lock.endMinute),
                                style = TabularTextStyle,
                                color = palette.textSecondary,
                                fontSize = 13.sp,
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(999.dp))
                                .background(if (isSkipped) palette.accentSoft else palette.surfaceElevated)
                                .clickable { viewModel.toggleSkipReservedLockOnDate(lock, selectedDate) }
                                .padding(horizontal = 12.dp, vertical = 7.dp),
                        ) {
                            Text(
                                text = if (isSkipped) "복원" else "이 날만 쉬기",
                                color = if (isSkipped) palette.accent else palette.textPrimary,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                    }
                }
            }

            item {
                Text(
                    text = "전체 예약 규칙 (${state.reservedLocks.size})",
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = palette.textSecondary,
                )
            }

            items(state.reservedLocks, key = { it.id }) { lock ->
                val repeatDesc = when (lock.repeatType) {
                    "DAILY" -> "매일"
                    "BIWEEKLY" -> "격주 · ${formatDays(lock.daysOfWeek)}"
                    "SPECIFIC_DATES" -> "특정 날짜 ${lock.specificDates.split(",").count { it.isNotBlank() }}일"
                    else -> "매주 · ${formatDays(lock.daysOfWeek)}"
                }
                val periodDesc = if (lock.repeatStartDate != null || lock.repeatEndDate != null) {
                    " | ${lock.repeatStartDate ?: "~"} ~ ${lock.repeatEndDate ?: "무기한"}"
                } else {
                    ""
                }

                ObsidianCard {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .clickable { editingLock = lock },
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Text(
                                    text = lock.label,
                                    fontWeight = FontWeight.Bold,
                                    color = palette.textPrimary,
                                    fontSize = 14.5.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                if (lock.isDumbPhone) {
                                    Text(
                                        text = "바보폰",
                                        color = palette.accent,
                                        fontSize = 10.5.sp,
                                        fontWeight = FontWeight.Bold,
                                    )
                                } else if (lock.blackApps.length > 4) {
                                    Text(
                                        text = "앱 잠금",
                                        color = palette.accent,
                                        fontSize = 10.5.sp,
                                        fontWeight = FontWeight.Bold,
                                    )
                                }
                            }
                            Text(
                                text = String.format(Locale.US, "%02d:%02d ~ %02d:%02d", lock.startHour, lock.startMinute, lock.endHour, lock.endMinute),
                                style = TabularTextStyle,
                                color = if (lock.isEnabled) palette.accent else palette.textTertiary,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.SemiBold,
                            )
                            Text(
                                text = "$repeatDesc$periodDesc",
                                color = palette.textSecondary,
                                fontSize = 11.5.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Switch(
                            checked = lock.isEnabled,
                            onCheckedChange = { viewModel.toggleReservedLock(lock) },
                            colors = deepOffSwitchColors(),
                        )
                        IconButton(onClick = { viewModel.deleteReservedLock(lock) }) {
                            Icon(
                                imageVector = Icons.Rounded.Delete,
                                contentDescription = "삭제",
                                tint = palette.textTertiary,
                            )
                        }
                    }
                }
            }

            item { Spacer(modifier = Modifier.height(108.dp)) }
        }

        FloatingActionButton(
            onClick = { showNewEditor = true },
            shape = CircleShape,
            containerColor = palette.accent,
            contentColor = palette.onAccent,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = 20.dp, bottom = 16.dp)
                .size(58.dp),
        ) {
            Icon(
                imageVector = Icons.Rounded.Add,
                contentDescription = "예약 추가",
                modifier = Modifier.size(28.dp),
            )
        }
    }

    if (showNewEditor || editingLock != null) {
        val target = editingLock
        val isTargetEditLocked = remember(target, state.settings.preventEditReservedLock, state.settings.preventEditMinutesBefore) {
            if (target == null || !state.settings.preventEditReservedLock || !target.isEnabled) {
                false
            } else {
                val today = LocalDate.now()
                if (!viewModel.isLockScheduledOn(target, today)) {
                    false
                } else {
                    val now = LocalTime.now()
                    val nowMins = now.hour * 60 + now.minute
                    val startMins = target.startHour * 60 + target.startMinute
                    val diff = startMins - nowMins
                    diff in 0..state.settings.preventEditMinutesBefore
                }
            }
        }
        ReservationEditorScreen(
            editingLock = target,
            initialDate = selectedDate,
            installedApps = state.installedApps,
            userEnableDumbPhone = userEnableDumbPhone,
            isEditLocked = isTargetEditLocked,
            onDismiss = {
                showNewEditor = false
                editingLock = null
            },
            onSave = { label, sh, sm, eh, em, repeatType, days, dates, startDate, endDate, blockedPkgs, isDumb ->
                if (target != null) {
                    viewModel.updateReservedLock(
                        id = target.id,
                        label = label,
                        startHour = sh,
                        startMinute = sm,
                        endHour = eh,
                        endMinute = em,
                        repeatType = repeatType,
                        daysOfWeek = days,
                        specificDates = dates,
                        repeatStartDate = startDate,
                        repeatEndDate = endDate,
                        blockedPackages = blockedPkgs,
                        isDumbPhone = isDumb,
                    )
                } else {
                    viewModel.addReservedLock(
                        label = label,
                        startHour = sh,
                        startMinute = sm,
                        endHour = eh,
                        endMinute = em,
                        repeatType = repeatType,
                        daysOfWeek = days,
                        specificDates = dates,
                        repeatStartDate = startDate,
                        repeatEndDate = endDate,
                        blockedPackages = blockedPkgs,
                        isDumbPhone = isDumb,
                    )
                }
                showNewEditor = false
                editingLock = null
            },
            onDelete = if (target != null) {
                { lockToDelete ->
                    viewModel.deleteReservedLock(lockToDelete)
                    editingLock = null
                }
            } else {
                null
            },
        )
    }
}

private fun formatDays(daysOfWeek: String): String {
    val map = mapOf(1 to "월", 2 to "화", 3 to "수", 4 to "목", 5 to "금", 6 to "토", 7 to "일")
    val list = daysOfWeek.split(",").mapNotNull { it.trim().toIntOrNull() }.mapNotNull { map[it] }
    return if (list.size == 7 || list.isEmpty()) "매일" else list.joinToString("·")
}

// =========================================================================
// 02. 차단 탭 ([앱 제한 | 웹사이트 | 숏폼])
// =========================================================================
@Composable
fun BlockTab(
    state: MainUiState,
    viewModel: MainViewModel,
) {
    val palette = LocalDeepOffPalette.current
    var blockSegmentIdx by rememberSaveable { mutableIntStateOf(0) } // 0=앱 제한, 1=웹사이트, 2=숏폼
    var showAntiBypassDialog by remember { mutableStateOf(false) }
    var showAddLimitDialog by remember { mutableStateOf(false) }

    val isLocked = state.settings.isBlockSettingsLocked()
    var remainingLockMs by remember(state.settings.blockSettingsLockedUntilMillis) {
        mutableLongStateOf(state.settings.blockSettingsLockRemainingMillis())
    }
    LaunchedEffect(state.settings.blockSettingsLockedUntilMillis) {
        while (remainingLockMs > 0L) {
            remainingLockMs = state.settings.blockSettingsLockRemainingMillis()
            delay(15_000L)
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.canvas),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .padding(horizontal = 20.dp),
        ) {
            Spacer(modifier = Modifier.height(16.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "차단 관리",
                    fontSize = 22.sp,
                    fontWeight = FontWeight.Bold,
                    color = palette.textPrimary,
                    letterSpacing = (-0.4).sp,
                )
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .background(if (isLocked) palette.accentSoft else palette.surfaceElevated)
                        .clickable(enabled = !isLocked) { showAntiBypassDialog = true }
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Lock,
                            contentDescription = null,
                            tint = if (isLocked) palette.accent else palette.textSecondary,
                            modifier = Modifier.size(14.dp),
                        )
                        Text(
                            text = if (isLocked) {
                                val mins = ((remainingLockMs / 60_000L).toInt()).coerceAtLeast(1)
                                "해제 방지 ${formatDurationKorean(mins)}"
                            } else {
                                "해제 방지 잠금"
                            },
                            style = TabularTextStyle,
                            color = if (isLocked) palette.accent else palette.textPrimary,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))
            SlidingLiquidSegmentedControl(
                items = listOf("앱 제한", "웹사이트", "숏폼"),
                selectedIndex = blockSegmentIdx,
                onSelect = { blockSegmentIdx = it },
            )
            Spacer(modifier = Modifier.height(16.dp))

            androidx.compose.animation.AnimatedContent(
                targetState = blockSegmentIdx,
                transitionSpec = {
                    (androidx.compose.animation.fadeIn(tween(180))) togetherWith
                        (androidx.compose.animation.fadeOut(tween(140)))
                },
                label = "block_segment",
            ) { seg ->
                when (seg) {
                    0 -> AppLimitsSubTab(state = state, viewModel = viewModel, isLocked = isLocked)
                    1 -> WebsiteBlockSubTab(state = state, viewModel = viewModel, isLocked = isLocked)
                    else -> ShortFormSubTab(state = state, viewModel = viewModel, isLocked = isLocked)
                }
            }
        }

        if (blockSegmentIdx == 0) {
            FloatingActionButton(
                onClick = { showAddLimitDialog = true },
                shape = CircleShape,
                containerColor = palette.accent,
                contentColor = palette.onAccent,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(end = 20.dp, bottom = 16.dp)
                    .size(58.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Add,
                    contentDescription = "일일 앱 사용 제한 추가",
                    modifier = Modifier.size(28.dp),
                )
            }
        }
    }

    if (showAddLimitDialog) {
        AddDailyAppLimitDialog(
            state = state,
            onDismiss = { showAddLimitDialog = false },
            onConfirm = { mins, pkgs, shared ->
                viewModel.createDailyAppLimit(mins, pkgs, shared)
                showAddLimitDialog = false
            },
        )
    }

    if (showAntiBypassDialog) {
        var lockDays by remember { mutableIntStateOf(0) }
        var lockHours by remember { mutableIntStateOf(1) }
        var lockMinutes by remember { mutableIntStateOf(0) }
        val maxAntiBypassMinutes = 7 * 24 * 60
        val totalAntiBypassMinutes = (lockDays * 24 * 60 + lockHours * 60 + lockMinutes).coerceIn(0, maxAntiBypassMinutes)
        val unlockTimeText = remember(totalAntiBypassMinutes) {
            if (totalAntiBypassMinutes <= 0) {
                "잠글 시간을 1분 이상 선택해 주세요"
            } else {
                val now = LocalDateTime.now()
                "${formatLockEndTime(now, now.plusMinutes(totalAntiBypassMinutes.toLong()))} 해제"
            }
        }

        Dialog(
            onDismissRequest = { showAntiBypassDialog = false },
            properties = DialogProperties(usePlatformDefaultWidth = false),
        ) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth(0.92f)
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .imePadding(),
                shape = RoundedCornerShape(22.dp),
                color = palette.surface,
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(22.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    Text(
                        text = "차단 설정 해제 방지",
                        color = palette.textPrimary,
                        fontWeight = FontWeight.Bold,
                        fontSize = 18.sp,
                    )
                    Text(
                        text = "지정한 시간 동안 차단 해제·삭제·시간 늘리기를 막습니다.\n새 차단 추가 및 제한 시간 줄이기(수정)는 계속 가능합니다.",
                        color = palette.textSecondary,
                        fontSize = 13.sp,
                        lineHeight = 19.sp,
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "잠금 기간 (1분 ~ 7일)",
                            color = palette.textSecondary,
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Text(
                            text = formatDurationKorean(totalAntiBypassMinutes),
                            style = TabularTextStyle,
                            color = palette.accent,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold,
                        )
                    }

                    DurationWheelPicker(
                        hours = lockHours,
                        minutes = lockMinutes,
                        showDays = true,
                        days = lockDays,
                        maxDays = 7,
                        maxTotalMinutes = maxAntiBypassMinutes,
                        onDaysChanged = { newD ->
                            lockDays = newD.coerceIn(0, 7)
                            if (lockDays >= 7) {
                                lockHours = 0
                                lockMinutes = 0
                            }
                        },
                        onTimeChanged = { newH, newM ->
                            if (lockDays >= 7) {
                                lockHours = 0
                                lockMinutes = 0
                            } else {
                                lockHours = newH
                                lockMinutes = newM
                            }
                        },
                    )

                    Text(
                        text = unlockTimeText,
                        style = TabularTextStyle,
                        color = if (totalAntiBypassMinutes > 0) palette.accent else palette.textTertiary,
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.fillMaxWidth(),
                        textAlign = TextAlign.Center,
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        TextButton(onClick = { showAntiBypassDialog = false }) {
                            Text("취소", color = palette.textSecondary)
                        }
                        Button(
                            enabled = totalAntiBypassMinutes > 0,
                            onClick = {
                                viewModel.setBlockSettingsLock(totalAntiBypassMinutes.toLong())
                                showAntiBypassDialog = false
                            },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = palette.accent,
                                contentColor = palette.onAccent,
                            ),
                        ) {
                            Text("잠금 시작", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AppLimitsSubTab(
    state: MainUiState,
    viewModel: MainViewModel,
    isLocked: Boolean,
) {
    val palette = LocalDeepOffPalette.current
    var editingLimitContract by remember { mutableStateOf<pony.tothemoon.core.database.PromiseContractEntity?>(null) }
    var editingLimitTitle by remember { mutableStateOf("") }

    Box(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            // 일일 사용 시간 제한 섹션
            Text(
                text = "일일 앱 사용 제한",
                color = palette.textPrimary,
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold,
            )

            if (state.promises.isEmpty()) {
                ObsidianCard {
                    Text(
                        text = "설정된 일일 앱 사용 제한이 없습니다.\n오른쪽 아래 '+' 버튼으로 하루 사용 한도를 설정하세요.",
                        color = palette.textTertiary,
                        fontSize = 13.sp,
                        lineHeight = 19.sp,
                        modifier = Modifier.padding(18.dp),
                    )
                }
            } else {
            state.promises.forEach { contract ->
                val apps = state.promiseAppsMap[contract.id].orEmpty()
                val isSharedGroup = apps.size > 1
                val appTitle = when {
                    apps.isEmpty() -> "제한 규칙 #${contract.id}"
                    apps.size == 1 -> apps.first().name
                    else -> "${apps.first().name} 외 ${apps.size - 1}개"
                }
                val usedMs = apps.sumOf { state.todayAppUsageMs[it.packageName] ?: 0L }
                val limitMs = (contract.dailyMinutes.coerceAtLeast(1) * 60_000L)
                val ratio = (usedMs.toFloat() / limitMs.toFloat()).coerceIn(0f, 1f)
                val pct = (ratio * 100f).toInt().coerceIn(0, 100)
                val usedMins = (usedMs / 60_000L).toInt()
                val isExceeded = usedMs >= limitMs
                val baseLimitLabel = "하루 ${formatMinutesKorean(contract.dailyMinutes)}"
                val limitLabel = if (isSharedGroup) "$baseLimitLabel 시간 공유" else "$baseLimitLabel 제한"
                val barColor = if (pct >= 90) palette.danger else palette.accent

                ObsidianCard {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Row(
                                modifier = Modifier.weight(1f),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                WaveLoopAppIcons(apps = apps)
                                if (apps.isNotEmpty()) {
                                    Spacer(modifier = Modifier.width(12.dp))
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = appTitle,
                                        color = palette.textPrimary,
                                        fontSize = 15.sp,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        text = limitLabel,
                                        color = if (isSharedGroup) palette.accent else palette.textSecondary,
                                        fontSize = 12.sp,
                                        maxLines = 1,
                                    )
                                }
                            }
                            if (isExceeded) {
                                Text(
                                    text = "차단됨",
                                    color = palette.danger,
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(palette.dangerSoft)
                                        .padding(horizontal = 8.dp, vertical = 4.dp),
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = "오늘 ${formatMinutesKorean(usedMins)} / ${formatMinutesKorean(contract.dailyMinutes)} 사용",
                                style = TabularTextStyle,
                                color = palette.textSecondary,
                                fontSize = 12.sp,
                            )
                            Text(
                                text = "${pct}%",
                                style = TabularTextStyle,
                                color = barColor,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                            )
                        }

                        // v5.4.6 원형 진행 바
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(7.dp)
                                .clip(CircleShape)
                                .background(palette.surfaceElevated),
                        ) {
                            if (ratio > 0f) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth(ratio)
                                        .fillMaxHeight()
                                        .clip(CircleShape)
                                        .background(barColor),
                                )
                            }
                        }

                        // 깔끔한 수정 / 삭제 버튼 (해제 방지 중에도 수정으로 시간 줄이기 가능)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(palette.surfaceElevated)
                                    .clickable {
                                        editingLimitTitle = appTitle
                                        editingLimitContract = contract
                                    }
                                    .padding(vertical = 8.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = "수정",
                                    color = palette.textPrimary,
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                )
                            }

                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(if (!isLocked) palette.dangerSoft else palette.surfaceElevated.copy(alpha = 0.6f))
                                    .clickable(enabled = !isLocked) {
                                        viewModel.deletePromise(contract.id)
                                    }
                                    .padding(vertical = 8.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = "삭제",
                                    color = if (!isLocked) palette.danger else palette.textTertiary.copy(alpha = 0.4f),
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                )
                            }
                        }
                    }
                }
            }
        }

            Spacer(modifier = Modifier.height(108.dp))
        }
    }

    editingLimitContract?.let { contract ->
        val existingApps = state.promiseAppsMap[contract.id].orEmpty()
        val existingPackages = remember(contract.id, existingApps) {
            existingApps.map { it.packageName }.toSet()
        }
        var selectedPackages by remember(contract.id) { mutableStateOf(existingPackages) }
        var showEditAppPicker by remember(contract.id) { mutableStateOf(false) }

        val maxAllowed = if (isLocked) {
            contract.dailyMinutes.coerceAtLeast(1)
        } else {
            23 * 60 + 59
        }
        val initialMinutes = contract.dailyMinutes.coerceIn(1, maxAllowed)
        var editMinutes by remember(contract.id, isLocked) { mutableIntStateOf(initialMinutes) }
        val canSave = selectedPackages.isNotEmpty() &&
            editMinutes in 1..maxAllowed &&
            (!isLocked || editMinutes < contract.dailyMinutes || selectedPackages.size > existingPackages.size)

        Dialog(
            onDismissRequest = { editingLimitContract = null },
            properties = DialogProperties(usePlatformDefaultWidth = false),
        ) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth(0.92f)
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .imePadding(),
                shape = RoundedCornerShape(22.dp),
                color = palette.surface,
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(22.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    Text(
                        text = "$editingLimitTitle 제한 수정",
                        color = palette.textPrimary,
                        fontWeight = FontWeight.Bold,
                        fontSize = 18.sp,
                    )

                    if (isLocked) {
                        Text(
                            text = "해제 방지 중에는 제한 시간 줄이기(${formatMinutesKorean(contract.dailyMinutes)} 이하) 또는 대상 앱 추가만 가능합니다.",
                            color = palette.accent,
                            fontSize = 12.5.sp,
                            lineHeight = 18.sp,
                        )
                    }

                    OutlinedButton(
                        onClick = { showEditAppPicker = true },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                    ) {
                        Text(
                            text = "대상 앱 (${selectedPackages.size}개)",
                            color = palette.textPrimary,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "하루 허용 시간",
                            color = palette.textSecondary,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Text(
                            text = formatMinutesKorean(editMinutes),
                            style = TabularTextStyle,
                            color = palette.accent,
                            fontSize = 20.sp,
                            fontWeight = FontWeight.Bold,
                        )
                    }

                    DurationWheelPicker(
                        hours = editMinutes / 60,
                        minutes = editMinutes % 60,
                        maxTotalMinutes = maxAllowed,
                        onTimeChanged = { h, m ->
                            editMinutes = (h * 60 + m).coerceIn(0, maxAllowed)
                        },
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        TextButton(onClick = { editingLimitContract = null }) {
                            Text("취소", color = palette.textSecondary)
                        }
                        Button(
                            onClick = {
                                viewModel.updateDailyAppLimit(
                                    contractId = contract.id,
                                    dailyMinutes = editMinutes,
                                    updatedPackages = selectedPackages,
                                )
                                editingLimitContract = null
                            },
                            enabled = canSave,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = palette.accent,
                                contentColor = palette.onAccent,
                            ),
                        ) {
                            Text("저장", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }

        if (showEditAppPicker) {
            AppIconGridPickerDialog(
                title = if (isLocked) "대상 앱 추가 (기존 앱 해제 불가)" else "대상 앱 선택",
                apps = state.installedApps,
                selected = selectedPackages,
                onToggle = { pkg ->
                    if (pkg in selectedPackages) {
                        if (!isLocked || pkg !in existingPackages) {
                            selectedPackages = selectedPackages - pkg
                        }
                    } else {
                        selectedPackages = selectedPackages + pkg
                    }
                },
                onDismiss = { showEditAppPicker = false },
            )
        }
    }
}

@Composable
private fun AddDailyAppLimitDialog(
    state: MainUiState,
    onDismiss: () -> Unit,
    onConfirm: (minutes: Int, packages: Set<String>, shareTime: Boolean) -> Unit,
) {
    val palette = LocalDeepOffPalette.current
    var selectedPackages by remember { mutableStateOf<Set<String>>(emptySet()) }
    var dailyMinutes by remember { mutableIntStateOf(60) }
    var shareTime by remember { mutableStateOf(false) }
    var showAppPicker by remember { mutableStateOf(false) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.92f)
                .statusBarsPadding()
                .navigationBarsPadding()
                .imePadding(),
            shape = RoundedCornerShape(22.dp),
            color = palette.surface,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(22.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Text(
                    text = "일일 앱 사용 제한 추가",
                    color = palette.textPrimary,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                )

                OutlinedButton(
                    onClick = { showAppPicker = true },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                ) {
                    Text(
                        text = if (selectedPackages.isEmpty()) "제한할 앱 선택" else "선택된 앱 ${selectedPackages.size}개 변경",
                        color = palette.textPrimary,
                        fontWeight = FontWeight.SemiBold,
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("하루 허용 시간", color = palette.textSecondary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    Text(
                        text = formatMinutesKorean(dailyMinutes),
                        style = TabularTextStyle,
                        color = palette.accent,
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold,
                    )
                }
                DurationWheelPicker(
                    hours = dailyMinutes / 60,
                    minutes = dailyMinutes % 60,
                    maxTotalMinutes = 23 * 60 + 59,
                    onTimeChanged = { h, m ->
                        dailyMinutes = (h * 60 + m).coerceIn(0, 23 * 60 + 59)
                    },
                )

                if (selectedPackages.size > 1) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("선택 앱 합산 시간 공유", color = palette.textPrimary, fontSize = 13.5.sp)
                        Switch(
                            checked = shareTime,
                            onCheckedChange = { shareTime = it },
                            colors = deepOffSwitchColors(),
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    TextButton(onClick = onDismiss) {
                        Text("취소", color = palette.textSecondary)
                    }
                    Button(
                        onClick = { onConfirm(dailyMinutes, selectedPackages, shareTime) },
                        enabled = selectedPackages.isNotEmpty() && dailyMinutes > 0,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = palette.accent,
                            contentColor = palette.onAccent,
                        ),
                    ) {
                        Text("추가", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }

    if (showAppPicker) {
        AppIconGridPickerDialog(
            title = "제한할 앱 선택",
            apps = state.installedApps,
            selected = selectedPackages,
            onToggle = { pkg ->
                selectedPackages = if (pkg in selectedPackages) selectedPackages - pkg else selectedPackages + pkg
            },
            onDismiss = { showAppPicker = false },
        )
    }
}

@Composable
private fun AddAppIndividualLockDialog(
    state: MainUiState,
    onDismiss: () -> Unit,
    onConfirm: (AppIndividualLock) -> Unit,
) {
    val palette = LocalDeepOffPalette.current
    var selectedPkg by remember { mutableStateOf<String?>(null) }
    var lockKind by remember { mutableIntStateOf(0) } // 0=N시간 잠금, 1=매일 시간대
    var durationHours by remember { mutableIntStateOf(2) }
    var startHour by remember { mutableIntStateOf(22) }
    var endHour by remember { mutableIntStateOf(7) }
    var showAppPicker by remember { mutableStateOf(false) }

    val selectedApp = state.installedApps.firstOrNull { it.packageName == selectedPkg }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = palette.surface,
        title = {
            Text("개별 앱 잠금 추가", color = palette.textPrimary, fontWeight = FontWeight.Bold)
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedButton(
                    onClick = { showAppPicker = true },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                ) {
                    Text(
                        text = selectedApp?.name ?: "잠글 앱 1개 선택",
                        color = palette.textPrimary,
                    )
                }

                SlidingLiquidSegmentedControl(
                    items = listOf("N시간 잠금", "매일 시간대"),
                    selectedIndex = lockKind,
                    onSelect = { lockKind = it },
                )

                if (lockKind == 0) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(1, 2, 4, 8, 24).forEach { h ->
                            val sel = durationHours == h
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(if (sel) palette.accent else palette.surfaceElevated)
                                    .clickable { durationHours = h }
                                    .padding(vertical = 9.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = "${h}시간",
                                    color = if (sel) palette.onAccent else palette.textPrimary,
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.Bold,
                                )
                            }
                        }
                    }
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("시작", color = palette.textSecondary, fontSize = 13.sp)
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(onClick = { startHour = (startHour + 23) % 24 }) {
                                Icon(Icons.Rounded.Remove, contentDescription = null, tint = palette.textPrimary)
                            }
                            Text(
                                text = String.format(Locale.US, "%02d:00", startHour),
                                style = TabularTextStyle,
                                color = palette.textPrimary,
                                fontWeight = FontWeight.Bold,
                            )
                            IconButton(onClick = { startHour = (startHour + 1) % 24 }) {
                                Icon(Icons.Rounded.Add, contentDescription = null, tint = palette.textPrimary)
                            }
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("종료", color = palette.textSecondary, fontSize = 13.sp)
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(onClick = { endHour = (endHour + 23) % 24 }) {
                                Icon(Icons.Rounded.Remove, contentDescription = null, tint = palette.textPrimary)
                            }
                            Text(
                                text = String.format(Locale.US, "%02d:00", endHour),
                                style = TabularTextStyle,
                                color = palette.textPrimary,
                                fontWeight = FontWeight.Bold,
                            )
                            IconButton(onClick = { endHour = (endHour + 1) % 24 }) {
                                Icon(Icons.Rounded.Add, contentDescription = null, tint = palette.textPrimary)
                            }
                        }
                    }
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("취소", color = palette.textSecondary) }
        },
        confirmButton = {
            Button(
                onClick = {
                    val app = selectedApp ?: return@Button
                    val entry = if (lockKind == 0) {
                        AppIndividualLock(
                            packageName = app.packageName,
                            appName = app.name,
                            lockUntilEpochMs = System.currentTimeMillis() + durationHours * 3_600_000L,
                        )
                    } else {
                        AppIndividualLock(
                            packageName = app.packageName,
                            appName = app.name,
                            dailyStartMinute = startHour * 60,
                            dailyEndMinute = endHour * 60,
                        )
                    }
                    onConfirm(entry)
                },
                enabled = selectedApp != null && (lockKind == 0 || startHour != endHour),
                colors = ButtonDefaults.buttonColors(
                    containerColor = palette.accent,
                    contentColor = palette.onAccent,
                ),
            ) {
                Text("저장", fontWeight = FontWeight.Bold)
            }
        },
    )

    if (showAppPicker) {
        AppIconGridPickerDialog(
            title = "앱 선택",
            apps = state.installedApps,
            selected = selectedPkg?.let { setOf(it) } ?: emptySet(),
            onToggle = { pkg ->
                selectedPkg = pkg
                showAppPicker = false
            },
            onDismiss = { showAppPicker = false },
        )
    }
}

@Composable
private fun WebsiteBlockSubTab(
    state: MainUiState,
    viewModel: MainViewModel,
    isLocked: Boolean,
) {
    val palette = LocalDeepOffPalette.current
    val blockedHosts by viewModel.blockedHosts.collectAsState()
    val blockedExactPaths by viewModel.blockedExactPaths.collectAsState()
    val recentVisits by viewModel.recent7DayVisits.collectAsState()
    val appIndividualLocks by viewModel.appIndividualLocks.collectAsState()

    var scopeIdx by rememberSaveable { mutableIntStateOf(0) } // 0 = 메인 도메인, 1 = 정확한 주소
    var expanded by rememberSaveable(scopeIdx) { mutableStateOf(false) }
    var showBlockedModal by remember { mutableStateOf(false) }
    var showAddWebsiteDialog by remember { mutableStateOf(false) }

    val autoShortFormRules = remember(state.settings.blockedShortForms) {
        viewModel.getAutoBlockedShortFormRules()
    }
    val autoAppDomains = remember(appIndividualLocks, state.activeTimer, state.promises) {
        viewModel.getAutoBlockedAppDomains()
    }
    val totalBlockedCount = blockedHosts.size + blockedExactPaths.size + autoShortFormRules.size + autoAppDomains.size

    val unblockedVisits = remember(recentVisits, scopeIdx, blockedHosts, blockedExactPaths) {
        val blockedHostsLower = blockedHosts.map { it.lowercase() }.toSet()
        val blockedPathsLower = blockedExactPaths.map { it.lowercase() }.toSet()

        val base = if (scopeIdx == 0) {
            recentVisits
                .groupBy { it.host.lowercase() }
                .map { (hostLower, list) ->
                    SiteVisitEntry(
                        host = hostLower,
                        exactPath = hostLower,
                        visitCount = list.sumOf { it.visitCount },
                        lastVisitedMs = list.maxOf { it.lastVisitedMs },
                    )
                }
                .filter { entry -> entry.host.lowercase() !in blockedHostsLower }
        } else {
            recentVisits.filter { entry ->
                val hostLower = entry.host.lowercase()
                val pathLower = entry.exactPath.lowercase()
                hostLower !in blockedHostsLower && pathLower !in blockedPathsLower
            }
        }
        base.sortedWith(
            compareByDescending<SiteVisitEntry> { it.visitCount }
                .thenByDescending { it.lastVisitedMs },
        )
    }

    val maxDisplayCount = if (expanded) 10 else 5
    val visibleVisits = remember(unblockedVisits, maxDisplayCount) {
        unblockedVisits.take(maxDisplayCount)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        // 1. 상단 액션 바: 차단 목록 모달 + 직접 추가 (동일 높이 46dp 정렬)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Surface(
                modifier = Modifier
                    .weight(1f)
                    .height(46.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .clickable { showBlockedModal = true },
                shape = RoundedCornerShape(14.dp),
                color = palette.accentSoft,
                border = androidx.compose.foundation.BorderStroke(1.dp, palette.accent.copy(alpha = 0.55f)),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 12.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Lock,
                        contentDescription = null,
                        tint = palette.accent,
                        modifier = Modifier.size(15.dp),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "차단 목록 ($totalBlockedCount)",
                        style = TabularTextStyle,
                        color = palette.accent,
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            Surface(
                modifier = Modifier
                    .weight(1f)
                    .height(46.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .clickable { showAddWebsiteDialog = true },
                shape = RoundedCornerShape(14.dp),
                color = palette.accent,
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 12.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "+ 직접 추가",
                        color = palette.onAccent,
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        softWrap = false,
                    )
                }
            }
        }

        // 2. 2-모드 토글: 메인 도메인 | 정확한 주소
        SlidingLiquidSegmentedControl(
            items = listOf("메인 도메인", "정확한 주소"),
            selectedIndex = scopeIdx,
            onSelect = { scopeIdx = it },
        )

        // 3. 최근 7일 많이 방문한 사이트 (등록된 사이트 제외)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "최근 7일 많이 방문한 사이트",
                color = palette.textPrimary,
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold,
            )
            if (unblockedVisits.isNotEmpty()) {
                Text(
                    text = "미차단 ${unblockedVisits.size}개",
                    style = TabularTextStyle,
                    color = palette.textTertiary,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                )
            }
        }

        if (visibleVisits.isEmpty()) {
            ObsidianCard {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Language,
                        contentDescription = null,
                        tint = palette.textTertiary,
                        modifier = Modifier.size(28.dp),
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = if (recentVisits.isEmpty()) {
                            "최근 7일간 기록된 브라우저 방문 내역이 없습니다."
                        } else {
                            "최근 7일간 방문한 사이트가 모두 차단 목록에 등록되어 있습니다."
                        },
                        color = palette.textSecondary,
                        fontSize = 13.sp,
                        textAlign = TextAlign.Center,
                    )
                }
            }
        } else {
            ObsidianCard {
                Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                    val isHostMode = scopeIdx == 0
                    visibleVisits.forEachIndexed { idx, entry ->
                        val target = if (isHostMode) entry.host else entry.exactPath
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            WebsiteFavicon(
                                host = entry.host,
                                size = 36.dp,
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(2.dp),
                            ) {
                                Text(
                                    text = target,
                                    color = palette.textPrimary,
                                    fontSize = 13.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = "${entry.visitCount}회 방문",
                                    style = TabularTextStyle,
                                    color = palette.textSecondary,
                                    fontSize = 11.5.sp,
                                    maxLines = 1,
                                )
                            }
                            Spacer(modifier = Modifier.width(10.dp))
                            Box(
                                modifier = Modifier
                                    .height(32.dp)
                                    .clip(RoundedCornerShape(9.dp))
                                    .background(palette.accentSoft)
                                    .border(
                                        width = 0.75.dp,
                                        color = palette.accent.copy(alpha = 0.45f),
                                        shape = RoundedCornerShape(9.dp),
                                    )
                                    .clickable {
                                        if (isHostMode) {
                                            viewModel.addBlockedHost(target)
                                        } else {
                                            viewModel.addBlockedExactPath(target)
                                        }
                                    }
                                    .padding(horizontal = 14.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = "차단",
                                    color = palette.accent,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    softWrap = false,
                                )
                            }
                        }
                        if (idx < visibleVisits.lastIndex) {
                            HorizontalDivider(thickness = 0.5.dp, color = palette.divider)
                        }
                    }

                    if (unblockedVisits.size > 5) {
                        HorizontalDivider(thickness = 0.5.dp, color = palette.divider)
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { expanded = !expanded }
                                .padding(vertical = 12.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = if (expanded) "접기" else "더보기 (최대 10개)",
                                color = palette.textSecondary,
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(116.dp))
    }

    if (showBlockedModal) {
        BlockedWebsitesModalDialog(
            blockedHosts = blockedHosts,
            blockedExactPaths = blockedExactPaths,
            autoShortFormRules = autoShortFormRules,
            autoAppDomains = autoAppDomains,
            isLocked = isLocked,
            onRemoveHost = { viewModel.removeBlockedHost(it) },
            onRemoveExactPath = { viewModel.removeBlockedExactPath(it) },
            onDismiss = { showBlockedModal = false },
        )
    }

    if (showAddWebsiteDialog) {
        AddWebsiteManualDialog(
            onAddHost = { raw ->
                viewModel.addBlockedHost(raw)
                showAddWebsiteDialog = false
            },
            onAddExactPath = { raw ->
                viewModel.addBlockedExactPath(raw)
                showAddWebsiteDialog = false
            },
            onDismiss = { showAddWebsiteDialog = false },
        )
    }
}

@Composable
private fun BlockedWebsitesModalDialog(
    blockedHosts: Set<String>,
    blockedExactPaths: Set<String>,
    autoShortFormRules: List<Pair<String, String>>,
    autoAppDomains: List<Pair<String, String>>,
    isLocked: Boolean,
    onRemoveHost: (String) -> Unit,
    onRemoveExactPath: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val palette = LocalDeepOffPalette.current
    val totalCount = blockedHosts.size + blockedExactPaths.size + autoShortFormRules.size + autoAppDomains.size

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .navigationBarsPadding()
                .imePadding()
                .padding(horizontal = 20.dp, vertical = 24.dp),
            contentAlignment = Alignment.Center,
        ) {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                color = palette.surface,
                border = androidx.compose.foundation.BorderStroke(0.5.dp, palette.divider),
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 18.dp, end = 8.dp, top = 14.dp, bottom = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "차단 목록 ($totalCount)",
                            style = TabularTextStyle,
                            color = palette.textPrimary,
                            fontSize = 17.sp,
                            fontWeight = FontWeight.Bold,
                        )
                        IconButton(onClick = onDismiss) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "닫기",
                                tint = palette.textSecondary,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    }
                    HorizontalDivider(thickness = 0.5.dp, color = palette.divider)

                    if (totalCount == 0) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 24.dp, vertical = 40.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Language,
                                contentDescription = null,
                                tint = palette.textTertiary,
                                modifier = Modifier.size(30.dp),
                            )
                            Text(
                                text = "차단된 웹사이트가 없습니다.",
                                color = palette.textSecondary,
                                fontSize = 13.5.sp,
                                textAlign = TextAlign.Center,
                            )
                        }
                    } else {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 520.dp)
                                .verticalScroll(rememberScrollState())
                                .padding(horizontal = 18.dp, vertical = 14.dp),
                            verticalArrangement = Arrangement.spacedBy(16.dp),
                        ) {
                            // 1. 직접 차단한 사이트
                            if (blockedHosts.isNotEmpty() || blockedExactPaths.isNotEmpty()) {
                                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text(
                                        text = "직접 차단한 사이트",
                                        color = palette.textSecondary,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold,
                                    )
                                    val sortedHosts = blockedHosts.sorted()
                                    val sortedPaths = blockedExactPaths.sorted()
                                    sortedHosts.forEachIndexed { idx, host ->
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(vertical = 6.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            WebsiteFavicon(host = host, size = 28.dp)
                                            Spacer(modifier = Modifier.width(10.dp))
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = host,
                                                    color = palette.textPrimary,
                                                    fontSize = 13.5.sp,
                                                    fontWeight = FontWeight.Medium,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                )
                                                Text(
                                                    text = "메인 도메인 전체 차단",
                                                    color = palette.textTertiary,
                                                    fontSize = 11.sp,
                                                )
                                            }
                                            IconButton(
                                                onClick = { onRemoveHost(host) },
                                                enabled = !isLocked,
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Rounded.Delete,
                                                    contentDescription = "삭제",
                                                    tint = if (!isLocked) palette.danger else palette.textTertiary.copy(alpha = 0.35f),
                                                    modifier = Modifier.size(18.dp),
                                                )
                                            }
                                        }
                                        if (idx < sortedHosts.lastIndex || sortedPaths.isNotEmpty()) {
                                            HorizontalDivider(thickness = 0.5.dp, color = palette.divider)
                                        }
                                    }
                                    sortedPaths.forEachIndexed { idx, path ->
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(vertical = 6.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            WebsiteFavicon(host = path.substringBefore('/'), size = 28.dp)
                                            Spacer(modifier = Modifier.width(10.dp))
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = path,
                                                    color = palette.textPrimary,
                                                    fontSize = 13.sp,
                                                    fontWeight = FontWeight.Medium,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                )
                                                Text(
                                                    text = "정확한 주소 차단",
                                                    color = palette.textTertiary,
                                                    fontSize = 11.sp,
                                                )
                                            }
                                            IconButton(
                                                onClick = { onRemoveExactPath(path) },
                                                enabled = !isLocked,
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Rounded.Delete,
                                                    contentDescription = "삭제",
                                                    tint = if (!isLocked) palette.danger else palette.textTertiary.copy(alpha = 0.35f),
                                                    modifier = Modifier.size(18.dp),
                                                )
                                            }
                                        }
                                        if (idx < sortedPaths.lastIndex) {
                                            HorizontalDivider(thickness = 0.5.dp, color = palette.divider)
                                        }
                                    }
                                }
                            }

                            // 2. 숏폼 자동 차단
                            if (autoShortFormRules.isNotEmpty()) {
                                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text(
                                        text = "숏폼 자동 차단",
                                        color = palette.textSecondary,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold,
                                    )
                                    autoShortFormRules.forEachIndexed { idx, (rule, label) ->
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(vertical = 6.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            WebsiteFavicon(host = rule.substringBefore('/'), size = 28.dp)
                                            Spacer(modifier = Modifier.width(10.dp))
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = rule,
                                                    color = palette.textPrimary,
                                                    fontSize = 13.sp,
                                                    fontWeight = FontWeight.Medium,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                )
                                                Text(
                                                    text = label,
                                                    color = palette.textTertiary,
                                                    fontSize = 11.sp,
                                                )
                                            }
                                            Box(
                                                modifier = Modifier
                                                    .clip(RoundedCornerShape(6.dp))
                                                    .background(palette.accentSoft)
                                                    .padding(horizontal = 8.dp, vertical = 3.dp),
                                            ) {
                                                Text(
                                                    text = "자동",
                                                    color = palette.accent,
                                                    fontSize = 10.5.sp,
                                                    fontWeight = FontWeight.Bold,
                                                )
                                            }
                                        }
                                        if (idx < autoShortFormRules.lastIndex) {
                                            HorizontalDivider(thickness = 0.5.dp, color = palette.divider)
                                        }
                                    }
                                }
                            }

                            // 3. 앱 잠금 연동 도메인
                            if (autoAppDomains.isNotEmpty()) {
                                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text(
                                        text = "앱 잠금 연동 도메인",
                                        color = palette.textSecondary,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold,
                                    )
                                    autoAppDomains.forEachIndexed { idx, (domain, appLabel) ->
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(vertical = 6.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            WebsiteFavicon(host = domain, size = 28.dp)
                                            Spacer(modifier = Modifier.width(10.dp))
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = domain,
                                                    color = palette.textPrimary,
                                                    fontSize = 13.sp,
                                                    fontWeight = FontWeight.Medium,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                )
                                                Text(
                                                    text = appLabel,
                                                    color = palette.textTertiary,
                                                    fontSize = 11.sp,
                                                )
                                            }
                                            Box(
                                                modifier = Modifier
                                                    .clip(RoundedCornerShape(6.dp))
                                                    .background(palette.surfaceElevated)
                                                    .padding(horizontal = 8.dp, vertical = 3.dp),
                                            ) {
                                                Text(
                                                    text = "자동",
                                                    color = palette.textSecondary,
                                                    fontSize = 10.5.sp,
                                                    fontWeight = FontWeight.SemiBold,
                                                )
                                            }
                                        }
                                        if (idx < autoAppDomains.lastIndex) {
                                            HorizontalDivider(thickness = 0.5.dp, color = palette.divider)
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

@Composable
private fun AddWebsiteManualDialog(
    onAddHost: (String) -> Unit,
    onAddExactPath: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val palette = LocalDeepOffPalette.current
    var inputUrl by remember { mutableStateOf("") }
    var isExactMode by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding(),
        containerColor = palette.surface,
        title = {
            Text(
                text = "웹사이트 직접 추가",
                color = palette.textPrimary,
                fontSize = 17.sp,
                fontWeight = FontWeight.Bold,
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    listOf(false to "메인 도메인", true to "정확한 주소").forEach { (exact, label) ->
                        val selected = isExactMode == exact
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (selected) palette.accent else palette.surfaceElevated)
                                .clickable { isExactMode = exact }
                                .padding(vertical = 9.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = label,
                                color = if (selected) palette.onAccent else palette.textPrimary,
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                    }
                }

                OutlinedTextField(
                    value = inputUrl,
                    onValueChange = { inputUrl = it },
                    placeholder = {
                        Text(
                            text = if (isExactMode) "예: reddit.com/r/all" else "예: youtube.com",
                            color = palette.textTertiary,
                            fontSize = 13.sp,
                        )
                    },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = palette.accent,
                        unfocusedBorderColor = palette.divider,
                        focusedTextColor = palette.textPrimary,
                        unfocusedTextColor = palette.textPrimary,
                    ),
                )

                Text(
                    text = if (isExactMode) {
                        "입력한 정확한 경로만 브라우저에서 차단합니다."
                    } else {
                        "입력한 도메인 전체를 브라우저에서 차단합니다."
                    },
                    color = palette.textSecondary,
                    fontSize = 12.sp,
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("취소", color = palette.textSecondary)
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val trimmed = inputUrl.trim()
                    if (trimmed.isNotEmpty()) {
                        if (isExactMode) onAddExactPath(trimmed) else onAddHost(trimmed)
                    }
                },
                enabled = inputUrl.isNotBlank(),
                colors = ButtonDefaults.buttonColors(
                    containerColor = palette.accent,
                    contentColor = palette.onAccent,
                ),
            ) {
                Text("차단 추가", fontWeight = FontWeight.Bold)
            }
        },
    )
}

@Composable
private fun ShortFormSubTab(
    state: MainUiState,
    viewModel: MainViewModel,
    isLocked: Boolean,
) {
    val palette = LocalDeepOffPalette.current
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        ObsidianCard {
            val platforms = listOf(
                Triple(ShortFormPlatform.YOUTUBE, "유튜브 쇼츠 차단", "쇼츠 피드 진입 시 즉시 이탈"),
                Triple(ShortFormPlatform.INSTAGRAM, "인스타그램 릴스 차단", "릴스 탭 및 릴스 영상 차단"),
                Triple(ShortFormPlatform.TIKTOK, "틱톡 차단", "틱톡 앱 실행 및 피드 차단"),
                Triple(ShortFormPlatform.NAVER_CLIP, "네이버 클립 차단", "네이버 앱 클립 탭과 클립 주소 차단"),
                Triple(ShortFormPlatform.FACEBOOK, "페이스북 릴스 차단", "릴스 탭 및 릴스 영상 차단"),
            )
            platforms.forEachIndexed { idx, (platform, title, desc) ->
                val enabled = platform in state.settings.blockedShortForms
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(title, color = palette.textPrimary, fontSize = 14.5.sp, fontWeight = FontWeight.SemiBold)
                        Text(desc, color = palette.textSecondary, fontSize = 12.sp)
                    }
                    Switch(
                        checked = enabled,
                        onCheckedChange = { want ->
                            if (want || !isLocked) viewModel.setShortFormBlock(platform, want)
                        },
                        enabled = !enabled || !isLocked,
                        colors = deepOffSwitchColors(),
                    )
                }
                if (idx < platforms.lastIndex) {
                    HorizontalDivider(thickness = 0.5.dp, color = palette.divider)
                }
            }
        }

        ObsidianCard {
            val incog = state.settings.blockIncognitoEnabled
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("브라우저 시크릿 모드 차단", color = palette.textPrimary, fontSize = 14.5.sp, fontWeight = FontWeight.SemiBold)
                    Text("우회 접속용 시크릿 탭 실행을 차단합니다", color = palette.textSecondary, fontSize = 12.sp)
                }
                Switch(
                    checked = incog,
                    onCheckedChange = { want ->
                        if (want || !isLocked) viewModel.setBlockIncognito(want)
                    },
                    enabled = !incog || !isLocked,
                    colors = deepOffSwitchColors(),
                )
            }
        }
        Spacer(modifier = Modifier.height(116.dp))
    }
}

// =========================================================================
// 03. 통합 통계 탭 ([일간 | 주간 | 월간] + 2색 듀얼 차트 + 24시간 분포 + 앱/웹 TOP)
// =========================================================================
@Composable
fun StatsTab(
    state: MainUiState,
    viewModel: MainViewModel,
) {
    val palette = LocalDeepOffPalette.current
    LaunchedEffect(Unit) {
        viewModel.refreshTodayAppUsage()
    }
    val todayDateSubtitle = remember(state.todayScreenTimeMinutes) {
        val today = LocalDate.now()
        val dow = when (today.dayOfWeek) {
            java.time.DayOfWeek.MONDAY -> "월"
            java.time.DayOfWeek.TUESDAY -> "화"
            java.time.DayOfWeek.WEDNESDAY -> "수"
            java.time.DayOfWeek.THURSDAY -> "목"
            java.time.DayOfWeek.FRIDAY -> "금"
            java.time.DayOfWeek.SATURDAY -> "토"
            java.time.DayOfWeek.SUNDAY -> "일"
        }
        "${today.monthValue}월 ${today.dayOfMonth}일 (${dow})"
    }

    val dailyUsage7 = remember(state.dailyScreenTime7Days) {
        state.dailyScreenTime7Days.map { it.second }
    }
    val dailyFocus7 = remember(state.dailyFocusMinutes7Days) {
        state.dailyFocusMinutes7Days.map { it.second }
    }
    val recent7Labels = remember(state.todayScreenTimeMinutes) { defaultRecent7DayLabels() }

    val todayTopApps = remember(state.todayAppUsageMs, state.topUsedAppsToday, state.installedApps) {
        val appByPkg = state.installedApps.associateBy { it.packageName }
        val fromMs = state.todayAppUsageMs.entries
            .mapNotNull { (pkg, ms) ->
                val mins = (ms / 60_000L).toInt()
                if (mins <= 0) {
                    null
                } else {
                    CompactAppUsageItem(
                        appName = appByPkg[pkg]?.name ?: pkg.substringAfterLast('.'),
                        minutes = mins,
                        packageName = pkg,
                    )
                }
            }
            .sortedByDescending { it.minutes }
        if (fromMs.isNotEmpty()) {
            fromMs
        } else {
            state.topUsedAppsToday
                .filter { it.second > 0 }
                .map { (app, mins) ->
                    CompactAppUsageItem(
                        appName = app.name,
                        minutes = mins,
                        packageName = app.packageName,
                    )
                }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.canvas)
            .statusBarsPadding()
            .padding(horizontal = 20.dp)
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Spacer(modifier = Modifier.height(4.dp))
        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(
                text = "통계",
                fontSize = 22.sp,
                fontWeight = FontWeight.Bold,
                color = palette.textPrimary,
                letterSpacing = (-0.4).sp,
            )
            Text(
                text = todayDateSubtitle,
                style = TabularTextStyle,
                fontSize = 12.5.sp,
                color = palette.textTertiary,
                fontWeight = FontWeight.Medium,
            )
        }

        TodaySummaryDualCard(
            todayUsageMinutes = state.todayScreenTimeMinutes,
            todayFocusMinutes = state.todayFocusMinutes,
        )

        Recent7DaysMiniChart(
            dailyUsageMinutes = dailyUsage7,
            dailyFocusMinutes = dailyFocus7,
            dayLabels = recent7Labels,
        )

        TopAppsCompactList(
            items = todayTopApps,
            title = "오늘 많이 쓴 앱",
            initialLimit = 5,
            allowExpand = true,
        )

        Spacer(modifier = Modifier.height(104.dp))
    }
}

// =========================================================================
// 04. 설정 탭 (화면 및 집중 보조 · 권한 및 보호 · 앱 정보 및 계정)
// =========================================================================
@Composable
fun ProtectionSettingsTab(
    state: MainUiState,
    viewModel: MainViewModel,
) {
    val palette = LocalDeepOffPalette.current
    val context = LocalContext.current
    val fullScreenGrayscale by viewModel.fullScreenGrayscaleEnabled.collectAsState()
    val userEnableDumbPhone by viewModel.userEnableDumbPhone.collectAsState()
    val darkThemeEnabled by viewModel.darkThemeEnabled.collectAsState()
    val currentUser by viewModel.currentUser.collectAsState()
    val myFriendCode by viewModel.myFriendCode.collectAsState()
    val myPhotoBase64 by viewModel.myPhotoBase64.collectAsState()
    val myCharacterId by viewModel.myCharacterId.collectAsState()
    val myUsername by viewModel.myUsername.collectAsState()
    val profileStatusMessage by viewModel.profileStatusMessage.collectAsState()

    var showDumbPhoneWarningDialog by remember { mutableStateOf(false) }
    var showGrayscaleConfigDialog by remember { mutableStateOf(false) }
    var showLowStimulusAppPicker by remember { mutableStateOf(false) }
    var showSignOutDialog by remember { mutableStateOf(false) }
    var showEditProfileDialog by remember { mutableStateOf(false) }
    var showChangePasswordDialog by remember { mutableStateOf(false) }
    var photoActionMessage by remember { mutableStateOf<String?>(null) }
    var showPermissionsPage by rememberSaveable { mutableStateOf(false) }
    var grayscaleScopeAppsOnly by rememberSaveable {
        mutableStateOf(!fullScreenGrayscale && state.settings.snsLowStimulusEnabled)
    }
    val grayscaleActive = fullScreenGrayscale || state.settings.snsLowStimulusEnabled

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
    ) { uri ->
        if (uri != null) {
            val bytes = runCatching {
                context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
            }.getOrNull()?.takeIf { it.isNotEmpty() }
            val onPhotoResult: (Boolean, String) -> Unit = { _, msg ->
                photoActionMessage = msg.takeIf { it.isNotBlank() }
                if (msg.isNotBlank()) {
                    Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                }
            }
            if (bytes != null) {
                viewModel.updateProfilePhotoBytes(bytes, onPhotoResult)
            } else {
                viewModel.updateProfilePhoto(uri, onPhotoResult)
            }
        }
    }

    BackHandler(enabled = showPermissionsPage) {
        showPermissionsPage = false
    }

    var shizukuRefreshKey by remember { mutableIntStateOf(0) }
    val shizukuStatus = remember(state.permissions, shizukuRefreshKey) {
        ShizukuGrayscaleController.getConnectionStatus(context)
    }
    val missingPermCount = listOf(
        state.permissions.overlay,
        state.permissions.usageStats,
        state.permissions.accessibility,
        state.permissions.deviceAdmin,
    ).count { !it }

    androidx.compose.animation.AnimatedContent(
        targetState = showPermissionsPage,
        transitionSpec = {
            (fadeIn(tween(180))) togetherWith (fadeOut(tween(140)))
        },
        label = "settings_permissions_subpage",
    ) { inPermissionsPage ->
        if (inPermissionsPage) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .background(palette.canvas)
                    .statusBarsPadding()
                    .padding(horizontal = 20.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Spacer(modifier = Modifier.height(4.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { showPermissionsPage = false }
                        .padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = "뒤로",
                        tint = palette.textPrimary,
                        modifier = Modifier.size(22.dp),
                    )
                    Text(
                        text = "권한 및 보호",
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold,
                        color = palette.textPrimary,
                        letterSpacing = (-0.3).sp,
                    )
                }

                ObsidianCard {
                    PermissionStatusRow(
                        title = "다른 앱 위에 표시",
                        granted = state.permissions.overlay,
                        onClick = {
                            runCatching {
                                context.startActivity(
                                    Intent(
                                        Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                                        Uri.parse("package:${context.packageName}"),
                                    ),
                                )
                            }
                        },
                    )
                    HorizontalDivider(thickness = 0.5.dp, color = palette.divider)
                    PermissionStatusRow(
                        title = "사용 정보 접근",
                        granted = state.permissions.usageStats,
                        onClick = {
                            runCatching { context.startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)) }
                        },
                    )
                    HorizontalDivider(thickness = 0.5.dp, color = palette.divider)
                    PermissionStatusRow(
                        title = "접근성 서비스",
                        granted = state.permissions.accessibility,
                        onClick = {
                            runCatching { context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }
                        },
                    )
                    HorizontalDivider(thickness = 0.5.dp, color = palette.divider)
                    PermissionStatusRow(
                        title = "기기 관리자 (삭제 방지)",
                        granted = state.permissions.deviceAdmin,
                        onClick = {
                            runCatching {
                                val intent = Intent(DevicePolicyManager.ACTION_ADD_DEVICE_ADMIN).apply {
                                    putExtra(
                                        DevicePolicyManager.EXTRA_DEVICE_ADMIN,
                                        ComponentName(context, AdminReceiver::class.java),
                                    )
                                    putExtra(
                                        DevicePolicyManager.EXTRA_ADD_EXPLANATION,
                                        "잠금 중 앱 강제 삭제를 방지하기 위해 기기 관리자 권한이 필요합니다.",
                                    )
                                }
                                context.startActivity(intent)
                            }
                        },
                    )
                    HorizontalDivider(thickness = 0.5.dp, color = palette.divider)
                    val shizukuReady = shizukuStatus == ShizukuConnectionStatus.SHIZUKU_READY ||
                        shizukuStatus == ShizukuConnectionStatus.PERMANENT_READY
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(enabled = !shizukuReady) {
                                when (shizukuStatus) {
                                    ShizukuConnectionStatus.NEED_PERMISSION -> {
                                        ShizukuGrayscaleController.requestShizukuPermission { granted ->
                                            android.os.Handler(android.os.Looper.getMainLooper()).post {
                                                shizukuRefreshKey += 1
                                                if (granted) {
                                                    Toast.makeText(context, "Shizuku 권한이 허용되었습니다.", Toast.LENGTH_SHORT).show()
                                                }
                                            }
                                        }
                                    }
                                    ShizukuConnectionStatus.NEED_START,
                                    ShizukuConnectionStatus.NOT_INSTALLED,
                                    -> {
                                        ShizukuGrayscaleController.openShizukuOrInstall(context)
                                    }
                                    else -> Unit
                                }
                            }
                            .padding(horizontal = 16.dp, vertical = 13.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Shizuku 연동 상태", color = palette.textPrimary, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                            val shizukuHint = when (shizukuStatus) {
                                ShizukuConnectionStatus.PERMANENT_READY,
                                ShizukuConnectionStatus.SHIZUKU_READY,
                                -> "연동이 완료되었습니다"
                                ShizukuConnectionStatus.NEED_PERMISSION -> "탭하여 Shizuku 권한 요청"
                                ShizukuConnectionStatus.NEED_START -> "탭하여 Shizuku 앱 실행"
                                ShizukuConnectionStatus.NOT_INSTALLED -> "탭하여 Shizuku 설치"
                            }
                            Text(
                                text = shizukuHint,
                                color = palette.textSecondary,
                                fontSize = 11.5.sp,
                            )
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Text(
                                text = when (shizukuStatus) {
                                    ShizukuConnectionStatus.PERMANENT_READY,
                                    ShizukuConnectionStatus.SHIZUKU_READY,
                                    -> "연동됨"
                                    ShizukuConnectionStatus.NEED_PERMISSION -> "권한 필요"
                                    ShizukuConnectionStatus.NEED_START -> "실행 필요"
                                    ShizukuConnectionStatus.NOT_INSTALLED -> "미설치"
                                },
                                color = if (shizukuReady) palette.live else palette.danger,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(if (shizukuReady) palette.liveSoft else palette.dangerSoft)
                                    .padding(horizontal = 8.dp, vertical = 3.dp),
                            )
                            if (!shizukuReady) {
                                Icon(
                                    imageVector = Icons.Rounded.ChevronRight,
                                    contentDescription = null,
                                    tint = palette.textTertiary,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        }
                    }
                    HorizontalDivider(thickness = 0.5.dp, color = palette.divider)
                    val isStrictLockProtected = state.settings.shizukuStrictLockEnabled && state.activeTimer != null
                    SettingsToggleRow(
                        icon = Icons.Rounded.Security,
                        title = "Shizuku 완전 잠금화",
                        subtitle = if (isStrictLockProtected) {
                            "잠금 진행 중에는 해제할 수 없습니다"
                        } else {
                            "잠금 중 접근성 자동 복구 · 시간 조작 차단 · 차단 앱 강제 종료"
                        },
                        checked = state.settings.shizukuStrictLockEnabled,
                        enabled = !isStrictLockProtected,
                        onCheckedChange = { viewModel.setShizukuStrictLockEnabled(it) },
                    )
                }
                Spacer(modifier = Modifier.height(116.dp))
            }
        } else {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .background(palette.canvas)
                    .statusBarsPadding()
                    .padding(horizontal = 20.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "설정",
                    fontSize = 22.sp,
                    fontWeight = FontWeight.Bold,
                    color = palette.textPrimary,
                    letterSpacing = (-0.4).sp,
                )

                // ── Group 0: 계정 및 프로필 ──
                SettingsSectionHeader("계정")
                ObsidianCard {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        val fallbackDisplayName = myUsername.ifBlank { currentUser?.displayName ?: "U" }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            ProfileAvatar(
                                photoBase64 = myPhotoBase64,
                                fallbackName = fallbackDisplayName,
                                size = 48.dp,
                                characterId = myCharacterId,
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = myUsername.ifBlank { currentUser?.displayName ?: "로그인되지 않음" },
                                    color = palette.textPrimary,
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = buildString {
                                        append(currentUser?.email?.ifBlank { "계정 연결됨" } ?: "로그인이 필요합니다")
                                        if (myFriendCode.isNotBlank()) append(" · ID $myFriendCode")
                                    },
                                    color = palette.textSecondary,
                                    fontSize = 12.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }

                        if (currentUser != null) {
                            CharacterPicker(
                                selectedId = myCharacterId,
                                onSelect = { id ->
                                    viewModel.updateCharacter(id) { ok, msg ->
                                        if (!ok) Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                                    }
                                },
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(palette.accentSoft)
                                        .border(
                                            width = 0.75.dp,
                                            color = palette.accent.copy(alpha = 0.45f),
                                            shape = RoundedCornerShape(10.dp),
                                        )
                                        .clickable {
                                            photoPickerLauncher.launch(
                                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
                                            )
                                        }
                                        .padding(horizontal = 14.dp, vertical = 8.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(
                                        text = "사진 변경",
                                        color = palette.accent,
                                        fontSize = 12.5.sp,
                                        fontWeight = FontWeight.Bold,
                                    )
                                }
                                if (myPhotoBase64.isNotBlank()) {
                                    TextButton(
                                        onClick = {
                                            viewModel.removeProfilePhoto { _, msg ->
                                                photoActionMessage = msg.takeIf { it.isNotBlank() }
                                                if (msg.isNotBlank()) {
                                                    Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                                                }
                                            }
                                        },
                                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                    ) {
                                        Text(
                                            text = "초기화",
                                            color = palette.textSecondary,
                                            fontSize = 12.5.sp,
                                            fontWeight = FontWeight.Medium,
                                        )
                                    }
                                }
                            }
                        }

                        val statusText = profileStatusMessage?.takeIf { it.isNotBlank() }
                            ?: photoActionMessage?.takeIf { it.isNotBlank() }
                        if (statusText != null) {
                            Text(
                                text = statusText,
                                color = palette.accent,
                                fontSize = 12.sp,
                            )
                        }
                    }

                    if (currentUser != null) {
                        HorizontalDivider(thickness = 0.5.dp, color = palette.divider)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { showEditProfileDialog = true }
                                .padding(horizontal = 16.dp, vertical = 14.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Person,
                                    contentDescription = null,
                                    tint = palette.textSecondary,
                                    modifier = Modifier.size(20.dp),
                                )
                                Text(
                                    text = "내 아이디 수정",
                                    color = palette.textPrimary,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.SemiBold,
                                )
                            }
                            Icon(
                                imageVector = Icons.Rounded.ChevronRight,
                                contentDescription = null,
                                tint = palette.textTertiary,
                                modifier = Modifier.size(18.dp),
                            )
                        }

                        HorizontalDivider(thickness = 0.5.dp, color = palette.divider)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { showChangePasswordDialog = true }
                                .padding(horizontal = 16.dp, vertical = 14.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Lock,
                                    contentDescription = null,
                                    tint = palette.textSecondary,
                                    modifier = Modifier.size(20.dp),
                                )
                                Text(
                                    text = "비밀번호 변경",
                                    color = palette.textPrimary,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.SemiBold,
                                )
                            }
                            Icon(
                                imageVector = Icons.Rounded.ChevronRight,
                                contentDescription = null,
                                tint = palette.textTertiary,
                                modifier = Modifier.size(18.dp),
                            )
                        }

                        HorizontalDivider(thickness = 0.5.dp, color = palette.divider)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { showSignOutDialog = true }
                                .padding(horizontal = 16.dp, vertical = 14.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Logout,
                                    contentDescription = null,
                                    tint = palette.danger,
                                    modifier = Modifier.size(20.dp),
                                )
                                Text(
                                    text = "로그아웃",
                                    color = palette.danger,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.SemiBold,
                                )
                            }
                            Icon(
                                imageVector = Icons.Rounded.ChevronRight,
                                contentDescription = null,
                                tint = palette.textTertiary,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                }

                // ── Group 1: 화면 및 집중 보조 ──
                SettingsSectionHeader("화면 및 집중 보조")
                ObsidianCard {
                    SettingsToggleRow(
                        icon = Icons.Rounded.Palette,
                        title = "흑백 모드",
                        subtitle = "",
                        checked = grayscaleActive,
                        onClick = { showGrayscaleConfigDialog = true },
                        onCheckedChange = { enable ->
                            if (enable) {
                                if (grayscaleScopeAppsOnly) {
                                    viewModel.setFullScreenGrayscaleEnabled(false)
                                    viewModel.setSnsLowStimulusEnabled(true)
                                } else {
                                    viewModel.setSnsLowStimulusEnabled(false)
                                    viewModel.setFullScreenGrayscaleEnabled(true)
                                }
                            } else {
                                viewModel.setFullScreenGrayscaleEnabled(false)
                                viewModel.setSnsLowStimulusEnabled(false)
                            }
                        },
                    )
                    HorizontalDivider(thickness = 0.5.dp, color = palette.divider)

                    SettingsToggleRow(
                        icon = Icons.Rounded.DarkMode,
                        title = "다크 테마",
                        subtitle = if (darkThemeEnabled) "Tactile Obsidian 다크 모드 사용 중" else "Warm Paper 라이트 모드 사용 중",
                        checked = darkThemeEnabled,
                        onCheckedChange = { viewModel.setDarkThemeEnabled(it) },
                    )
                    HorizontalDivider(thickness = 0.5.dp, color = palette.divider)

                    // 추가 기능 관리 (바보폰 모드 - 기본 OFF)
                    SettingsToggleRow(
                        icon = Icons.Rounded.PhoneAndroid,
                        title = "추가 기능: 바보폰 모드",
                        subtitle = "단순 텍스트 홈 런처 기능 (기본 꺼짐)",
                        checked = userEnableDumbPhone,
                        onCheckedChange = { wantEnable ->
                            if (wantEnable) {
                                showDumbPhoneWarningDialog = true
                            } else {
                                viewModel.setUserEnableDumbPhone(false)
                            }
                        },
                    )
                    HorizontalDivider(thickness = 0.5.dp, color = palette.divider)

                    SettingsToggleRow(
                        icon = Icons.Rounded.Warning,
                        title = "위험 모드 (최대 7일 잠금)",
                        subtitle = "24시간 초과 장기 잠금을 허용합니다",
                        checked = state.settings.dangerModeEnabled,
                        enabled = !state.settings.dangerModeEnabled || state.activeTimer == null,
                        onCheckedChange = { viewModel.setDangerModeEnabled(it) },
                    )
                }

                // ── Group 2: 권한 및 보호 (단일 진입 행 -> 전용 서브 페이지) ──
                ObsidianCard {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { showPermissionsPage = true }
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Security,
                                contentDescription = null,
                                tint = palette.textSecondary,
                                modifier = Modifier.size(20.dp),
                            )
                            Text(
                                text = "권한 및 보호",
                                color = palette.textPrimary,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Text(
                                text = if (missingPermCount == 0) "모두 허용됨" else "${missingPermCount}개 필요",
                                color = if (missingPermCount == 0) palette.live else palette.accent,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                            )
                            Icon(
                                imageVector = Icons.Rounded.ChevronRight,
                                contentDescription = null,
                                tint = palette.textTertiary,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                }

        // ── Group 3: 앱 정보 ──
        SettingsSectionHeader("앱 정보")
        ObsidianCard {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.SystemUpdate,
                        contentDescription = null,
                        tint = palette.textSecondary,
                        modifier = Modifier.size(20.dp),
                    )
                    Text(
                        text = "소프트웨어 버전",
                        color = palette.textPrimary,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
                Text(
                    text = "v${BuildConfig.VERSION_NAME}",
                    style = TabularTextStyle,
                    color = palette.textTertiary,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                )
            }
        }

        Spacer(modifier = Modifier.height(116.dp))
            }
        }
    }

    if (showEditProfileDialog && currentUser != null) {
        var idInput by remember(currentUser, myFriendCode) {
            mutableStateOf(myFriendCode.ifBlank { currentUser?.displayName.orEmpty() })
        }
        AlertDialog(
            onDismissRequest = { showEditProfileDialog = false },
            containerColor = palette.surface,
            title = {
                Text(
                    text = "내 아이디 수정",
                    color = palette.textPrimary,
                    fontWeight = FontWeight.Bold,
                    fontSize = 17.sp,
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        text = "리더보드 닉네임과 친구 추가 아이디로 함께 사용됩니다.",
                        color = palette.textSecondary,
                        fontSize = 12.5.sp,
                        lineHeight = 18.sp,
                    )
                    OutlinedTextField(
                        value = idInput,
                        onValueChange = { idInput = it.take(24) },
                        label = { Text("내 아이디", fontSize = 12.sp) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { showEditProfileDialog = false }) {
                    Text("취소", color = palette.textSecondary)
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val trimmed = idInput.trim()
                        viewModel.clearProfileStatusMessage()
                        viewModel.updateUserProfile(trimmed, trimmed)
                        showEditProfileDialog = false
                    },
                    enabled = idInput.isNotBlank(),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = palette.accent,
                        contentColor = palette.onAccent,
                    ),
                ) {
                    Text("저장", fontWeight = FontWeight.Bold)
                }
            },
        )
    }

    if (showDumbPhoneWarningDialog) {
        AlertDialog(
            onDismissRequest = { showDumbPhoneWarningDialog = false },
            containerColor = palette.surface,
            title = {
                Text(
                    text = "바보폰 모드 활성화 주의",
                    color = palette.textPrimary,
                    fontWeight = FontWeight.Bold,
                    fontSize = 17.sp,
                )
            },
            text = {
                Text(
                    text = "삼성 One UI 기기에서 바보폰 홈 런처 컴포넌트를 활성화하면 기본 홈 화면의 커스텀 위젯이나 배경화면 배치가 초기화될 수 있습니다.\n정말 바보폰 모드를 활성화할까요?",
                    color = palette.textSecondary,
                    fontSize = 13.5.sp,
                    lineHeight = 20.sp,
                )
            },
            dismissButton = {
                TextButton(onClick = { showDumbPhoneWarningDialog = false }) {
                    Text("취소", color = palette.textSecondary)
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        showDumbPhoneWarningDialog = false
                        viewModel.setUserEnableDumbPhone(true)
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = palette.accent,
                        contentColor = palette.onAccent,
                    ),
                ) {
                    Text("활성화", fontWeight = FontWeight.Bold)
                }
            },
        )
    }

    if (showGrayscaleConfigDialog) {
        AlertDialog(
            onDismissRequest = { showGrayscaleConfigDialog = false },
            containerColor = palette.surface,
            title = {
                Text(
                    text = "흑백 모드 설정",
                    color = palette.textPrimary,
                    fontWeight = FontWeight.Bold,
                    fontSize = 17.sp,
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        listOf(false to "전체 화면", true to "특정 앱만").forEach { (appsOnly, label) ->
                            val selected = grayscaleScopeAppsOnly == appsOnly
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(if (selected) palette.accent else palette.surfaceElevated)
                                    .clickable {
                                        grayscaleScopeAppsOnly = appsOnly
                                        if (grayscaleActive) {
                                            if (appsOnly) {
                                                viewModel.setFullScreenGrayscaleEnabled(false)
                                                viewModel.setSnsLowStimulusEnabled(true)
                                            } else {
                                                viewModel.setSnsLowStimulusEnabled(false)
                                                viewModel.setFullScreenGrayscaleEnabled(true)
                                            }
                                        }
                                    }
                                    .padding(vertical = 10.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = label,
                                    color = if (selected) palette.onAccent else palette.textPrimary,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold,
                                )
                            }
                        }
                    }

                    if (grayscaleScopeAppsOnly) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(palette.surfaceElevated)
                                .clickable {
                                    showGrayscaleConfigDialog = false
                                    showLowStimulusAppPicker = true
                                }
                                .padding(horizontal = 14.dp, vertical = 11.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = "적용 앱 선택 (${state.settings.snsLowStimulusApps.size}개)",
                                    color = palette.textPrimary,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold,
                                )
                                Icon(
                                    imageVector = Icons.Rounded.ChevronRight,
                                    contentDescription = null,
                                    tint = palette.textTertiary,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showGrayscaleConfigDialog = false }) {
                    Text("닫기", color = palette.accent, fontWeight = FontWeight.Bold)
                }
            },
        )
    }

    if (showLowStimulusAppPicker) {
        AppIconGridPickerDialog(
            title = "흑백 모드 적용 앱 선택",
            apps = state.installedApps,
            selected = state.settings.snsLowStimulusApps,
            onToggle = { pkg ->
                val current = state.settings.snsLowStimulusApps
                viewModel.setSnsLowStimulusApps(if (pkg in current) current - pkg else current + pkg)
            },
            onDismiss = { showLowStimulusAppPicker = false },
        )
    }

    if (showChangePasswordDialog && currentUser != null) {
        var currentPw by remember { mutableStateOf("") }
        var newPw by remember { mutableStateOf("") }
        var confirmPw by remember { mutableStateOf("") }
        var errorMsg by remember { mutableStateOf<String?>(null) }
        var isSubmitting by remember { mutableStateOf(false) }

        AlertDialog(
            onDismissRequest = { if (!isSubmitting) showChangePasswordDialog = false },
            modifier = Modifier
                .statusBarsPadding()
                .navigationBarsPadding()
                .imePadding(),
            containerColor = palette.surface,
            title = {
                Text(
                    text = "비밀번호 변경",
                    color = palette.textPrimary,
                    fontWeight = FontWeight.Bold,
                    fontSize = 17.sp,
                )
            },
            text = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    OutlinedTextField(
                        value = currentPw,
                        onValueChange = {
                            currentPw = it
                            errorMsg = null
                        },
                        label = { Text("현재 비밀번호", fontSize = 12.sp) },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = palette.accent,
                            unfocusedBorderColor = palette.divider,
                            focusedTextColor = palette.textPrimary,
                            unfocusedTextColor = palette.textPrimary,
                        ),
                    )
                    OutlinedTextField(
                        value = newPw,
                        onValueChange = {
                            newPw = it
                            errorMsg = null
                        },
                        label = { Text("새 비밀번호 (6자 이상)", fontSize = 12.sp) },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = palette.accent,
                            unfocusedBorderColor = palette.divider,
                            focusedTextColor = palette.textPrimary,
                            unfocusedTextColor = palette.textPrimary,
                        ),
                    )
                    OutlinedTextField(
                        value = confirmPw,
                        onValueChange = {
                            confirmPw = it
                            errorMsg = null
                        },
                        label = { Text("새 비밀번호 확인", fontSize = 12.sp) },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = palette.accent,
                            unfocusedBorderColor = palette.divider,
                            focusedTextColor = palette.textPrimary,
                            unfocusedTextColor = palette.textPrimary,
                        ),
                    )
                    if (!errorMsg.isNullOrBlank()) {
                        Text(
                            text = errorMsg.orEmpty(),
                            color = palette.danger,
                            fontSize = 12.sp,
                        )
                    }
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showChangePasswordDialog = false },
                    enabled = !isSubmitting,
                ) {
                    Text("취소", color = palette.textSecondary)
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        when {
                            currentPw.isBlank() || newPw.isBlank() || confirmPw.isBlank() -> {
                                errorMsg = "모든 비밀번호 항목을 입력해 주세요."
                            }
                            newPw.length < 6 -> {
                                errorMsg = "새 비밀번호는 6자 이상이어야 합니다."
                            }
                            newPw != confirmPw -> {
                                errorMsg = "새 비밀번호와 확인 비밀번호가 일치하지 않습니다."
                            }
                            else -> {
                                isSubmitting = true
                                errorMsg = null
                                viewModel.changePassword(currentPw, newPw) { ok, msg ->
                                    isSubmitting = false
                                    if (ok) {
                                        Toast.makeText(
                                            context,
                                            msg.ifBlank { "비밀번호가 변경되었습니다." },
                                            Toast.LENGTH_SHORT,
                                        ).show()
                                        showChangePasswordDialog = false
                                    } else {
                                        errorMsg = msg.ifBlank { "비밀번호 변경에 실패했습니다." }
                                    }
                                }
                            }
                        }
                    },
                    enabled = !isSubmitting,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = palette.accent,
                        contentColor = palette.onAccent,
                    ),
                ) {
                    if (isSubmitting) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp,
                            color = palette.onAccent,
                        )
                    } else {
                        Text("변경", fontWeight = FontWeight.Bold)
                    }
                }
            },
        )
    }

    if (showSignOutDialog) {
        AlertDialog(
            onDismissRequest = { showSignOutDialog = false },
            containerColor = palette.surface,
            title = {
                Text("로그아웃", color = palette.textPrimary, fontWeight = FontWeight.Bold)
            },
            text = {
                Text(
                    text = "현재 계정에서 로그아웃할까요? 다시 이용하려면 로그인 화면에서 로그인해야 합니다.",
                    color = palette.textSecondary,
                    fontSize = 13.5.sp,
                )
            },
            dismissButton = {
                TextButton(onClick = { showSignOutDialog = false }) {
                    Text("취소", color = palette.textSecondary)
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        showSignOutDialog = false
                        viewModel.signOut()
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = palette.danger,
                        contentColor = Color.White,
                    ),
                ) {
                    Text("로그아웃", fontWeight = FontWeight.Bold)
                }
            },
        )
    }
}

@Composable
private fun SettingsSectionHeader(title: String) {
    val palette = LocalDeepOffPalette.current
    Text(
        text = title,
        color = palette.textSecondary,
        fontSize = 12.5.sp,
        fontWeight = FontWeight.SemiBold,
        modifier = Modifier.padding(start = 4.dp, top = 2.dp),
    )
}

@Composable
private fun SettingsToggleRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    checked: Boolean,
    enabled: Boolean = true,
    onClick: (() -> Unit)? = null,
    onCheckedChange: (Boolean) -> Unit,
) {
    val palette = LocalDeepOffPalette.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(horizontal = 16.dp, vertical = 13.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            modifier = Modifier.weight(1f),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = palette.textSecondary,
                modifier = Modifier.size(20.dp),
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(title, color = palette.textPrimary, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                if (subtitle.isNotBlank()) {
                    Text(subtitle, color = palette.textSecondary, fontSize = 11.5.sp, lineHeight = 16.sp)
                }
            }
        }
        Spacer(modifier = Modifier.width(8.dp))
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            enabled = enabled,
            colors = deepOffSwitchColors(),
        )
    }
}

@Composable
private fun PermissionStatusRow(
    title: String,
    granted: Boolean,
    onClick: () -> Unit,
) {
    val palette = LocalDeepOffPalette.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 13.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(title, color = palette.textPrimary, fontSize = 14.sp, fontWeight = FontWeight.Medium)
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(
                text = if (granted) "허용됨" else "설정 필요",
                color = if (granted) palette.live else palette.danger,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(if (granted) palette.liveSoft else palette.dangerSoft)
                    .padding(horizontal = 8.dp, vertical = 3.dp),
            )
            Icon(
                imageVector = Icons.Rounded.ChevronRight,
                contentDescription = null,
                tint = palette.textTertiary,
                modifier = Modifier.size(18.dp),
            )
        }
    }
}

// =========================================================================
// 05. 바보폰 홈 화면
// =========================================================================
@Composable
fun DumbPhoneHomeScreen(
    state: MainUiState,
    onExitDumbPhone: () -> Unit,
) {
    BackHandler(enabled = true) {}

    val palette = LocalDeepOffPalette.current
    val context = LocalContext.current
    var remainingMs by remember(
        state.settings.dumbPhoneEndAtMillis,
        state.settings.dumbPhoneStartWallMs,
        state.settings.dumbPhoneStartElapsedMs,
        state.settings.dumbPhoneDurationMs,
    ) {
        mutableLongStateOf(state.settings.dumbPhoneRemainingMillis())
    }
    var nowTime by remember { mutableStateOf(LocalTime.now().format(DateTimeFormatter.ofPattern("HH:mm"))) }

    LaunchedEffect(
        state.settings.dumbPhoneEndAtMillis,
        state.settings.dumbPhoneStartWallMs,
        state.settings.dumbPhoneStartElapsedMs,
        state.settings.dumbPhoneDurationMs,
    ) {
        while (true) {
            nowTime = LocalTime.now().format(DateTimeFormatter.ofPattern("HH:mm"))
            if (state.settings.dumbPhoneEndAtMillis > 0L) {
                val left = state.settings.dumbPhoneRemainingMillis()
                remainingMs = left
                if (left <= 0L) {
                    onExitDumbPhone()
                    break
                }
            }
            delay(1000L)
        }
    }

    val allowedApps = state.installedApps.filter { it.packageName in state.settings.allowedApps }
    val remSec = (remainingMs / 1000L).coerceAtLeast(0L)
    val remFormatted = String.format(Locale.US, "%02d:%02d:%02d", remSec / 3600, (remSec % 3600) / 60, remSec % 60)
    val startQuoteIdx = remember { kotlin.random.Random.nextInt(DEEPOFF_QUOTES.size) }
    val quoteStep = ((System.currentTimeMillis() / 45_000L) % DEEPOFF_QUOTES.size).toInt()
    val dumbQuote = remember(startQuoteIdx, quoteStep) {
        DEEPOFF_QUOTES[(startQuoteIdx + quoteStep) % DEEPOFF_QUOTES.size]
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.canvas)
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(28.dp),
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        Column {
            Spacer(modifier = Modifier.height(24.dp))
            Text(
                text = nowTime,
                style = TabularTextStyle,
                fontSize = 62.sp,
                fontWeight = FontWeight.ExtraLight,
                color = palette.textPrimary,
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = if (state.settings.dumbPhoneEndAtMillis > 0L) "바보폰 유지 중 · $remFormatted 남음" else "바보폰 모드",
                style = TabularTextStyle,
                color = palette.accent,
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium,
            )
            Spacer(modifier = Modifier.height(14.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(68.dp),
                contentAlignment = Alignment.CenterStart,
            ) {
                Crossfade(
                    targetState = dumbQuote,
                    animationSpec = tween(800),
                    label = "dumb_quote",
                ) { q ->
                    Text(
                        text = q.text,
                        color = palette.textSecondary,
                        fontSize = 14.sp,
                        lineHeight = 21.sp,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }

        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .padding(vertical = 20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            items(allowedApps, key = { it.packageName }) { app ->
                val icon = rememberAppIcon(app.packageName)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            context.packageManager.getLaunchIntentForPackage(app.packageName)?.let {
                                context.startActivity(it)
                            }
                        }
                        .padding(vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    if (icon != null) {
                        Image(
                            bitmap = icon,
                            contentDescription = app.name,
                            modifier = Modifier
                                .size(34.dp)
                                .clip(RoundedCornerShape(8.dp)),
                        )
                    }
                    Text(
                        text = app.name,
                        fontSize = 20.sp,
                        color = palette.textPrimary,
                        fontWeight = FontWeight.Light,
                    )
                }
            }
        }
    }
}

/**
 * 제한 앱 아이콘 3개 슬롯: 4개 이상이면 60fps 연속 루프로 흐르며
 * 중앙에서 부드럽게 커지고 위로 살짝 떠오르며 양쪽 가장자리에서 작아져 사라지는 파도 순환 효과!
 */
@Composable
private fun WaveLoopAppIcons(apps: List<pony.tothemoon.core.database.PromiseAppEntity>) {
    if (apps.isEmpty()) return
    if (apps.size <= 3) {
        Row(horizontalArrangement = Arrangement.spacedBy((-8).dp)) {
            apps.forEach { app ->
                val appIcon = rememberAppIcon(app.packageName)
                if (appIcon != null) {
                    Image(
                        bitmap = appIcon,
                        contentDescription = app.name,
                        modifier = Modifier
                            .size(38.dp)
                            .clip(RoundedCornerShape(10.dp)),
                    )
                }
            }
        }
        return
    }

    val count = apps.size
    val infiniteTransition = androidx.compose.animation.core.rememberInfiniteTransition(label = "wave_icon_loop")
    val scrollPos by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = count.toFloat(),
        animationSpec = androidx.compose.animation.core.infiniteRepeatable(
            animation = androidx.compose.animation.core.tween(
                durationMillis = count * 1500,
                easing = androidx.compose.animation.core.LinearEasing,
            ),
            repeatMode = androidx.compose.animation.core.RepeatMode.Restart,
        ),
        label = "wave_scroll_pos",
    )

    val stepPx = with(androidx.compose.ui.platform.LocalDensity.current) { 30.dp.toPx() }
    val waveLiftPx = with(androidx.compose.ui.platform.LocalDensity.current) { 4.5.dp.toPx() }

    Box(
        modifier = Modifier
            .width(98.dp)
            .height(46.dp),
        contentAlignment = Alignment.CenterStart,
    ) {
        apps.forEachIndexed { idx, app ->
            val appIcon = rememberAppIcon(app.packageName) ?: return@forEachIndexed
            var rel = (idx.toFloat() - scrollPos) % count.toFloat()
            if (rel < 0f) rel += count.toFloat()
            if (rel > count.toFloat() - 1.2f) rel -= count.toFloat()

            if (rel in -0.75f..2.75f) {
                val distFromCenter = kotlin.math.abs(rel - 1.0f)
                val centerFactor = (1f - (distFromCenter / 1.65f)).coerceIn(0f, 1f)
                val scale = 0.56f + 0.44f * centerFactor
                val alpha = (centerFactor * 1.45f).coerceIn(0f, 1f)
                val yOffset = -(kotlin.math.sin(centerFactor * kotlin.math.PI).toFloat() * waveLiftPx)
                val xOffset = rel * stepPx

                Image(
                    bitmap = appIcon,
                    contentDescription = app.name,
                    modifier = Modifier
                        .size(36.dp)
                        .graphicsLayer {
                            translationX = xOffset
                            translationY = yOffset
                            scaleX = scale
                            scaleY = scale
                            this.alpha = alpha
                        }
                        .clip(RoundedCornerShape(10.dp)),
                )
            }
        }
    }
}
