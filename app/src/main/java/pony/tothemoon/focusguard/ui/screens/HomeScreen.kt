package pony.tothemoon.focusguard.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.NotificationsNone
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import pony.tothemoon.core.model.TimerInfo
import pony.tothemoon.core.usage.DayFocus
import pony.tothemoon.core.usage.EmotionState
import pony.tothemoon.core.usage.UsageGoals
import pony.tothemoon.core.usage.UsageSnapshot
import pony.tothemoon.focusguard.ui.components.CardStack
import pony.tothemoon.focusguard.ui.components.GlassButton
import pony.tothemoon.focusguard.ui.components.DurationWheelState
import pony.tothemoon.focusguard.ui.components.SegmentedControl
import pony.tothemoon.focusguard.ui.components.ToastItem
import pony.tothemoon.focusguard.ui.components.ToastStack
import pony.tothemoon.focusguard.ui.components.WheelSheet
import pony.tothemoon.focusguard.ui.components.formatDuration
import pony.tothemoon.focusguard.ui.components.rememberCardStackState
import pony.tothemoon.focusguard.ui.screens.model.BlockedItem
import pony.tothemoon.focusguard.ui.screens.model.BlockedKind
import pony.tothemoon.focusguard.ui.screens.model.HomeCard
import pony.tothemoon.focusguard.ui.screens.model.HomeCards
import pony.tothemoon.focusguard.ui.screens.model.KoreanText
import pony.tothemoon.focusguard.ui.screens.model.LockChips
import pony.tothemoon.focusguard.ui.screens.model.LockOverlayDisplay
import pony.tothemoon.focusguard.ui.screens.model.LockProjections
import pony.tothemoon.focusguard.ui.screens.model.LockScope
import pony.tothemoon.focusguard.ui.screens.model.UsageCards
import pony.tothemoon.focusguard.ui.screens.model.WeekView
import pony.tothemoon.focusguard.ui.theme.DeepOff
import pony.tothemoon.focusguard.ui.theme.DeepOffShapes
import pony.tothemoon.focusguard.ui.theme.HomeCardShape
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

/** The lock the user picked on the 잠그기 card. */
data class LockChoice(val minutes: Int, val custom: Boolean, val scope: LockScope)

@Composable
fun HomeScreen(
    characterVariant: Int,
    characterName: String,
    emotion: EmotionState,
    usage: UsageSnapshot,
    goals: UsageGoals,
    focusDays: List<DayFocus>,
    blocked: List<BlockedItem>,
    appLabel: (String) -> String,
    reservations: List<ReservationRow>,
    activeTimer: TimerInfo?,
    cardShape: HomeCardShape,
    bellPip: Boolean,
    selectedAppCount: Int,
    initialFront: HomeCard,
    stageOverride: Int?,
    focusLock: Int,
    initialView: Int,
    onProfile: () -> Unit,
    onBell: () -> Unit,
    onGoals: () -> Unit,
    onGrantUsage: () -> Unit,
    onPickApps: () -> Unit,
    onLockNow: (LockChoice) -> Unit,
    onAllReservations: () -> Unit,
    onOpenReservation: (pony.tothemoon.core.database.ReservedLockEntity) -> Unit,
    onShowActiveLock: () -> Unit,
) {
    var view by rememberSaveable { mutableIntStateOf(initialView) }
    ScreenColumn {
        Row(Modifier.fillMaxWidth().padding(bottom = 22.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.size(48.dp).clip(CircleShape).background(DeepOff.colors.glass2).clickable(onClick = onProfile)
                    .semantics { contentDescription = "내 프로필" },
                contentAlignment = Alignment.Center,
            ) { CharacterFace(characterVariant, 32.dp) }
            Spacer(Modifier.weight(1f))
            SegmentedControl(listOf("지금", "이번 주"), view, { view = it }, Modifier.width(196.dp))
            Spacer(Modifier.weight(1f))
            PipButton(Icons.Rounded.NotificationsNone, "새 소식", bellPip, onBell)
        }
        if (view == 0) {
            if (activeTimer != null) {
                ActiveLockHero(activeTimer, onShowActiveLock)
            } else {
                HomeStack(
                    characterVariant, characterName, emotion, usage, goals, focusDays, cardShape, selectedAppCount,
                    initialFront, stageOverride, focusLock, onGoals, onGrantUsage, onPickApps, onLockNow,
                )
            }
            if (reservations.isNotEmpty()) {
                SectionHeader("예약 잠금", note = "모두 보기", onNote = onAllReservations)
                reservations.take(2).forEachIndexed { i, row ->
                    ReservationCard(row, hot = i == 0 && row.lock.isEnabled, onClick = { onOpenReservation(row.lock) })
                }
            }
        } else {
            WeekPane(usage, goals, focusDays, blocked, appLabel)
        }
    }
}

