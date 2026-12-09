package pony.tothemoon.focusguard.ui

import android.view.HapticFeedbackConstants
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.rememberSplineBasedDecay
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.snapping.SnapLayoutInfoProvider
import androidx.compose.foundation.gestures.snapping.SnapPosition
import androidx.compose.foundation.gestures.snapping.snapFlingBehavior
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.isActive
import java.time.LocalDate
import java.time.YearMonth
import java.util.Locale
import kotlin.math.abs

/**
 * 분 단위 기간을 한국어 표준 표기로 포맷합니다.
 * 예: 0분, 45분, 1시간 30분, 2일 3시간 15분, 7일
 */
fun formatDurationKorean(totalMinutes: Int): String {
    val safe = totalMinutes.coerceAtLeast(0)
    val days = safe / (24 * 60)
    val hours = (safe % (24 * 60)) / 60
    val mins = safe % 60
    val parts = buildList {
        if (days > 0) add("${days}일")
        if (hours > 0) add("${hours}시간")
        if (mins > 0) add("${mins}분")
    }
    return if (parts.isEmpty()) "0분" else parts.joinToString(" ")
}

/**
 * 60fps Tactile Obsidian 시/분(또는 일/시/분) 반응형 휠 피커.
 * - BoxWithConstraints로 소형/분할 화면에서도 클리핑 없이 자동 크기 조절
 * - 중앙 선택 영역 탭 시 숫자 직접 입력(Tap-to-Type) 다이얼로그 지원
 * - 24:00 및 7d 00:00 엄격 상한 클램핑 (days == maxDays 시 시/분 00:00 고정)
 */
