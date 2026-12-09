package pony.tothemoon.focusguard.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import java.time.DayOfWeek
import java.time.LocalDate

private val UsageSkyBlue = Color(0xFF38BDF8)

private val FallbackBadgeColors = listOf(
    Color(0xFF38BDF8),
    Color(0xFF818CF8),
    Color(0xFF34D399),
    Color(0xFFF59E0B),
    Color(0xFFF472B6),
    Color(0xFF60A5FA),
)

data class CompactAppUsageItem(
    val appName: String,
    val minutes: Int,
    val packageName: String? = null,
)

fun defaultRecent7DayLabels(): List<String> {
    val today = LocalDate.now()
    return (6 downTo 0).map { daysAgo ->
        if (daysAgo == 0) {
            "오늘"
        } else {
            when (today.minusDays(daysAgo.toLong()).dayOfWeek) {
                DayOfWeek.MONDAY -> "월"
                DayOfWeek.TUESDAY -> "화"
                DayOfWeek.WEDNESDAY -> "수"
                DayOfWeek.THURSDAY -> "목"
                DayOfWeek.FRIDAY -> "금"
                DayOfWeek.SATURDAY -> "토"
                DayOfWeek.SUNDAY -> "일"
            }
        }
    }
}

@Composable
fun TodaySummaryDualCard(
    todayUsageMinutes: Int,
    todayFocusMinutes: Int,
    modifier: Modifier = Modifier,
) {
    val palette = LocalDeepOffPalette.current
    val safeUsage = todayUsageMinutes.coerceAtLeast(0)
    val safeFocus = todayFocusMinutes.coerceAtLeast(0)
    val total = safeUsage.toLong() + safeFocus.toLong()

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = palette.surface,
        border = BorderStroke(0.5.dp, palette.divider),
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                // Left: 오늘 폰 사용 (Sky Blue)
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(UsageSkyBlue),
                        )
                        Text(
                            text = "오늘 폰 사용",
                            color = palette.textSecondary,
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Text(
                        text = formatDurationKorean(safeUsage),
                        style = TabularTextStyle,
                        color = UsageSkyBlue,
                        fontSize = 22.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                // Vertical hairline divider
                Box(
                    modifier = Modifier
                        .width(1.dp)
                        .height(42.dp)
                        .background(palette.divider),
                )

                // Right: 오늘 집중 (Accent Orange)
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(palette.accent),
                        )
                        Text(
                            text = "오늘 집중",
                            color = palette.textSecondary,
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Text(
                        text = formatDurationKorean(safeFocus),
                        style = TabularTextStyle,
                        color = palette.accent,
                        fontSize = 22.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            // 6dp rounded dual-color ratio bar
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .clip(RoundedCornerShape(999.dp))
                    .background(palette.surfaceElevated),
            ) {
                if (total > 0L) {
                    Row(
                        modifier = Modifier.fillMaxWidth().fillMaxHeight(),
                        horizontalArrangement = Arrangement.spacedBy(if (safeUsage > 0 && safeFocus > 0) 2.dp else 0.dp),
                    ) {
                        if (safeUsage > 0) {
                            Box(
                                modifier = Modifier
                                    .weight((safeUsage.toLong().toFloat() / total.toFloat()).coerceAtLeast(0.04f))
                                    .fillMaxHeight()
                                    .background(UsageSkyBlue),
                            )
                        }
                        if (safeFocus > 0) {
                            Box(
                                modifier = Modifier
                                    .weight((safeFocus.toLong().toFloat() / total.toFloat()).coerceAtLeast(0.04f))
                                    .fillMaxHeight()
                                    .background(palette.accent),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun Recent7DaysMiniChart(
    dailyUsageMinutes: List<Int>,
    dailyFocusMinutes: List<Int>,
    dayLabels: List<String> = defaultRecent7DayLabels(),
    modifier: Modifier = Modifier,
) {
    val palette = LocalDeepOffPalette.current

    val usage7 = remember(dailyUsageMinutes) {
        val cleaned = dailyUsageMinutes.map { it.coerceAtLeast(0) }
        if (cleaned.size >= 7) cleaned.takeLast(7) else List(7 - cleaned.size) { 0 } + cleaned
    }
    val focus7 = remember(dailyFocusMinutes) {
        val cleaned = dailyFocusMinutes.map { it.coerceAtLeast(0) }
        if (cleaned.size >= 7) cleaned.takeLast(7) else List(7 - cleaned.size) { 0 } + cleaned
    }
    val labels7 = remember(dayLabels) {
        if (dayLabels.size >= 7) {
            dayLabels.takeLast(7)
        } else {
            val fallback = defaultRecent7DayLabels()
            fallback.take(7 - dayLabels.size) + dayLabels
        }
    }

    val avgUsage = remember(usage7) { usage7.sum() / 7 }
    val avgFocus = remember(focus7) { focus7.sum() / 7 }
    var selectedIdx by remember { mutableIntStateOf(6) }
    val activeIdx = selectedIdx.coerceIn(0, 6)

    val maxMinutes = remember(usage7, focus7) {
        maxOf(
            usage7.maxOrNull() ?: 0,
            focus7.maxOrNull() ?: 0,
            30,
        )
    }

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = palette.surface,
        border = BorderStroke(0.5.dp, palette.divider),
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "최근 7일",
                    color = palette.textPrimary,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "평균 사용 ${formatDurationKorean(avgUsage)} · 집중 ${formatDurationKorean(avgFocus)}",
                    style = TabularTextStyle,
                    color = palette.textSecondary,
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            // Sleek inline pill for selected day
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(palette.surfaceElevated)
                    .padding(horizontal = 12.dp, vertical = 7.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = labels7[activeIdx],
                    color = palette.textPrimary,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                )
                Spacer(modifier = Modifier.width(10.dp))
                Box(
                    modifier = Modifier
                        .size(6.dp)
                        .clip(CircleShape)
                        .background(UsageSkyBlue),
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                    text = "사용 ${formatDurationKorean(usage7[activeIdx])}",
                    style = TabularTextStyle,
                    color = palette.textPrimary,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                )
                Spacer(modifier = Modifier.width(10.dp))
                Box(
                    modifier = Modifier
                        .size(6.dp)
                        .clip(CircleShape)
                        .background(palette.accent),
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                    text = "집중 ${formatDurationKorean(focus7[activeIdx])}",
                    style = TabularTextStyle,
                    color = palette.textPrimary,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                )
            }

            // 7-day compact dual bars
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(128.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.Bottom,
            ) {
                for (idx in 0 until 7) {
                    val isSelected = idx == activeIdx
                    val usageVal = usage7[idx]
                    val focusVal = focus7[idx]
                    val usageRatio = if (usageVal > 0) {
                        (usageVal.toFloat() / maxMinutes.toFloat()).coerceIn(0.07f, 1f)
                    } else {
                        0.03f
                    }
                    val focusRatio = if (focusVal > 0) {
                        (focusVal.toFloat() / maxMinutes.toFloat()).coerceIn(0.07f, 1f)
                    } else {
                        0.03f
                    }

                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (isSelected) palette.surfaceElevated.copy(alpha = 0.7f) else Color.Transparent)
                            .clickable(
                                indication = null,
                                interactionSource = remember { MutableInteractionSource() },
                            ) { selectedIdx = idx }
                            .padding(horizontal = 3.dp, vertical = 6.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Bottom,
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f),
                            horizontalArrangement = Arrangement.spacedBy(3.dp, Alignment.CenterHorizontally),
                            verticalAlignment = Alignment.Bottom,
                        ) {
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxHeight(usageRatio)
                                    .clip(RoundedCornerShape(topStart = 4.dp, topEnd = 4.dp))
                                    .background(
                                        when {
                                            usageVal <= 0 -> palette.surfaceElevated
                                            isSelected -> UsageSkyBlue
                                            else -> UsageSkyBlue.copy(alpha = 0.68f)
                                        },
                                    ),
                            )
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxHeight(focusRatio)
                                    .clip(RoundedCornerShape(topStart = 4.dp, topEnd = 4.dp))
                                    .background(
                                        when {
                                            focusVal <= 0 -> palette.surfaceElevated
                                            isSelected -> palette.accent
                                            else -> palette.accent.copy(alpha = 0.68f)
                                        },
                                    ),
                            )
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = labels7[idx],
                            style = TabularTextStyle,
                            color = if (isSelected) palette.textPrimary else palette.textTertiary,
                            fontSize = 11.sp,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                            maxLines = 1,
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun TopAppsCompactList(
    items: List<CompactAppUsageItem>,
    title: String = "오늘 많이 쓴 앱",
    initialLimit: Int = 5,
    allowExpand: Boolean = true,
    modifier: Modifier = Modifier,
) {
    val palette = LocalDeepOffPalette.current
    val safeLimit = initialLimit.coerceAtLeast(1)
    var expanded by remember(items) { mutableStateOf(false) }

    val visibleItems = remember(items, expanded, allowExpand, safeLimit) {
        if (allowExpand && expanded) items else items.take(safeLimit)
    }
    val maxMinutes = remember(items) {
        (items.maxOfOrNull { it.minutes } ?: 1).coerceAtLeast(1)
    }

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = palette.surface,
        border = BorderStroke(0.5.dp, palette.divider),
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = title,
                    color = palette.textPrimary,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                )
                if (items.isNotEmpty()) {
                    Text(
                        text = "${items.size}개 앱",
                        style = TabularTextStyle,
                        color = palette.textTertiary,
                        fontSize = 11.5.sp,
                    )
                }
            }

            if (items.isEmpty()) {
                Text(
                    text = "기록된 앱 사용 내역이 없습니다.",
                    color = palette.textTertiary,
                    fontSize = 13.sp,
                )
            } else {
                visibleItems.forEach { item ->
                    val safeMinutes = item.minutes.coerceAtLeast(0)
                    val icon = item.packageName?.let { rememberAppIcon(it) }
                    val ratio = (safeMinutes.toFloat() / maxMinutes.toFloat()).coerceIn(0.04f, 1f)

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        if (icon != null) {
                            Image(
                                bitmap = icon,
                                contentDescription = item.appName,
                                modifier = Modifier
                                    .size(30.dp)
                                    .clip(RoundedCornerShape(8.dp)),
                            )
                        } else {
                            val badgeIndex = ((item.appName.hashCode().toLong() and 0x7fffffffL) % FallbackBadgeColors.size).toInt()
                            val badgeColor = FallbackBadgeColors[badgeIndex]
                            val initial = item.appName.trim().firstOrNull()?.uppercaseChar()?.toString() ?: "A"
                            Box(
                                modifier = Modifier
                                    .size(30.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(badgeColor.copy(alpha = 0.16f)),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = initial,
                                    color = badgeColor,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold,
                                )
                            }
                        }

                        Column(modifier = Modifier.weight(1f)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = item.appName,
                                    color = palette.textPrimary,
                                    fontSize = 13.5.sp,
                                    fontWeight = FontWeight.Medium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f),
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = formatDurationKorean(safeMinutes),
                                    style = TabularTextStyle,
                                    color = palette.textSecondary,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                )
                            }
                            Spacer(modifier = Modifier.height(5.dp))
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(5.dp)
                                    .clip(RoundedCornerShape(999.dp))
                                    .background(palette.surfaceElevated),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth(ratio)
                                        .fillMaxHeight()
                                        .clip(RoundedCornerShape(999.dp))
                                        .background(UsageSkyBlue),
                                )
                            }
                        }
                    }
                }

                if (allowExpand && items.size > safeLimit) {
                    HorizontalDivider(thickness = 0.5.dp, color = palette.divider)
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { expanded = !expanded }
                            .padding(vertical = 6.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = if (expanded) "접기" else "더보기",
                            color = palette.textSecondary,
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
            }
        }
    }
}