@Composable
private fun HomeStack(
    characterVariant: Int,
    characterName: String,
    emotion: EmotionState,
    usage: UsageSnapshot,
    goals: UsageGoals,
    focusDays: List<DayFocus>,
    cardShape: HomeCardShape,
    selectedAppCount: Int,
    initialFront: HomeCard,
    stageOverride: Int?,
    focusLock: Int,
    onGoals: () -> Unit,
    onGrantUsage: () -> Unit,
    onPickApps: () -> Unit,
    onLockNow: (LockChoice) -> Unit,
) {
    val c = DeepOff.colors
    val order = remember(initialFront) { HomeCards.order(initialFront) }
    val stack = rememberCardStackState(order)
    LaunchedEffect(focusLock) { if (focusLock > 0) stack.bringToFront(HomeCard.LOCK) }
    var minutes by rememberSaveable { mutableIntStateOf(LockChips.DEFAULT_MINUTES) }
    var custom by rememberSaveable { mutableStateOf(false) }
    var scope by rememberSaveable { mutableStateOf(LockScope.WHOLE_PHONE) }
    var wheel by remember { mutableStateOf(false) }
    // The clock under the card moves once a minute.
    var nowMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) { while (true) { delay(30_000); nowMs = System.currentTimeMillis() } }
    val now = remember(nowMs) { LocalTime.now() }
    val nowHour = now.hour + now.minute / 60.0
    val usual = remember(usage.yesterdayTotalMs, usage.yesterdaySameTimeMs, nowHour.toInt()) {
        LockProjections.usualPattern(usage.yesterdayTotalMs, usage.yesterdaySameTimeMs, nowHour)
    }
    val projection = LockProjections.project(usage.hourlyMinutes, usual, nowHour, minutes)
    val useModel = remember(usage, goals) { UsageCards.build(usage.totalMs, usage.perAppMs, usage.appLabels, goals) }
    val labels = HomeCards.tabLabels(characterName)

    CardStack(
        items = order,
        state = stack,
        cardHeight = { homeCardHeight(it, cardShape, useModel.apps.size) },
    ) { card, isFront ->
        when (card) {
            HomeCard.USE -> UseCardContent(useModel, usage.accessGranted, onGoals, onGrantUsage)
            HomeCard.RECORD -> RecordCardContent(focusDays)
            HomeCard.CHARACTER -> CharacterCardContent(
                characterVariant, characterName, emotion, useModel.usedMinutes, useModel.goalMinutes,
                live = isFront, onLockNow = { stack.bringToFront(HomeCard.LOCK) }, stageOverride = stageOverride,
            )
            HomeCard.LOCK -> LockCardContent(
                minutes = minutes, custom = custom, scope = scope, appCount = selectedAppCount, projection = projection,
                shape = cardShape, now = now,
                onPreset = { minutes = it; custom = false },
                onCustom = { wheel = true },
                onScope = { scope = it; if (it == LockScope.APPS_ONLY && selectedAppCount == 0) onPickApps() },
                onPickApps = onPickApps,
                onLockNow = { onLockNow(LockChoice(minutes, custom, scope)) },
            )
        }
    }
    // Card tabs under the stack (`.presets.kt`).
    Row(Modifier.fillMaxWidth().padding(top = 14.dp), horizontalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterHorizontally)) {
        HomeCards.all.forEachIndexed { i, card ->
            val selected = stack.front == card
            Box(
                Modifier.height(40.dp).clip(DeepOffShapes.Pill)
                    .background(if (selected) c.glass2 else androidx.compose.ui.graphics.Color.Transparent)
                    .semantics { role = Role.Tab; this.selected = selected }
                    .clickable { stack.bringToFront(card) }
                    .padding(horizontal = 16.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(labels[i], style = DeepOff.type.label.copy(fontSize = 14.sp, fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium), color = if (selected) c.text else c.text3)
            }
        }
    }
    Caption("긴급전화·전화·알람은 잠겨도 열려 있어요", center = true, modifier = Modifier.padding(top = 4.dp))

    if (wheel) {
        WheelSheet(
            initialMinutes = if (custom) minutes else 45,
            onDismiss = { wheel = false },
            onConfirm = { minutes = it; custom = true; wheel = false },
            note = { "${KoreanText.endAt(LocalTime.now(), it)}까지" },
            title = "직접 정하기",
            minMinutes = 1,
            maxMinutes = DurationWheelState.LOCK_MAX_MINUTES,
            chips = DurationWheelState.LOCK_CHIPS,
        )
    }
}