@Composable
fun DurationWheelPicker(
    hours: Int,
    minutes: Int,
    onTimeChanged: (Int, Int) -> Unit,
    modifier: Modifier = Modifier,
    showDays: Boolean = false,
    days: Int = 0,
    onDaysChanged: ((Int) -> Unit)? = null,
    resetTrigger: Int = 0,
    maxTotalMinutes: Int? = null,
    maxDays: Int = 7,
) {
    val palette = LocalDeepOffPalette.current
    val safeMaxDays = maxDays.coerceAtLeast(1)
    val effectiveMaxTotal = if (showDays) {
        (maxTotalMinutes ?: (safeMaxDays * 24 * 60)).coerceIn(0, safeMaxDays * 24 * 60)
    } else {
        (maxTotalMinutes ?: (24 * 60)).coerceIn(0, 24 * 60)
    }

    val maxDay = if (showDays) (effectiveMaxTotal / (24 * 60)).coerceIn(0, safeMaxDays) else 0
    val clampedDays = if (showDays) days.coerceIn(0, maxDay) else 0
    val remainingAfterDays = (effectiveMaxTotal - clampedDays * 24 * 60).coerceAtLeast(0)
    val maxHour = if (showDays) {
        (remainingAfterDays / 60).coerceIn(0, 23)
    } else {
        (effectiveMaxTotal / 60).coerceIn(0, 24)
    }
    val clampedHours = hours.coerceIn(0, maxHour)
    val remainingAfterHours = (remainingAfterDays - clampedHours * 60).coerceAtLeast(0)
    val maxMinuteForHour = if (showDays) {
        remainingAfterHours.coerceIn(0, 59)
    } else if (clampedHours >= maxHour) {
        (effectiveMaxTotal - clampedHours * 60).coerceIn(0, 59)
    } else {
        59
    }
    val clampedMinutes = minutes.coerceIn(0, maxMinuteForHour)

    val latestDays by rememberUpdatedState(clampedDays)
    val latestHours by rememberUpdatedState(clampedHours)
    val latestMinutes by rememberUpdatedState(clampedMinutes)
    val latestOnTimeChanged by rememberUpdatedState(onTimeChanged)
    val latestOnDaysChanged by rememberUpdatedState(onDaysChanged)

    var internalSyncTrigger by remember { mutableIntStateOf(0) }
    var clampSyncTrigger by remember { mutableIntStateOf(0) }
    var showDirectInputDialog by remember { mutableStateOf(false) }

    LaunchedEffect(days, hours, minutes, resetTrigger, effectiveMaxTotal, showDays) {
        val rawDays = if (showDays) days.coerceAtLeast(0) else 0
        val rawTotal = rawDays * 24 * 60 + hours.coerceAtLeast(0) * 60 + minutes.coerceAtLeast(0)
        if (rawTotal > effectiveMaxTotal) {
            if (showDays) {
                val cD = (effectiveMaxTotal / (24 * 60)).coerceIn(0, safeMaxDays)
                val rem = (effectiveMaxTotal - cD * 24 * 60).coerceAtLeast(0)
                val cH = (rem / 60).coerceIn(0, 23)
                val cM = (rem % 60).coerceIn(0, 59)
                latestOnDaysChanged?.invoke(cD)
                latestOnTimeChanged(cH, cM)
            } else {
                latestOnTimeChanged(effectiveMaxTotal / 60, effectiveMaxTotal % 60)
            }
            clampSyncTrigger += 1
        }
        if (rawDays == 0 && hours == 0 && minutes == 0) {
            internalSyncTrigger += 1
        }
    }

    val combinedResetTrigger = resetTrigger + internalSyncTrigger

    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .height(196.dp),
        contentAlignment = Alignment.Center,
    ) {
        val availWidth = maxWidth
        val colWidth: Dp
        val primaryFontSize: TextUnit
        val suffixFontSize: TextUnit
        val colonFontSize: TextUnit
        val colonHPad: Dp

        if (showDays) {
            colWidth = ((availWidth - 36.dp) / 3f).coerceIn(62.dp, 92.dp)
            primaryFontSize = when {
                colWidth < 70.dp -> 22.sp
                colWidth < 80.dp -> 28.sp
                else -> 34.sp
            }
            suffixFontSize = if (colWidth < 70.dp) 10.5.sp else 12.5.sp
            colonFontSize = if (colWidth < 70.dp) 18.sp else 24.sp
            colonHPad = 1.dp
        } else {
            colWidth = ((availWidth - 28.dp) / 2f).coerceIn(84.dp, 124.dp)
            primaryFontSize = when {
                colWidth < 96.dp -> 28.sp
                colWidth < 112.dp -> 36.sp
                else -> 42.sp
            }
            suffixFontSize = if (colWidth < 96.dp) 12.sp else 14.sp
            colonFontSize = if (colWidth < 96.dp) 22.sp else 28.sp
            colonHPad = if (colWidth < 96.dp) 3.dp else 6.dp
        }

        // 64.dp surfaceElevated 중앙 선택 밴드
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 6.dp)
                .height(64.dp)
                .clip(RoundedCornerShape(18.dp))
                .background(palette.surfaceElevated),
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (showDays) {
                WheelNumberColumn(
                    range = 0..maxDay,
                    selectedValue = clampedDays,
                    suffix = "일",
                    twoDigits = false,
                    columnWidth = colWidth,
                    primaryFontSize = primaryFontSize,
                    suffixFontSize = suffixFontSize,
                    resetTrigger = combinedResetTrigger,
                    onCenterTap = { showDirectInputDialog = true },
                    onValueSelected = { newD ->
                        val safeD = newD.coerceIn(0, maxDay)
                        latestOnDaysChanged?.invoke(safeD)
                        val remAfterD = (effectiveMaxTotal - safeD * 24 * 60).coerceAtLeast(0)
                        val maxHForD = (remAfterD / 60).coerceIn(0, 23)
                        val nextH = latestHours.coerceAtMost(maxHForD)
                        val maxMForDH = (remAfterD - nextH * 60).coerceIn(0, 59)
                        val nextM = latestMinutes.coerceAtMost(maxMForDH)
                        if (nextH != latestHours || nextM != latestMinutes) {
                            latestOnTimeChanged(nextH, nextM)
                            clampSyncTrigger += 1
                        }
                    },
                )
                Text(
                    text = ":",
                    color = palette.textTertiary,
                    fontSize = colonFontSize,
                    fontWeight = FontWeight.Light,
                    modifier = Modifier.padding(horizontal = colonHPad),
                )
            }
            WheelNumberColumn(
                range = 0..maxHour,
                selectedValue = clampedHours,
                suffix = "시간",
                twoDigits = true,
                columnWidth = colWidth,
                primaryFontSize = primaryFontSize,
                suffixFontSize = suffixFontSize,
                resetTrigger = combinedResetTrigger + clampSyncTrigger,
                onCenterTap = { showDirectInputDialog = true },
                onValueSelected = { newH ->
                    val remAfterD = (effectiveMaxTotal - latestDays * 24 * 60).coerceAtLeast(0)
                    val maxHAllowed = if (showDays) (remAfterD / 60).coerceIn(0, 23) else (effectiveMaxTotal / 60).coerceIn(0, 24)
                    val safeH = newH.coerceIn(0, maxHAllowed)
                    val maxM = (remAfterD - safeH * 60).coerceIn(0, 59)
                    if (latestMinutes > maxM) {
                        latestOnTimeChanged(safeH, maxM)
                        clampSyncTrigger += 1
                    } else {
                        latestOnTimeChanged(safeH, latestMinutes)
                    }
                },
            )
            Text(
                text = ":",
                color = palette.textTertiary,
                fontSize = colonFontSize,
                fontWeight = FontWeight.Light,
                modifier = Modifier.padding(horizontal = colonHPad),
            )
            WheelNumberColumn(
                range = 0..maxMinuteForHour,
                selectedValue = clampedMinutes,
                suffix = "분",
                twoDigits = true,
                columnWidth = colWidth,
                primaryFontSize = primaryFontSize,
                suffixFontSize = suffixFontSize,
                resetTrigger = combinedResetTrigger + clampSyncTrigger,
                onCenterTap = { showDirectInputDialog = true },
                onValueSelected = { newM ->
                    val remAfterD = (effectiveMaxTotal - latestDays * 24 * 60).coerceAtLeast(0)
                    val maxM = (remAfterD - latestHours * 60).coerceIn(0, 59)
                    if (newM > maxM) {
                        latestOnTimeChanged(latestHours, maxM)
                        clampSyncTrigger += 1
                    } else {
                        latestOnTimeChanged(latestHours, newM)
                    }
                },
            )
        }
    }

    if (showDirectInputDialog) {
        DurationDirectInputDialog(
            showDays = showDays,
            initialDays = clampedDays,
            initialHours = clampedHours,
            initialMinutes = clampedMinutes,
            maxTotalMinutes = effectiveMaxTotal,
            onDismiss = { showDirectInputDialog = false },
            onConfirm = { newD, newH, newM ->
                if (showDays) {
                    latestOnDaysChanged?.invoke(newD)
                }
                latestOnTimeChanged(newH, newM)
                internalSyncTrigger += 1
                showDirectInputDialog = false
            },
        )
    }
}

