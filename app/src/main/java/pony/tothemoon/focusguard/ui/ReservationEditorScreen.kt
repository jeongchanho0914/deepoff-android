package pony.tothemoon.focusguard.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import pony.tothemoon.core.database.ReservedLockEntity
import pony.tothemoon.core.model.AppInfo
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Locale

private val reservationJson = Json { ignoreUnknownKeys = true }

internal fun parseReservedBlockedApps(blackAppsJson: String): List<AppInfo> {
    if (blackAppsJson.isBlank() || blackAppsJson == "[]") return emptyList()
    return runCatching {
        reservationJson.decodeFromString(ListSerializer(AppInfo.serializer()), blackAppsJson)
    }.getOrDefault(emptyList())
}

@Composable
fun ReservationEditorScreen(
    editingLock: ReservedLockEntity? = null,
    initialDate: LocalDate = LocalDate.now(),
    installedApps: List<AppInfo>,
    userEnableDumbPhone: Boolean = false,
    isEditLocked: Boolean = false,
    onDismiss: () -> Unit,
    onSave: (
        label: String,
        startHour: Int,
        startMinute: Int,
        endHour: Int,
        endMinute: Int,
        repeatType: String,
        daysOfWeek: Set<Int>,
        specificDates: Set<LocalDate>,
        repeatStartDate: String?,
        repeatEndDate: String?,
        blockedPackages: Set<String>,
        isDumbPhone: Boolean,
    ) -> Unit,
    onDelete: ((ReservedLockEntity) -> Unit)? = null,
) {
    val palette = LocalDeepOffPalette.current
    val isEditing = editingLock != null

    val initialBlockedApps = remember(editingLock) {
        editingLock?.let { parseReservedBlockedApps(it.blackApps) }.orEmpty()
    }
    val initialBlockedPackages = remember(initialBlockedApps) {
        initialBlockedApps.map { it.packageName }.toSet()
    }
    val showDumbPhoneOption = userEnableDumbPhone || editingLock?.isDumbPhone == true

    // 0 = 폰 잠금, 1 = 앱 잠금, 2 = 바보폰 (옵션 활성 시)
    var lockTypeIdx by remember(editingLock) {
        mutableIntStateOf(
            when {
                editingLock?.isDumbPhone == true -> 2
                initialBlockedPackages.isNotEmpty() -> 1
                else -> 0
            },
        )
    }
    val isAppLock = lockTypeIdx == 1
    val isDumbPhone = lockTypeIdx == 2

    var label by remember(editingLock) {
        mutableStateOf(editingLock?.label.orEmpty())
    }
    var startHour by remember(editingLock) { mutableIntStateOf(editingLock?.startHour ?: 23) }
    var startMinute by remember(editingLock) { mutableIntStateOf(editingLock?.startMinute ?: 0) }
    var endHour by remember(editingLock) { mutableIntStateOf(editingLock?.endHour ?: 7) }
    var endMinute by remember(editingLock) { mutableIntStateOf(editingLock?.endMinute ?: 0) }

    // null = 휠 접힘, 0 = 시작 시간 편집, 1 = 종료 시간 편집
    var activeTimeEditor by remember(editingLock) { mutableStateOf<Int?>(if (isEditing) null else 0) }

    val weekdaysSet = remember { setOf(1, 2, 3, 4, 5) }
    val weekendSet = remember { setOf(6, 7) }
    val allDaysSet = remember { setOf(1, 2, 3, 4, 5, 6, 7) }

    var repeatType by remember(editingLock) {
        mutableStateOf(editingLock?.repeatType ?: "WEEKLY")
    }
    var selectedDays by remember(editingLock) {
        val parsed = editingLock?.daysOfWeek
            ?.split(",")
            ?.mapNotNull { it.trim().toIntOrNull() }
            ?.filter { it in 1..7 }
            ?.toSet()
            ?.takeIf { it.isNotEmpty() }
            ?: weekdaysSet
        mutableStateOf(parsed)
    }
    var specificDates by remember(editingLock, initialDate) {
        val parsed = editingLock?.specificDates
            ?.split(",")
            ?.mapNotNull { runCatching { LocalDate.parse(it.trim()) }.getOrNull() }
            ?.toSet()
            ?.takeIf { it.isNotEmpty() }
            ?: setOf(initialDate)
        mutableStateOf(parsed)
    }
    var pickerMonth by remember(initialDate) { mutableStateOf(YearMonth.from(initialDate)) }

    var startDate by remember(editingLock, initialDate) {
        val parsed = editingLock?.repeatStartDate?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
        mutableStateOf(parsed ?: initialDate)
    }
    var hasCustomPeriod by remember(editingLock) {
        mutableStateOf(editingLock?.repeatStartDate != null || editingLock?.repeatEndDate != null)
    }
    var hasEndDate by remember(editingLock) {
        mutableStateOf(editingLock?.repeatEndDate != null)
    }
    var endDate by remember(editingLock, initialDate) {
        val parsed = editingLock?.repeatEndDate?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
        mutableStateOf(parsed ?: initialDate.plusDays(14))
    }
    var dateTabIndex by remember { mutableIntStateOf(0) }

    var selectedBlockedApps by remember(editingLock) { mutableStateOf(initialBlockedPackages) }

    // 접히는 선택 항목
    var periodExpanded by remember(editingLock) { mutableStateOf(false) }
    var showAppPicker by remember { mutableStateOf(false) }
    var showDeleteConfirm by remember { mutableStateOf(false) }

    val dotDateFormatter = remember { DateTimeFormatter.ofPattern("yyyy.MM.dd") }
    val appByPkg = remember(installedApps, initialBlockedApps) {
        buildMap {
            initialBlockedApps.forEach { put(it.packageName, it) }
            installedApps.forEach { put(it.packageName, it) }
        }
    }

    val isSameStartEnd = startHour == endHour && startMinute == endMinute
    val durationMinutes = remember(startHour, startMinute, endHour, endMinute) {
        val s = startHour * 60 + startMinute
        val e = endHour * 60 + endMinute
        if (s == e) 0 else if (e > s) e - s else (24 * 60 - s) + e
    }
    val hasValidRepeat = if (repeatType == "SPECIFIC_DATES") specificDates.isNotEmpty() else selectedDays.isNotEmpty()
    val canSave = !isEditLocked &&
        !isSameStartEnd &&
        hasValidRepeat &&
        (!isAppLock || selectedBlockedApps.isNotEmpty())

    val switchColors = SwitchDefaults.colors(
        checkedThumbColor = palette.onAccent,
        checkedTrackColor = palette.accent,
        uncheckedThumbColor = palette.textSecondary,
        uncheckedTrackColor = palette.surfaceElevated,
        uncheckedBorderColor = Color.Transparent,
    )
    val textFieldColors = OutlinedTextFieldDefaults.colors(
        focusedBorderColor = palette.accent,
        unfocusedBorderColor = palette.divider,
        focusedTextColor = palette.textPrimary,
        unfocusedTextColor = palette.textPrimary,
        focusedLabelColor = palette.accent,
        unfocusedLabelColor = palette.textSecondary,
    )

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
        ),
    ) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = palette.canvas,
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                // 상단 바 (statusBarsPadding 적용)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(palette.canvas)
                        .statusBarsPadding()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        IconButton(onClick = onDismiss) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                contentDescription = "뒤로",
                                tint = palette.textPrimary,
                            )
                        }
                        Text(
                            text = if (isEditing) "예약 상세 / 수정" else "새 예약 추가",
                            color = palette.textPrimary,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = (-0.3).sp,
                        )
                    }
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .background(if (canSave) palette.accent else palette.surfaceElevated)
                            .clickable(enabled = canSave) {
                                onSave(
                                    label.trim(),
                                    startHour,
                                    startMinute,
                                    endHour,
                                    endMinute,
                                    repeatType,
                                    selectedDays,
                                    specificDates,
                                    if (repeatType == "SPECIFIC_DATES" || !hasCustomPeriod) null else startDate.format(DateTimeFormatter.ISO_LOCAL_DATE),
                                    if (repeatType == "SPECIFIC_DATES" || !hasCustomPeriod || !hasEndDate) null else endDate.format(DateTimeFormatter.ISO_LOCAL_DATE),
                                    if (isAppLock) selectedBlockedApps else emptySet(),
                                    isDumbPhone,
                                )
                            }
                            .padding(horizontal = 16.dp, vertical = 8.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = "저장",
                            color = if (canSave) palette.onAccent else palette.textTertiary,
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
                HorizontalDivider(thickness = 0.5.dp, color = palette.divider)

                // 메인 스크롤 본문 (navigationBarsPadding + imePadding 적용)
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .navigationBarsPadding()
                        .imePadding()
                        .padding(horizontal = 20.dp, vertical = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    // 기존 예약 편집 시 요약 헤더 & 보호 경고
                    if (editingLock != null) {
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(16.dp),
                            color = palette.surface,
                            border = BorderStroke(0.5.dp, palette.divider),
                        ) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        text = editingLock.label.ifBlank { "예약 규칙" },
                                        color = palette.textPrimary,
                                        fontSize = 15.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f),
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(999.dp))
                                            .background(if (editingLock.isEnabled) palette.liveSoft else palette.surfaceElevated)
                                            .padding(horizontal = 10.dp, vertical = 4.dp),
                                    ) {
                                        Text(
                                            text = if (editingLock.isEnabled) "활성" else "꺼짐",
                                            color = if (editingLock.isEnabled) palette.live else palette.textTertiary,
                                            fontSize = 11.5.sp,
                                            fontWeight = FontWeight.Bold,
                                        )
                                    }
                                }
                                val typeLabel = when {
                                    editingLock.isDumbPhone -> "바보폰 모드"
                                    initialBlockedPackages.isNotEmpty() -> "앱 잠금 (${initialBlockedPackages.size}개 앱)"
                                    else -> "폰 전체 잠금"
                                }
                                Text(
                                    text = "$typeLabel · ${String.format(Locale.US, "%02d:%02d ~ %02d:%02d", editingLock.startHour, editingLock.startMinute, editingLock.endHour, editingLock.endMinute)}",
                                    style = TabularTextStyle,
                                    color = palette.textSecondary,
                                    fontSize = 13.sp,
                                )
                                if (isEditLocked) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(palette.dangerSoft)
                                            .padding(horizontal = 12.dp, vertical = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Lock,
                                            contentDescription = null,
                                            tint = palette.danger,
                                            modifier = Modifier.size(16.dp),
                                        )
                                        Text(
                                            text = "잠금 시작이 임박해 현재 수정 및 삭제가 제한됩니다.",
                                            color = palette.danger,
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.SemiBold,
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // 0. 예약 이름 인라인 입력
                    OutlinedTextField(
                        value = label,
                        onValueChange = { if (!isEditLocked) label = it.take(30) },
                        placeholder = { Text("예약 이름 (선택)", color = palette.textTertiary, fontSize = 14.sp) },
                        singleLine = true,
                        enabled = !isEditLocked,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp),
                        colors = textFieldColors,
                    )

                    // 1. 잠금 유형 토글 ([폰 잠금 | 앱 잠금])
                    val lockTypeItems = if (showDumbPhoneOption) {
                        listOf("폰 잠금", "앱 잠금", "바보폰")
                    } else {
                        listOf("폰 잠금", "앱 잠금")
                    }
                    SlidingLiquidSegmentedControl(
                        items = lockTypeItems,
                        selectedIndex = lockTypeIdx.coerceIn(0, lockTypeItems.lastIndex),
                        onSelect = { idx ->
                            if (!isEditLocked) lockTypeIdx = idx
                        },
                    )

                    // 2. 반복 요일 / 특정일
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                        color = palette.surface,
                        border = BorderStroke(0.5.dp, palette.divider),
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Text(
                                text = "반복 요일",
                                color = palette.textPrimary,
                                fontSize = 14.5.sp,
                                fontWeight = FontWeight.Bold,
                            )

                            val isDailySelected = repeatType == "DAILY" || (repeatType == "WEEKLY" && selectedDays == allDaysSet)
                            val isWeekdaysSelected = repeatType == "WEEKLY" && selectedDays == weekdaysSet
                            val isWeekendSelected = repeatType == "WEEKLY" && selectedDays == weekendSet
                            val isSpecificSelected = repeatType == "SPECIFIC_DATES"

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                listOf(
                                    Triple("매일", isDailySelected) {
                                        repeatType = "DAILY"
                                        selectedDays = allDaysSet
                                    },
                                    Triple("평일", isWeekdaysSelected) {
                                        repeatType = "WEEKLY"
                                        selectedDays = weekdaysSet
                                    },
                                    Triple("주말", isWeekendSelected) {
                                        repeatType = "WEEKLY"
                                        selectedDays = weekendSet
                                    },
                                    Triple("특정일", isSpecificSelected) {
                                        repeatType = "SPECIFIC_DATES"
                                    },
                                ).forEach { (text, sel, onClick) ->
                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .clip(RoundedCornerShape(999.dp))
                                            .background(if (sel) palette.accent else palette.surfaceElevated)
                                            .clickable(enabled = !isEditLocked, onClick = onClick)
                                            .padding(vertical = 8.dp),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Text(
                                            text = text,
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = if (sel) palette.onAccent else palette.textSecondary,
                                        )
                                    }
                                }
                            }

                            if (repeatType != "SPECIFIC_DATES") {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    listOf(1 to "월", 2 to "화", 3 to "수", 4 to "목", 5 to "금", 6 to "토", 7 to "일").forEach { (d, name) ->
                                        val picked = if (repeatType == "DAILY") true else d in selectedDays
                                        Box(
                                            modifier = Modifier
                                                .size(38.dp)
                                                .clip(CircleShape)
                                                .background(if (picked) palette.accent else palette.surfaceElevated)
                                                .clickable(enabled = !isEditLocked) {
                                                    val base = if (repeatType == "DAILY") allDaysSet else selectedDays
                                                    val next = if (d in base) base - d else base + d
                                                    if (next.isNotEmpty()) {
                                                        selectedDays = next
                                                        repeatType = if (next.size == 7) "DAILY" else "WEEKLY"
                                                    }
                                                },
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            Text(
                                                text = name,
                                                color = if (picked) palette.onAccent else palette.textSecondary,
                                                fontSize = 13.sp,
                                                fontWeight = FontWeight.Bold,
                                            )
                                        }
                                    }
                                }
                            } else {
                                MonthlyReservationCalendar(
                                    yearMonth = pickerMonth,
                                    selectedDates = specificDates,
                                    markedDates = emptySet(),
                                    onChangeMonth = { pickerMonth = it },
                                    onDateClick = { d ->
                                        if (!isEditLocked) {
                                            specificDates = if (d in specificDates) specificDates - d else specificDates + d
                                        }
                                    },
                                )
                            }
                        }
                    }

                    // 3. 시작 / 종료 시간 카드 + 접이식 휠 피커
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                        color = palette.surface,
                        border = BorderStroke(0.5.dp, palette.divider),
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = "잠금 시간",
                                    color = palette.textPrimary,
                                    fontSize = 14.5.sp,
                                    fontWeight = FontWeight.Bold,
                                )
                                if (!isSameStartEnd) {
                                    Text(
                                        text = "총 ${formatDurationKorean(durationMinutes)}",
                                        style = TabularTextStyle,
                                        color = palette.accent,
                                        fontSize = 12.5.sp,
                                        fontWeight = FontWeight.SemiBold,
                                    )
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                TimeSlotBox(
                                    title = "시작",
                                    hour24 = startHour,
                                    minute = startMinute,
                                    selected = activeTimeEditor == 0,
                                    onClick = {
                                        if (!isEditLocked) {
                                            activeTimeEditor = if (activeTimeEditor == 0) null else 0
                                        }
                                    },
                                    modifier = Modifier.weight(1f),
                                )
                                TimeSlotBox(
                                    title = "종료",
                                    hour24 = endHour,
                                    minute = endMinute,
                                    selected = activeTimeEditor == 1,
                                    onClick = {
                                        if (!isEditLocked) {
                                            activeTimeEditor = if (activeTimeEditor == 1) null else 1
                                        }
                                    },
                                    modifier = Modifier.weight(1f),
                                )
                            }

                            if (isSameStartEnd) {
                                Text(
                                    text = "시작 시간과 종료 시간은 다르게 설정해 주세요.",
                                    color = palette.danger,
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                )
                            }

                            AnimatedVisibility(
                                visible = activeTimeEditor != null && !isEditLocked,
                                enter = expandVertically() + fadeIn(),
                                exit = shrinkVertically() + fadeOut(),
                            ) {
                                val editingStart = activeTimeEditor == 0
                                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text(
                                        text = if (editingStart) "시작 시각 선택 (중앙 탭 시 직접 입력)" else "종료 시각 선택 (중앙 탭 시 직접 입력)",
                                        color = palette.textTertiary,
                                        fontSize = 11.5.sp,
                                    )
                                    TimeOfDayWheelPicker(
                                        hour24 = if (editingStart) startHour else endHour,
                                        minute = if (editingStart) startMinute else endMinute,
                                        onTimeChanged = { h, m ->
                                            if (editingStart) {
                                                startHour = h
                                                startMinute = m
                                            } else {
                                                endHour = h
                                                endMinute = m
                                            }
                                        },
                                    )
                                }
                            }
                        }
                    }

                    // 4-A. 차단할 앱 (앱 잠금 선택 시 카드 전체 클릭으로 피커 열기)
                    if (isAppLock) {
                        val previewApps = remember(selectedBlockedApps, appByPkg) {
                            selectedBlockedApps.map { pkg ->
                                appByPkg[pkg] ?: AppInfo(name = pkg.substringAfterLast('.'), packageName = pkg)
                            }.sortedBy { it.name }.take(3)
                        }
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(16.dp))
                                .clickable(enabled = !isEditLocked) { showAppPicker = true },
                            shape = RoundedCornerShape(16.dp),
                            color = palette.surface,
                            border = BorderStroke(
                                width = if (selectedBlockedApps.isEmpty()) 1.dp else 0.5.dp,
                                color = if (selectedBlockedApps.isEmpty()) palette.accent else palette.divider,
                            ),
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 15.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "차단할 앱",
                                        color = palette.textPrimary,
                                        fontSize = 14.5.sp,
                                        fontWeight = FontWeight.Bold,
                                    )
                                    Text(
                                        text = if (selectedBlockedApps.isEmpty()) {
                                            "선택된 앱 없음"
                                        } else {
                                            "${selectedBlockedApps.size}개 선택됨"
                                        },
                                        color = if (selectedBlockedApps.isEmpty()) palette.accent else palette.textSecondary,
                                        fontSize = 12.sp,
                                    )
                                }
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    if (previewApps.isNotEmpty()) {
                                        Row(
                                            horizontalArrangement = Arrangement.spacedBy((-6).dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            previewApps.forEach { app ->
                                                val icon = rememberAppIcon(app.packageName)
                                                Box(
                                                    modifier = Modifier
                                                        .size(22.dp)
                                                        .clip(CircleShape)
                                                        .background(palette.surfaceElevated)
                                                        .border(1.5.dp, palette.surface, CircleShape),
                                                    contentAlignment = Alignment.Center,
                                                ) {
                                                    if (icon != null) {
                                                        Image(
                                                            bitmap = icon,
                                                            contentDescription = app.name,
                                                            modifier = Modifier
                                                                .size(20.dp)
                                                                .clip(CircleShape),
                                                        )
                                                    } else {
                                                        Icon(
                                                            imageVector = Icons.Rounded.Apps,
                                                            contentDescription = null,
                                                            tint = palette.textTertiary,
                                                            modifier = Modifier.size(13.dp),
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }
                                    Icon(
                                        imageVector = Icons.Rounded.ChevronRight,
                                        contentDescription = null,
                                        tint = palette.textTertiary,
                                        modifier = Modifier.size(20.dp),
                                    )
                                }
                            }
                        }
                    }

                    // 4-B. 적용 기간 (특정일 제외)
                    if (repeatType != "SPECIFIC_DATES") {
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(16.dp),
                            color = palette.surface,
                            border = BorderStroke(0.5.dp, palette.divider),
                        ) {
                            Column(modifier = Modifier.fillMaxWidth()) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { periodExpanded = !periodExpanded }
                                        .padding(horizontal = 16.dp, vertical = 14.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "적용 기간",
                                            color = palette.textPrimary,
                                            fontSize = 14.sp,
                                            fontWeight = FontWeight.SemiBold,
                                        )
                                        val periodSummary = when {
                                            !hasCustomPeriod -> "계속 반복"
                                            hasEndDate -> "${startDate.format(dotDateFormatter)} ~ ${endDate.format(dotDateFormatter)}"
                                            else -> "${startDate.format(dotDateFormatter)} ~ 계속"
                                        }
                                        Text(
                                            text = periodSummary,
                                            style = TabularTextStyle,
                                            color = if (hasCustomPeriod) palette.accent else palette.textTertiary,
                                            fontSize = 12.sp,
                                        )
                                    }
                                    Icon(
                                        imageVector = if (periodExpanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                                        contentDescription = null,
                                        tint = palette.textTertiary,
                                    )
                                }

                                AnimatedVisibility(visible = periodExpanded) {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(start = 16.dp, end = 16.dp, bottom = 16.dp),
                                        verticalArrangement = Arrangement.spacedBy(10.dp),
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            Text("기간 직접 지정", color = palette.textPrimary, fontSize = 13.5.sp)
                                            Switch(
                                                checked = hasCustomPeriod,
                                                onCheckedChange = { checked ->
                                                    if (!isEditLocked) hasCustomPeriod = checked
                                                },
                                                enabled = !isEditLocked,
                                                colors = switchColors,
                                            )
                                        }
                                        if (hasCustomPeriod) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically,
                                            ) {
                                                Text("종료일 설정", color = palette.textSecondary, fontSize = 13.sp)
                                                Switch(
                                                    checked = hasEndDate,
                                                    onCheckedChange = { checked ->
                                                        if (!isEditLocked) {
                                                            hasEndDate = checked
                                                            if (checked) {
                                                                if (endDate.isBefore(startDate)) endDate = startDate
                                                                dateTabIndex = 1
                                                            } else {
                                                                dateTabIndex = 0
                                                            }
                                                        }
                                                    },
                                                    enabled = !isEditLocked,
                                                    colors = switchColors,
                                                )
                                            }
                                            SlidingLiquidSegmentedControl(
                                                items = listOf("시작일", "종료일"),
                                                selectedIndex = if (hasEndDate) dateTabIndex else 0,
                                                onSelect = { idx ->
                                                    if (!isEditLocked) {
                                                        if (idx == 1 && !hasEndDate) {
                                                            hasEndDate = true
                                                            if (endDate.isBefore(startDate)) endDate = startDate
                                                        }
                                                        dateTabIndex = idx
                                                    }
                                                },
                                            )
                                            DateWheelPicker(
                                                date = if (dateTabIndex == 0 || !hasEndDate) startDate else endDate,
                                                onDateChanged = { picked ->
                                                    if (!isEditLocked) {
                                                        if (dateTabIndex == 0 || !hasEndDate) {
                                                            startDate = picked
                                                            if (hasEndDate && endDate.isBefore(picked)) {
                                                                endDate = picked
                                                            }
                                                        } else {
                                                            endDate = if (picked.isBefore(startDate)) startDate else picked
                                                        }
                                                    }
                                                },
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // 5. 기존 예약 편집 시 하단 삭제 버튼
                    if (editingLock != null && onDelete != null) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(if (!isEditLocked) palette.dangerSoft else palette.surfaceElevated)
                                .clickable(enabled = !isEditLocked) { showDeleteConfirm = true }
                                .padding(vertical = 14.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Delete,
                                    contentDescription = null,
                                    tint = if (!isEditLocked) palette.danger else palette.textTertiary,
                                    modifier = Modifier.size(18.dp),
                                )
                                Text(
                                    text = "예약 삭제",
                                    color = if (!isEditLocked) palette.danger else palette.textTertiary,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Bold,
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(24.dp))
                }
            }
        }
    }

    if (showAppPicker) {
        AppIconGridPickerDialog(
            title = "예약 시간에 차단할 앱 선택",
            apps = installedApps,
            selected = selectedBlockedApps,
            onToggle = { pkg ->
                selectedBlockedApps = if (pkg in selectedBlockedApps) {
                    selectedBlockedApps - pkg
                } else {
                    selectedBlockedApps + pkg
                }
            },
            onDismiss = { showAppPicker = false },
        )
    }

    if (showDeleteConfirm && editingLock != null && onDelete != null) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            containerColor = palette.surface,
            title = {
                Text(
                    text = "예약을 삭제할까요?",
                    color = palette.textPrimary,
                    fontWeight = FontWeight.Bold,
                    fontSize = 17.sp,
                )
            },
            text = {
                Text(
                    text = "'${editingLock.label.ifBlank { "예약 규칙" }}' 예약이 삭제되며 예약된 알람도 함께 취소됩니다.",
                    color = palette.textSecondary,
                    fontSize = 13.5.sp,
                    lineHeight = 20.sp,
                )
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) {
                    Text("취소", color = palette.textSecondary)
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        showDeleteConfirm = false
                        onDelete(editingLock)
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = palette.danger,
                        contentColor = Color.White,
                    ),
                ) {
                    Text("삭제", fontWeight = FontWeight.Bold)
                }
            },
        )
    }
}

@Composable
private fun TimeSlotBox(
    title: String,
    hour24: Int,
    minute: Int,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = LocalDeepOffPalette.current
    val amPm = if (hour24 < 12) "오전" else "오후"
    val h12 = when (val h = hour24 % 12) {
        0 -> 12
        else -> h
    }
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(if (selected) palette.accentSoft else palette.surfaceElevated)
            .border(
                width = if (selected) 1.dp else 0.dp,
                color = if (selected) palette.accent else Color.Transparent,
                shape = RoundedCornerShape(14.dp),
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text(
            text = title,
            color = if (selected) palette.accent else palette.textSecondary,
            fontSize = 11.5.sp,
            fontWeight = FontWeight.SemiBold,
        )
        Text(
            text = String.format(Locale.US, "%02d:%02d", hour24, minute),
            style = TabularTextStyle,
            color = palette.textPrimary,
            fontSize = 24.sp,
            fontWeight = FontWeight.Bold,
        )
        Text(
            text = String.format(Locale.KOREAN, "%s %d:%02d", amPm, h12, minute),
            style = TabularTextStyle,
            color = palette.textTertiary,
            fontSize = 11.sp,
        )
    }
}