@Composable
private fun ActiveLockHero(timer: TimerInfo, onOpen: () -> Unit) {
    var left by remember(timer) { mutableLongStateOf(timer.remainingMillis()) }
    LaunchedEffect(timer) { while (left > 0) { delay(1_000); left = timer.remainingMillis() } }
    val total = timer.durationMs.coerceAtLeast(1L)
    HeroGlass(onClick = onOpen) {
        InfoChip("집중 잠금 중")
        Text(
            LockOverlayDisplay.countdown(left),
            style = DeepOff.type.timer, color = DeepOff.colors.text,
            modifier = Modifier.fillMaxWidth().padding(top = 26.dp),
            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
        )
        val endClock = System.currentTimeMillis().let { nowMs -> KoreanText.lockEnd(nowMs, timer.remainingMillis(nowWallMs = nowMs), java.time.ZoneId.systemDefault()) }
        Text("${endClock}에 끝나요", style = DeepOff.type.body, color = DeepOff.colors.text2, modifier = Modifier.fillMaxWidth().padding(top = 8.dp), textAlign = androidx.compose.ui.text.style.TextAlign.Center)
        ProgressLine(1f - left.toFloat() / total, Modifier.padding(top = 18.dp, start = 40.dp, end = 40.dp))
        GlassButton("계속", onOpen, Modifier.fillMaxWidth().padding(top = 26.dp))
    }
}

@Composable
private fun WeekPane(usage: UsageSnapshot, goals: UsageGoals, focusDays: List<DayFocus>, blocked: List<BlockedItem>, appLabel: (String) -> String) {
    val c = DeepOff.colors
    val today = LocalDate.now()
    val week = remember(focusDays, today) { WeekView.week(today, focusDays.associate { it.date to it.minutes }) }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
        Icon(Icons.AutoMirrored.Rounded.KeyboardArrowLeft, null, tint = c.text3)
        Text(WeekView.title(today), style = DeepOff.type.title, color = c.text, modifier = Modifier.padding(horizontal = 12.dp))
        Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, tint = c.text3)
    }
    Row(Modifier.fillMaxWidth().padding(top = 18.dp), horizontalArrangement = Arrangement.SpaceBetween) {
        week.forEach { d ->
            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.semantics(mergeDescendants = true) {
                contentDescription = "${d.label}요일 집중 ${formatDuration(d.minutes)}"
            }) {
                Text(d.label, style = DeepOff.type.caption, color = if (d.isToday) c.text else c.text3)
                Box(Modifier.padding(top = 8.dp).size(if (d.isToday) 44.dp else 38.dp), contentAlignment = Alignment.Center) {
                    androidx.compose.foundation.Canvas(Modifier.matchParentSize()) {
                        val sw = (if (d.isToday) 5.dp else 4.dp).toPx()
                        val inset = sw / 2
                        val arcSize = Size(size.width - sw, size.height - sw)
                        drawArc(c.text.copy(alpha = 0.12f), 0f, 360f, false, Offset(inset, inset), arcSize, style = Stroke(sw))
                        if (d.ring > 0f) drawArc(if (d.isToday) c.accent else c.text, -90f, 360f * d.ring, false, Offset(inset, inset), arcSize, style = Stroke(sw, cap = StrokeCap.Round))
                    }
                    if (d.isToday) Text("${(d.ring * 100).toInt()}%", style = DeepOff.type.caption.copy(fontSize = 10.sp, fontWeight = FontWeight.Bold), color = c.text)
                }
            }
        }
    }
    val goal = goals.sanitized().dailyTotalMinutes
    Caption(
        "오늘 · 집중 ${formatDuration(week.firstOrNull { it.isToday }?.minutes ?: 0)} · 사용 ${formatDuration(usage.totalMinutes.toInt())}" +
            (goal?.let { " / 목표 ${formatDuration(it)}" } ?: ""),
        center = true, modifier = Modifier.padding(top = 16.dp),
    )
    SectionHeader("막은 것", note = if (blocked.isEmpty()) null else "탭하면 펼쳐져요")
    var dismissed by remember { mutableStateOf(setOf<Long>()) }
    val zone = ZoneId.systemDefault()
    val items = blocked.filter { it.timeMs !in dismissed }.map { item ->
        val name = appLabel(item.packageName)
        ToastItem(
            id = item.timeMs,
            title = blockedTitle(name, item.kind),
            body = ago(item.timeMs, zone),
            mark = name.take(1),
        )
    }
    ToastStack(items, onDismiss = { dismissed = dismissed + it.id }, emptyText = "오늘은 막은 게 없어요")
}

private fun blockedTitle(app: String, kind: BlockedKind): String = when (kind) {
    BlockedKind.SHORTS -> "$app 쇼츠를 막았어요"
    BlockedKind.REELS -> "$app 릴스를 막았어요"
    BlockedKind.CLIP -> "$app 클립을 막았어요"
    BlockedKind.IN_APP_BROWSER -> "앱 안 브라우저의 숏폼을 막았어요"
    BlockedKind.SITE -> "$app 에서 막은 링크가 있어요"
    BlockedKind.APP -> "$app${KoreanText.objectParticle(app)} 막았어요"
}

private fun ago(ms: Long, zone: ZoneId): String {
    val mins = ((System.currentTimeMillis() - ms) / 60_000L).toInt()
    return when {
        mins < 1 -> "방금"
        mins < 60 -> "${mins}분 전"
        mins < 180 -> "${mins / 60}시간 전"
        else -> KoreanText.clock(java.time.Instant.ofEpochMilli(ms).atZone(zone).toLocalTime())
    }
}