@Composable
private fun DurationDirectInputDialog(
    showDays: Boolean,
    initialDays: Int,
    initialHours: Int,
    initialMinutes: Int,
    maxTotalMinutes: Int,
    onDismiss: () -> Unit,
    onConfirm: (days: Int, hours: Int, minutes: Int) -> Unit,
) {
    val palette = LocalDeepOffPalette.current
    var daysText by remember(initialDays) { mutableStateOf(initialDays.toString()) }
    var hoursText by remember(initialHours) { mutableStateOf(initialHours.toString()) }
    var minutesText by remember(initialMinutes) { mutableStateOf(initialMinutes.toString()) }

    val textFieldColors = OutlinedTextFieldDefaults.colors(
        focusedBorderColor = palette.accent,
        unfocusedBorderColor = palette.divider,
        focusedTextColor = palette.textPrimary,
        unfocusedTextColor = palette.textPrimary,
        focusedLabelColor = palette.accent,
        unfocusedLabelColor = palette.textSecondary,
    )

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = palette.surface,
        title = {
            Text(
                text = "시간 직접 입력",
                color = palette.textPrimary,
                fontWeight = FontWeight.Bold,
                fontSize = 17.sp,
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .verticalScroll(rememberScrollState())
                    .imePadding(),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    text = "최대 ${formatDurationKorean(maxTotalMinutes)}까지 설정할 수 있습니다.",
                    color = palette.textSecondary,
                    fontSize = 12.5.sp,
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (showDays) {
                        OutlinedTextField(
                            value = daysText,
                            onValueChange = { raw -> daysText = raw.filter { it.isDigit() }.take(2) },
                            label = { Text("일", fontSize = 12.sp) },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.weight(1f),
                            colors = textFieldColors,
                        )
                    }
                    OutlinedTextField(
                        value = hoursText,
                        onValueChange = { raw -> hoursText = raw.filter { it.isDigit() }.take(2) },
                        label = { Text("시간", fontSize = 12.sp) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f),
                        colors = textFieldColors,
                    )
                    OutlinedTextField(
                        value = minutesText,
                        onValueChange = { raw -> minutesText = raw.filter { it.isDigit() }.take(2) },
                        label = { Text("분", fontSize = 12.sp) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f),
                        colors = textFieldColors,
                    )
                }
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
                    val d = if (showDays) (daysText.toIntOrNull() ?: 0).coerceAtLeast(0) else 0
                    val h = (hoursText.toIntOrNull() ?: 0).coerceAtLeast(0)
                    val m = (minutesText.toIntOrNull() ?: 0).coerceAtLeast(0)
                    val total = (d * 24 * 60 + h * 60 + m).coerceIn(0, maxTotalMinutes)
                    if (showDays) {
                        val outD = total / (24 * 60)
                        val rem = total % (24 * 60)
                        onConfirm(outD, rem / 60, rem % 60)
                    } else {
                        onConfirm(0, total / 60, total % 60)
                    }
                },
                colors = ButtonDefaults.buttonColors(
                    containerColor = palette.accent,
                    contentColor = palette.onAccent,
                ),
            ) {
                Text("적용", fontWeight = FontWeight.Bold)
            }
        },
    )
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun WheelNumberColumn(
    range: IntRange,
    selectedValue: Int,
    suffix: String,
    twoDigits: Boolean,
    columnWidth: Dp,
    primaryFontSize: TextUnit = 44.sp,
    suffixFontSize: TextUnit = 14.sp,
    resetTrigger: Int,
    onCenterTap: (() -> Unit)? = null,
    onValueSelected: (Int) -> Unit,
) {
    val palette = LocalDeepOffPalette.current
    val view = LocalView.current
    val items = remember(range) { range.toList() }
    val itemHeight = 62.dp
    val pickerHeight = 196.dp
    val verticalPadding = (pickerHeight - itemHeight) / 2
    val initialIndex = (selectedValue - range.first).coerceIn(0, items.lastIndex)
    val listState = rememberLazyListState(initialFirstVisibleItemIndex = initialIndex)
    val snapLayoutInfoProvider = remember(listState) {
        SnapLayoutInfoProvider(lazyListState = listState, snapPosition = SnapPosition.Center)
    }
    val splineDecay = rememberSplineBasedDecay<Float>()
    val flingBehavior = remember(snapLayoutInfoProvider, splineDecay) {
        snapFlingBehavior(
            snapLayoutInfoProvider = snapLayoutInfoProvider,
            decayAnimationSpec = splineDecay,
            snapAnimationSpec = spring(
                dampingRatio = Spring.DampingRatioNoBouncy,
                stiffness = Spring.StiffnessMediumLow,
            ),
        )
    }
    val latestOnSelected by rememberUpdatedState(onValueSelected)
    val isDragged by listState.interactionSource.collectIsDraggedAsState()
    var userScrolled by remember { mutableStateOf(false) }
    val recentEmittedValues = remember { mutableSetOf<Int>() }
    var lastHapticIndex by remember { mutableIntStateOf(initialIndex) }
    var lastHandledResetTrigger by remember { mutableIntStateOf(resetTrigger) }

    val centeredIndex by remember(items.size) {
        derivedStateOf {
            val layoutInfo = listState.layoutInfo
            val visible = layoutInfo.visibleItemsInfo
            val raw = if (visible.isEmpty()) {
                listState.firstVisibleItemIndex
            } else {
                val viewportCenter = (layoutInfo.viewportStartOffset + layoutInfo.viewportEndOffset) / 2
                visible.minByOrNull { abs((it.offset + it.size / 2) - viewportCenter) }?.index
                    ?: listState.firstVisibleItemIndex
            }
            raw.coerceIn(0, (items.size - 1).coerceAtLeast(0))
        }
    }

    val latestSelectedValue by rememberUpdatedState(selectedValue)

    LaunchedEffect(isDragged) {
        if (isDragged) {
            userScrolled = true
            recentEmittedValues.clear()
        }
    }

    LaunchedEffect(centeredIndex) {
        if (centeredIndex != lastHapticIndex) {
            lastHapticIndex = centeredIndex
            if (userScrolled || listState.isScrollInProgress) {
                view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
            }
        }
    }

    LaunchedEffect(centeredIndex, listState.isScrollInProgress, isDragged) {
        if (!userScrolled) return@LaunchedEffect
        val value = items[centeredIndex.coerceIn(0, items.lastIndex)]
        if (value != latestSelectedValue) {
            recentEmittedValues.add(value)
            latestOnSelected(value)
        }
        if (!isDragged && !listState.isScrollInProgress) {
            userScrolled = false
            recentEmittedValues.clear()
        }
    }

    LaunchedEffect(selectedValue, resetTrigger, items.size) {
        val isForcedReset = resetTrigger != lastHandledResetTrigger
        if (isForcedReset) {
            lastHandledResetTrigger = resetTrigger
        }

        if (!isForcedReset) {
            if (isDragged) return@LaunchedEffect
            if (userScrolled && (listState.isScrollInProgress || selectedValue in recentEmittedValues)) {
                return@LaunchedEffect
            }
        }

        val target = (selectedValue - range.first).coerceIn(0, items.lastIndex)
        val needsSync = isForcedReset ||
            centeredIndex != target ||
            listState.firstVisibleItemIndex != target ||
            listState.firstVisibleItemScrollOffset != 0

        if (needsSync) {
            userScrolled = false
            recentEmittedValues.clear()
            try {
                listState.animateScrollToItem(target)
            } catch (e: CancellationException) {
                if (!currentCoroutineContext().isActive) throw e
                listState.scrollToItem(target)
            }
            if (
                listState.firstVisibleItemIndex != target ||
                listState.firstVisibleItemScrollOffset != 0
            ) {
                listState.scrollToItem(target)
            }
        }
    }

    val blockParentScroll = remember {
        object : NestedScrollConnection {
            override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset = available
            override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity = available
        }
    }

    LazyColumn(
        state = listState,
        flingBehavior = flingBehavior,
        contentPadding = PaddingValues(vertical = verticalPadding),
        modifier = Modifier
            .width(columnWidth)
            .height(pickerHeight)
            .nestedScroll(blockParentScroll),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        items(items.size) { index ->
            val value = items[index]
            Box(
                modifier = Modifier
                    .height(itemHeight)
                    .clickable(
                        enabled = onCenterTap != null && index == centeredIndex && !listState.isScrollInProgress,
                        indication = null,
                        interactionSource = remember { MutableInteractionSource() },
                    ) { onCenterTap?.invoke() }
                    .graphicsLayer {
                        val layoutInfo = listState.layoutInfo
                        val itemInfo = layoutInfo.visibleItemsInfo.firstOrNull { it.index == index }
                        val viewportCenter = (layoutInfo.viewportStartOffset + layoutInfo.viewportEndOffset) / 2f
                        val distRatio = if (itemInfo != null && itemInfo.size > 0) {
                            val itemCenter = itemInfo.offset + itemInfo.size / 2f
                            (abs(itemCenter - viewportCenter) / (itemInfo.size * 1.15f)).coerceIn(0f, 1f)
                        } else {
                            if (index == centeredIndex) 0f else 1f
                        }
                        val s = 1.0f - distRatio * 0.50f
                        scaleX = s
                        scaleY = s
                        alpha = 1f - distRatio * 0.68f
                    },
                contentAlignment = Alignment.Center,
            ) {
                Row(verticalAlignment = Alignment.Bottom) {
                    Text(
                        text = if (twoDigits) String.format(Locale.US, "%02d", value) else value.toString(),
                        style = TabularTextStyle,
                        fontSize = primaryFontSize,
                        fontWeight = FontWeight.Bold,
                        color = palette.textPrimary,
                        maxLines = 1,
                    )
                    Text(
                        text = suffix,
                        fontSize = suffixFontSize,
                        fontWeight = FontWeight.Medium,
                        color = palette.textSecondary,
                        maxLines = 1,
                        modifier = Modifier.padding(start = 2.dp, bottom = 6.dp),
                    )
                }
            }
        }
    }
}

/**
 * 시각 선택 휠 피커 별칭 (`AmPmTimeWheelPicker`와 동일).
 */
@Composable
fun TimeOfDayWheelPicker(
    hour24: Int,
    minute: Int,
    onTimeChanged: (hour24: Int, minute: Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    AmPmTimeWheelPicker(
        hour24 = hour24,
        minute = minute,
        onTimeChanged = onTimeChanged,
        modifier = modifier,
    )
}

/**
 * 오전/오후 + 시(1~12) + 분(00~59) 3열 반응형 통합 스크롤 휠 피커.
 * - BoxWithConstraints로 좁은 화면에서도 클리핑 방지
 * - 중앙 선택 항목 탭 시 시각 직접 입력(Tap-to-Type) 지원
 */
@Composable
fun AmPmTimeWheelPicker(
    hour24: Int,
    minute: Int,
    onTimeChanged: (hour24: Int, minute: Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = LocalDeepOffPalette.current
    val clampedHour24 = hour24.coerceIn(0, 23)
    val clampedMinute = minute.coerceIn(0, 59)
    val isPm = clampedHour24 >= 12
    val hour12 = when (val h = clampedHour24 % 12) {
        0 -> 12
        else -> h
    }

    val latestIsPm by rememberUpdatedState(isPm)
    val latestHour12 by rememberUpdatedState(hour12)
    val latestMinute by rememberUpdatedState(clampedMinute)
    val latestOnTimeChanged by rememberUpdatedState(onTimeChanged)

    val amPmItems = remember { listOf("오전", "오후") }
    val hourItems = remember { (1..12).toList() }
    val minuteItems = remember { (0..59).toList() }

    var showDirectInputDialog by remember { mutableStateOf(false) }

    fun toHour24(pm: Boolean, h12: Int): Int {
        val safeH = h12.coerceIn(1, 12)
        return when {
            !pm && safeH == 12 -> 0
            !pm -> safeH
            pm && safeH == 12 -> 12
            else -> safeH + 12
        }
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .height(164.dp),
        contentAlignment = Alignment.Center,
    ) {
        val colWidth = ((maxWidth - 28.dp) / 3f).coerceIn(58.dp, 82.dp)
        val amPmFontSize = if (colWidth < 66.dp) 15.sp else 18.sp
        val numFontSize = if (colWidth < 66.dp) 22.sp else 27.sp

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp)
                .height(52.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(palette.surfaceElevated),
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            WheelItemColumn(
                items = amPmItems,
                selectedIndex = if (isPm) 1 else 0,
                columnWidth = colWidth,
                itemHeight = 52.dp,
                pickerHeight = 164.dp,
                onCenterTap = { showDirectInputDialog = true },
                onIndexSelected = { idx ->
                    val newPm = idx == 1
                    latestOnTimeChanged(toHour24(newPm, latestHour12), latestMinute)
                },
            ) { label ->
                Text(
                    text = label,
                    fontSize = amPmFontSize,
                    fontWeight = FontWeight.Bold,
                    color = palette.textPrimary,
                    maxLines = 1,
                )
            }
            WheelItemColumn(
                items = hourItems,
                selectedIndex = (hour12 - 1).coerceIn(0, hourItems.lastIndex),
                columnWidth = colWidth,
                itemHeight = 52.dp,
                pickerHeight = 164.dp,
                onCenterTap = { showDirectInputDialog = true },
                onIndexSelected = { idx ->
                    val newHour12 = hourItems[idx.coerceIn(0, hourItems.lastIndex)]
                    latestOnTimeChanged(toHour24(latestIsPm, newHour12), latestMinute)
                },
            ) { h ->
                Text(
                    text = String.format(Locale.US, "%02d", h),
                    style = TabularTextStyle,
                    fontSize = numFontSize,
                    fontWeight = FontWeight.Bold,
                    color = palette.textPrimary,
                    maxLines = 1,
                )
            }
            Text(
                text = ":",
                color = palette.textTertiary,
                fontSize = 22.sp,
                fontWeight = FontWeight.Light,
                modifier = Modifier.padding(horizontal = 2.dp),
            )
            WheelItemColumn(
                items = minuteItems,
                selectedIndex = clampedMinute.coerceIn(0, minuteItems.lastIndex),
                columnWidth = colWidth,
                itemHeight = 52.dp,
                pickerHeight = 164.dp,
                onCenterTap = { showDirectInputDialog = true },
                onIndexSelected = { idx ->
                    val newMinute = minuteItems[idx.coerceIn(0, minuteItems.lastIndex)]
                    latestOnTimeChanged(toHour24(latestIsPm, latestHour12), newMinute)
                },
            ) { m ->
                Text(
                    text = String.format(Locale.US, "%02d", m),
                    style = TabularTextStyle,
                    fontSize = numFontSize,
                    fontWeight = FontWeight.Bold,
                    color = palette.textPrimary,
                    maxLines = 1,
                )
            }
        }
    }

    if (showDirectInputDialog) {
        TimeOfDayDirectInputDialog(
            initialHour24 = clampedHour24,
            initialMinute = clampedMinute,
            onDismiss = { showDirectInputDialog = false },
            onConfirm = { newH24, newM ->
                latestOnTimeChanged(newH24, newM)
                showDirectInputDialog = false
            },
        )
    }
}

@Composable
private fun TimeOfDayDirectInputDialog(
    initialHour24: Int,
    initialMinute: Int,
    onDismiss: () -> Unit,
    onConfirm: (hour24: Int, minute: Int) -> Unit,
) {
    val palette = LocalDeepOffPalette.current
    var isPm by remember(initialHour24) { mutableStateOf(initialHour24 >= 12) }
    val initH12 = when (val h = initialHour24 % 12) {
        0 -> 12
        else -> h
    }
    var hourText by remember(initialHour24) { mutableStateOf(initH12.toString()) }
    var minuteText by remember(initialMinute) { mutableStateOf(String.format(Locale.US, "%02d", initialMinute)) }

    val textFieldColors = OutlinedTextFieldDefaults.colors(
        focusedBorderColor = palette.accent,
        unfocusedBorderColor = palette.divider,
        focusedTextColor = palette.textPrimary,
        unfocusedTextColor = palette.textPrimary,
        focusedLabelColor = palette.accent,
        unfocusedLabelColor = palette.textSecondary,
    )

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = palette.surface,
        title = {
            Text(
                text = "시각 직접 입력",
                color = palette.textPrimary,
                fontWeight = FontWeight.Bold,
                fontSize = 17.sp,
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .verticalScroll(rememberScrollState())
                    .imePadding(),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    listOf(false to "오전", true to "오후").forEach { (pmVal, label) ->
                        val selected = isPm == pmVal
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (selected) palette.accent else palette.surfaceElevated)
                                .clickable { isPm = pmVal }
                                .padding(vertical = 10.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = label,
                                color = if (selected) palette.onAccent else palette.textPrimary,
                                fontSize = 13.5.sp,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    OutlinedTextField(
                        value = hourText,
                        onValueChange = { raw -> hourText = raw.filter { it.isDigit() }.take(2) },
                        label = { Text("시 (1~12)", fontSize = 12.sp) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f),
                        colors = textFieldColors,
                    )
                    OutlinedTextField(
                        value = minuteText,
                        onValueChange = { raw -> minuteText = raw.filter { it.isDigit() }.take(2) },
                        label = { Text("분 (0~59)", fontSize = 12.sp) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f),
                        colors = textFieldColors,
                    )
                }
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
                    val rawH = hourText.toIntOrNull() ?: initH12
                    val safeM = (minuteText.toIntOrNull() ?: initialMinute).coerceIn(0, 59)
                    val outH24 = when {
                        rawH == 0 -> 0
                        rawH in 13..23 -> rawH
                        else -> {
                            val h12 = rawH.coerceIn(1, 12)
                            when {
                                !isPm && h12 == 12 -> 0
                                !isPm -> h12
                                isPm && h12 == 12 -> 12
                                else -> h12 + 12
                            }
                        }
                    }
                    onConfirm(outH24, safeM)
                },
                colors = ButtonDefaults.buttonColors(
                    containerColor = palette.accent,
                    contentColor = palette.onAccent,
                ),
            ) {
                Text("적용", fontWeight = FontWeight.Bold)
            }
        },
    )
}

/**
 * 날짜 선택 휠 피커 별칭 (`YearMonthDayWheelPicker`와 동일).
 */
@Composable
fun DateWheelPicker(
    date: LocalDate,
    minYear: Int = LocalDate.now().year,
    maxYear: Int = LocalDate.now().year + 2,
    onDateChanged: (LocalDate) -> Unit,
    modifier: Modifier = Modifier,
) {
    YearMonthDayWheelPicker(
        date = date,
        minYear = minYear,
        maxYear = maxYear,
        onDateChanged = onDateChanged,
        modifier = modifier,
    )
}

/**
 * 연(minYear..maxYear) + 월(1~12) + 일(1~daysInMonth) 3열 반응형 통합 스크롤 휠 피커.
 * - BoxWithConstraints로 좁은 화면에서도 클리핑 방지
 * - 중앙 선택 항목 탭 시 날짜 직접 입력(Tap-to-Type) 지원
 */
@Composable
fun YearMonthDayWheelPicker(
    date: LocalDate,
    minYear: Int = LocalDate.now().year,
    maxYear: Int = LocalDate.now().year + 2,
    onDateChanged: (LocalDate) -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = LocalDeepOffPalette.current
    val safeMinYear = minOf(minYear, date.year)
    val safeMaxYear = maxOf(maxYear, date.year, safeMinYear)
    val years = remember(safeMinYear, safeMaxYear) { (safeMinYear..safeMaxYear).toList() }
    val months = remember { (1..12).toList() }
    val daysInMonth = YearMonth.of(date.year, date.monthValue).lengthOfMonth()
    val days = remember(daysInMonth) { (1..daysInMonth).toList() }

    val latestDate by rememberUpdatedState(date)
    val latestOnDateChanged by rememberUpdatedState(onDateChanged)

    var showDirectInputDialog by remember { mutableStateOf(false) }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .height(164.dp),
        contentAlignment = Alignment.Center,
    ) {
        val usableWidth = (maxWidth - 16.dp).coerceAtLeast(180.dp)
        val yearColWidth = (usableWidth * 0.40f).coerceIn(74.dp, 102.dp)
        val mdColWidth = (usableWidth * 0.30f).coerceIn(54.dp, 74.dp)
        val numFontSize = if (yearColWidth < 84.dp) 17.sp else 20.sp
        val suffixFontSize = if (yearColWidth < 84.dp) 10.5.sp else 12.sp

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp)
                .height(52.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(palette.surfaceElevated),
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            WheelItemColumn(
                items = years,
                selectedIndex = (date.year - safeMinYear).coerceIn(0, years.lastIndex),
                columnWidth = yearColWidth,
                itemHeight = 52.dp,
                pickerHeight = 164.dp,
                onCenterTap = { showDirectInputDialog = true },
                onIndexSelected = { idx ->
                    val newYear = years[idx.coerceIn(0, years.lastIndex)]
                    val maxDay = YearMonth.of(newYear, latestDate.monthValue).lengthOfMonth()
                    val clampedDay = latestDate.dayOfMonth.coerceAtMost(maxDay)
                    latestOnDateChanged(LocalDate.of(newYear, latestDate.monthValue, clampedDay))
                },
            ) { y ->
                Row(verticalAlignment = Alignment.Bottom) {
                    Text(
                        text = y.toString(),
                        style = TabularTextStyle,
                        fontSize = numFontSize,
                        fontWeight = FontWeight.Bold,
                        color = palette.textPrimary,
                        maxLines = 1,
                    )
                    Text(
                        text = "년",
                        fontSize = suffixFontSize,
                        fontWeight = FontWeight.Medium,
                        color = palette.textSecondary,
                        maxLines = 1,
                        modifier = Modifier.padding(start = 2.dp, bottom = 2.dp),
                    )
                }
            }
            WheelItemColumn(
                items = months,
                selectedIndex = (date.monthValue - 1).coerceIn(0, months.lastIndex),
                columnWidth = mdColWidth,
                itemHeight = 52.dp,
                pickerHeight = 164.dp,
                onCenterTap = { showDirectInputDialog = true },
                onIndexSelected = { idx ->
                    val newMonth = months[idx.coerceIn(0, months.lastIndex)]
                    val maxDay = YearMonth.of(latestDate.year, newMonth).lengthOfMonth()
                    val clampedDay = latestDate.dayOfMonth.coerceAtMost(maxDay)
                    latestOnDateChanged(LocalDate.of(latestDate.year, newMonth, clampedDay))
                },
            ) { m ->
                Row(verticalAlignment = Alignment.Bottom) {
                    Text(
                        text = m.toString(),
                        style = TabularTextStyle,
                        fontSize = numFontSize,
                        fontWeight = FontWeight.Bold,
                        color = palette.textPrimary,
                        maxLines = 1,
                    )
                    Text(
                        text = "월",
                        fontSize = suffixFontSize,
                        fontWeight = FontWeight.Medium,
                        color = palette.textSecondary,
                        maxLines = 1,
                        modifier = Modifier.padding(start = 2.dp, bottom = 2.dp),
                    )
                }
            }
            WheelItemColumn(
                items = days,
                selectedIndex = (date.dayOfMonth - 1).coerceIn(0, days.lastIndex),
                columnWidth = mdColWidth,
                itemHeight = 52.dp,
                pickerHeight = 164.dp,
                onCenterTap = { showDirectInputDialog = true },
                onIndexSelected = { idx ->
                    val newDay = days[idx.coerceIn(0, days.lastIndex)]
                    val maxDay = YearMonth.of(latestDate.year, latestDate.monthValue).lengthOfMonth()
                    latestOnDateChanged(LocalDate.of(latestDate.year, latestDate.monthValue, newDay.coerceIn(1, maxDay)))
                },
            ) { d ->
                Row(verticalAlignment = Alignment.Bottom) {
                    Text(
                        text = d.toString(),
                        style = TabularTextStyle,
                        fontSize = numFontSize,
                        fontWeight = FontWeight.Bold,
                        color = palette.textPrimary,
                        maxLines = 1,
                    )
                    Text(
                        text = "일",
                        fontSize = suffixFontSize,
                        fontWeight = FontWeight.Medium,
                        color = palette.textSecondary,
                        maxLines = 1,
                        modifier = Modifier.padding(start = 2.dp, bottom = 2.dp),
                    )
                }
            }
        }
    }

    if (showDirectInputDialog) {
        DateDirectInputDialog(
            initialDate = date,
            minYear = safeMinYear,
            maxYear = safeMaxYear,
            onDismiss = { showDirectInputDialog = false },
            onConfirm = { newDate ->
                latestOnDateChanged(newDate)
                showDirectInputDialog = false
            },
        )
    }
}

@Composable
private fun DateDirectInputDialog(
    initialDate: LocalDate,
    minYear: Int,
    maxYear: Int,
    onDismiss: () -> Unit,
    onConfirm: (LocalDate) -> Unit,
) {
    val palette = LocalDeepOffPalette.current
    var yearText by remember(initialDate) { mutableStateOf(initialDate.year.toString()) }
    var monthText by remember(initialDate) { mutableStateOf(initialDate.monthValue.toString()) }
    var dayText by remember(initialDate) { mutableStateOf(initialDate.dayOfMonth.toString()) }

    val textFieldColors = OutlinedTextFieldDefaults.colors(
        focusedBorderColor = palette.accent,
        unfocusedBorderColor = palette.divider,
        focusedTextColor = palette.textPrimary,
        unfocusedTextColor = palette.textPrimary,
        focusedLabelColor = palette.accent,
        unfocusedLabelColor = palette.textSecondary,
    )

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = palette.surface,
        title = {
            Text(
                text = "날짜 직접 입력",
                color = palette.textPrimary,
                fontWeight = FontWeight.Bold,
                fontSize = 17.sp,
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .verticalScroll(rememberScrollState())
                    .imePadding(),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    OutlinedTextField(
                        value = yearText,
                        onValueChange = { raw -> yearText = raw.filter { it.isDigit() }.take(4) },
                        label = { Text("년", fontSize = 12.sp) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1.4f),
                        colors = textFieldColors,
                    )
                    OutlinedTextField(
                        value = monthText,
                        onValueChange = { raw -> monthText = raw.filter { it.isDigit() }.take(2) },
                        label = { Text("월", fontSize = 12.sp) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f),
                        colors = textFieldColors,
                    )
                    OutlinedTextField(
                        value = dayText,
                        onValueChange = { raw -> dayText = raw.filter { it.isDigit() }.take(2) },
                        label = { Text("일", fontSize = 12.sp) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f),
                        colors = textFieldColors,
                    )
                }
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
                    val y = (yearText.toIntOrNull() ?: initialDate.year).coerceIn(minYear, maxYear)
                    val m = (monthText.toIntOrNull() ?: initialDate.monthValue).coerceIn(1, 12)
                    val maxD = YearMonth.of(y, m).lengthOfMonth()
                    val d = (dayText.toIntOrNull() ?: initialDate.dayOfMonth).coerceIn(1, maxD)
                    onConfirm(LocalDate.of(y, m, d))
                },
                colors = ButtonDefaults.buttonColors(
                    containerColor = palette.accent,
                    contentColor = palette.onAccent,
                ),
            ) {
                Text("적용", fontWeight = FontWeight.Bold)
            }
        },
    )
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun <T> WheelItemColumn(
    items: List<T>,
    selectedIndex: Int,
    columnWidth: Dp,
    itemHeight: Dp,
    pickerHeight: Dp,
    onCenterTap: (() -> Unit)? = null,
    onIndexSelected: (Int) -> Unit,
    itemContent: @Composable (T) -> Unit,
) {
    if (items.isEmpty()) return
    val view = LocalView.current
    val safeSelectedIndex = selectedIndex.coerceIn(0, items.lastIndex)
    val verticalPadding = (pickerHeight - itemHeight) / 2
    val listState = rememberLazyListState(initialFirstVisibleItemIndex = safeSelectedIndex)
    val snapLayoutInfoProvider = remember(listState) {
        SnapLayoutInfoProvider(lazyListState = listState, snapPosition = SnapPosition.Center)
    }
    val splineDecay = rememberSplineBasedDecay<Float>()
    val flingBehavior = remember(snapLayoutInfoProvider, splineDecay) {
        snapFlingBehavior(
            snapLayoutInfoProvider = snapLayoutInfoProvider,
            decayAnimationSpec = splineDecay,
            snapAnimationSpec = spring(
                dampingRatio = Spring.DampingRatioNoBouncy,
                stiffness = Spring.StiffnessMediumLow,
            ),
        )
    }
    val latestOnSelected by rememberUpdatedState(onIndexSelected)
    val latestSelectedIndex by rememberUpdatedState(safeSelectedIndex)
    val isDragged by listState.interactionSource.collectIsDraggedAsState()
    var userScrolled by remember { mutableStateOf(false) }
    val recentEmittedIndices = remember { mutableSetOf<Int>() }
    var lastHapticIndex by remember { mutableIntStateOf(safeSelectedIndex) }

    val centeredIndex by remember(items.size) {
        derivedStateOf {
            val layoutInfo = listState.layoutInfo
            val visible = layoutInfo.visibleItemsInfo
            val raw = if (visible.isEmpty()) {
                listState.firstVisibleItemIndex
            } else {
                val viewportCenter = (layoutInfo.viewportStartOffset + layoutInfo.viewportEndOffset) / 2
                visible.minByOrNull { abs((it.offset + it.size / 2) - viewportCenter) }?.index
                    ?: listState.firstVisibleItemIndex
            }
            raw.coerceIn(0, (items.size - 1).coerceAtLeast(0))
        }
    }

    LaunchedEffect(isDragged) {
        if (isDragged) {
            userScrolled = true
            recentEmittedIndices.clear()
        }
    }

    LaunchedEffect(centeredIndex) {
        if (centeredIndex != lastHapticIndex) {
            lastHapticIndex = centeredIndex
            if (userScrolled || listState.isScrollInProgress) {
                view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
            }
        }
    }

    LaunchedEffect(centeredIndex, listState.isScrollInProgress, isDragged) {
        if (!userScrolled) return@LaunchedEffect
        val clamped = centeredIndex.coerceIn(0, items.lastIndex)
        if (clamped != latestSelectedIndex) {
            recentEmittedIndices.add(clamped)
            latestOnSelected(clamped)
        }
        if (!isDragged && !listState.isScrollInProgress) {
            userScrolled = false
            recentEmittedIndices.clear()
        }
    }

    LaunchedEffect(safeSelectedIndex, items.size) {
        if (isDragged) return@LaunchedEffect
        if (userScrolled && (listState.isScrollInProgress || safeSelectedIndex in recentEmittedIndices)) {
            return@LaunchedEffect
        }

        val target = safeSelectedIndex.coerceIn(0, items.lastIndex)
        val needsSync = centeredIndex != target ||
            listState.firstVisibleItemIndex != target ||
            listState.firstVisibleItemScrollOffset != 0

        if (needsSync) {
            userScrolled = false
            recentEmittedIndices.clear()
            try {
                listState.animateScrollToItem(target)
            } catch (e: CancellationException) {
                if (!currentCoroutineContext().isActive) throw e
                listState.scrollToItem(target)
            }
            if (
                listState.firstVisibleItemIndex != target ||
                listState.firstVisibleItemScrollOffset != 0
            ) {
                listState.scrollToItem(target)
            }
        }
    }

    val blockParentScroll = remember {
        object : NestedScrollConnection {
            override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset = available
            override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity = available
        }
    }

    LazyColumn(
        state = listState,
        flingBehavior = flingBehavior,
        contentPadding = PaddingValues(vertical = verticalPadding),
        modifier = Modifier
            .width(columnWidth)
            .height(pickerHeight)
            .nestedScroll(blockParentScroll),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        items(items.size) { index ->
            Box(
                modifier = Modifier
                    .height(itemHeight)
                    .clickable(
                        enabled = onCenterTap != null && index == centeredIndex && !listState.isScrollInProgress,
                        indication = null,
                        interactionSource = remember { MutableInteractionSource() },
                    ) { onCenterTap?.invoke() }
                    .graphicsLayer {
                        val layoutInfo = listState.layoutInfo
                        val itemInfo = layoutInfo.visibleItemsInfo.firstOrNull { it.index == index }
                        val viewportCenter = (layoutInfo.viewportStartOffset + layoutInfo.viewportEndOffset) / 2f
                        val distRatio = if (itemInfo != null && itemInfo.size > 0) {
                            val itemCenter = itemInfo.offset + itemInfo.size / 2f
                            (abs(itemCenter - viewportCenter) / (itemInfo.size * 1.35f)).coerceIn(0f, 1f)
                        } else {
                            if (index == centeredIndex) 0f else 1f
                        }
                        val s = 1.06f - distRatio * 0.38f
                        scaleX = s
                        scaleY = s
                        alpha = 1f - distRatio * 0.72f
                    },
                contentAlignment = Alignment.Center,
            ) {
                itemContent(items[index])
            }
        }
    }
}
