package pony.tothemoon.focusguard.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material3.Icon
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
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import pony.tothemoon.core.friendalarm.AlarmContent
import pony.tothemoon.core.friendalarm.AlarmPreset
import pony.tothemoon.core.friendalarm.FriendAlarm
import pony.tothemoon.core.friendalarm.FriendAlarmConfig
import pony.tothemoon.core.friendalarm.FriendAlarmPolicy
import pony.tothemoon.core.friendalarm.FriendAlarmStatus
import pony.tothemoon.core.friendalarm.StoredAlarm
import pony.tothemoon.core.usage.EmotionState
import pony.tothemoon.core.usage.UsageGoals
import pony.tothemoon.core.usage.UsageSnapshot
import pony.tothemoon.focusguard.social.FriendLeaderboardEntry
import pony.tothemoon.focusguard.ui.components.DeepOffChip
import pony.tothemoon.focusguard.ui.components.ListDivider
import pony.tothemoon.focusguard.ui.components.ListGroup
import pony.tothemoon.focusguard.ui.components.ListRow
import pony.tothemoon.focusguard.ui.components.PrimaryButton
import pony.tothemoon.focusguard.ui.components.RoundGlassButton
import pony.tothemoon.focusguard.ui.components.RowTrailing
import pony.tothemoon.focusguard.ui.components.SegmentedControl
import pony.tothemoon.focusguard.ui.components.DurationWheelState
import pony.tothemoon.focusguard.ui.components.WheelSheet
import pony.tothemoon.focusguard.ui.components.character.Character
import pony.tothemoon.focusguard.ui.components.formatDuration
import pony.tothemoon.focusguard.ui.screens.model.KoreanText
import pony.tothemoon.focusguard.ui.screens.model.UsageCards
import pony.tothemoon.focusguard.ui.theme.DeepOff
import pony.tothemoon.focusguard.ui.theme.DeepOffShapes
import java.time.Instant
import java.time.LocalTime
import java.time.ZoneId

// ───────────────────────── 사용 목표 ─────────────────────────

/** 사용 목표 (goals.html): the character's mood, the daily goal with chips, per-app goals. */
@Composable
fun GoalsScreen(
    characterVariant: Int,
    emotion: EmotionState,
    usage: UsageSnapshot,
    goals: UsageGoals,
    onBack: () -> Unit,
    onDaily: (Int?) -> Unit,
    onApp: (String, Int?) -> Unit,
    stageOverride: Int? = null,
) {
    val c = DeepOff.colors
    val model = remember(usage, goals) { UsageCards.build(usage.totalMs, usage.perAppMs, usage.appLabels, goals) }
    val g = goals.sanitized()
    var wheelDaily by remember { mutableStateOf(false) }
    var wheelApp by remember { mutableStateOf<String?>(null) }
    val stage = stageOverride ?: emotion.stage.level
    ScreenColumn {
        BackTitle("사용 목표", onBack, centered = true)
        HeroGlass(padding = PaddingValues(18.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                MockCharacter(characterVariant, box = 96.dp, stage = stage, live = true)
                Column(Modifier.weight(1f).padding(start = 14.dp)) {
                    MoodChip(stage)
                    Text(stageLine(stage), style = DeepOff.type.body.copy(fontWeight = FontWeight.SemiBold), color = c.text, modifier = Modifier.padding(top = 8.dp))
                }
            }
            Caption("넘길수록 캐릭터가 점점 화내요. 목표는 이 휴대폰에만 있어요.", modifier = Modifier.padding(top = 12.dp))
        }
        GroupTitle("하루 전체")
        HeroGlass(hot = false) {
            val goal = g.dailyTotalMinutes
            if (goal != null) BigDuration(goal, size = 50) else Text("목표 없음", style = DeepOff.type.h1, color = c.text)
            Text(
                buildAnnotatedString {
                    append("오늘 ${formatDuration(model.usedMinutes)} 썼어요")
                    if (model.over) withStyle(SpanStyle(color = c.accentText, fontWeight = FontWeight.Bold)) { append(" · ${formatDuration(model.overMinutes)} 넘음") }
                },
                style = DeepOff.type.body, color = c.text2, modifier = Modifier.padding(top = 8.dp),
            )
            if (goal != null) {
                val scale = maxOf(goal, model.usedMinutes).coerceAtLeast(1).toFloat()
                Box(Modifier.padding(top = 14.dp).fillMaxWidth().height(12.dp).clip(DeepOffShapes.Pill).background(c.tile2)) {
                    Box(Modifier.fillMaxWidth(model.usedMinutes / scale).height(12.dp).clip(DeepOffShapes.Pill).background(if (model.over) c.accent else c.text))
                }
            }
            Row(Modifier.padding(top = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(120, 180, 240).forEach { m -> DeepOffChip(formatDuration(m), goal == m, { onDaily(m) }) }
                DeepOffChip("직접", goal != null && goal !in listOf(120, 180, 240), { wheelDaily = true })
            }
        }
        GroupTitle("앱별 목표")
        val apps = remember(usage, g) {
            (g.perAppMinutes.keys + usage.perAppMs.entries.sortedByDescending { it.value }.take(6).map { it.key }).distinct()
        }
        ListGroup {
            apps.forEachIndexed { i, pkg ->
                if (i > 0) ListDivider()
                val used = (usage.perAppMs[pkg] ?: 0L) / 60_000L
                val appGoal = g.perAppMinutes[pkg]
                val over = appGoal != null && used > appGoal
                val name = usage.appLabels[pkg] ?: knownAppLabel(pkg)
                ListRow(
                    title = name,
                    sub = "오늘 ${formatDuration(used.toInt())}" + if (over) " · ${formatDuration((used - appGoal!!).toInt())} 넘음" else "",
                    icon = { AppIcon(pkg, name, size = 40.dp) },
                    value = appGoal?.let { formatDuration(it) } ?: "목표 없음",
                    trailing = RowTrailing.Chevron,
                    onClick = { wheelApp = pkg },
                )
            }
            if (apps.isEmpty()) ListRow(title = "아직 쓴 앱이 없어요", sub = "앱을 쓰면 여기서 목표를 정할 수 있어요")
        }
    }
    if (wheelDaily) {
        WheelSheet(
            initialMinutes = g.dailyTotalMinutes ?: 180, onDismiss = { wheelDaily = false },
            onConfirm = { onDaily(it); wheelDaily = false }, title = "하루 목표", minMinutes = 10, maxMinutes = DurationWheelState.GOAL_MAX_MINUTES,
            chips = listOf(60, 120, 180, 240), note = { "넘으면 캐릭터가 화내기 시작해요" },
        )
    }
    wheelApp?.let { pkg ->
        WheelSheet(
            initialMinutes = g.perAppMinutes[pkg] ?: 30, onDismiss = { wheelApp = null },
            onConfirm = { onApp(pkg, it); wheelApp = null }, title = "${usage.appLabels[pkg] ?: knownAppLabel(pkg)} 목표", minMinutes = 5, maxMinutes = DurationWheelState.GOAL_MAX_MINUTES,
            chips = listOf(15, 30, 60, 90), note = { "넘으면 캐릭터가 화내기 시작해요" },
        )
    }
}

// ───────────────────────── 알람 ─────────────────────────

@Composable
private fun StatusChip(text: String, hot: Boolean) {
    val c = DeepOff.colors
    Box(Modifier.clip(DeepOffShapes.Pill).background(if (hot) c.accent else c.tile2).padding(horizontal = 10.dp, vertical = 3.dp)) {
        Text(text, style = DeepOff.type.caption.copy(fontWeight = FontWeight.Bold), color = if (hot) c.onAccent else c.text2)
    }
}

private fun whenLabel(ms: Long, nowMs: Long, zone: ZoneId): String {
    val t = Instant.ofEpochMilli(ms).atZone(zone)
    val today = Instant.ofEpochMilli(nowMs).atZone(zone).toLocalDate()
    val day = when (t.toLocalDate()) { today -> ""; today.plusDays(1) -> "내일 "; today.minusDays(1) -> "어제 "; else -> "${t.monthValue}월 ${t.dayOfMonth}일 " }
    return day + KoreanText.clock(t.toLocalTime())
}

/** 알람 (alarms.html): 받은 알람 / 보낸 알람 with a status chip each, and the send button. */
@Composable
fun AlarmsScreen(
    received: List<StoredAlarm>,
    ringingIds: Set<String>,
    sent: List<FriendAlarm>,
    friendName: (String) -> String,
    friendCharacter: (String) -> String?,
    onBack: () -> Unit,
    onSend: () -> Unit,
) {
    val c = DeepOff.colors
    var tab by remember { mutableIntStateOf(0) }
    val now = System.currentTimeMillis()
    val zone = ZoneId.systemDefault()
    ScreenColumn {
        BackTitle("알람", onBack, centered = false) { RoundGlassButton(Icons.Rounded.Add, "알람 보내기", onSend) }
        SegmentedControl(listOf("받은 알람", "보낸 알람"), tab, { tab = it })
        Spacer(Modifier.height(16.dp))
        ListGroup {
            if (tab == 0) {
                if (received.isEmpty()) ListRow(title = "받은 알람이 없어요", sub = "친구가 보낸 알람이 여기 보여요")
                received.sortedByDescending { it.alarm.fireAtMs }.forEachIndexed { i, s ->
                    if (i > 0) ListDivider()
                    AlarmRow(
                        variant = characterVariant(s.senderCharacterId), name = s.senderName,
                        chip = if (s.alarm.id in ringingIds) "울리는 중" else if (s.alarm.fireAtMs > now) "예약됨" else "껐어요",
                        hot = s.alarm.id in ringingIds, text = s.alarm.content.displayText(), time = whenLabel(s.alarm.fireAtMs, now, zone),
                    )
                }
            } else {
                if (sent.isEmpty()) ListRow(title = "보낸 알람이 없어요", sub = "친구를 깨우거나 집중을 시작하게 해 줘요")
                sent.sortedByDescending { it.fireAtMs }.forEachIndexed { i, a ->
                    if (i > 0) ListDivider()
                    AlarmRow(
                        variant = characterVariant(friendCharacter(a.to)), name = friendName(a.to),
                        chip = FriendAlarmPolicy.senderStatusLabel(a.status, a.fireAtMs, now, a.reply),
                        hot = a.status == FriendAlarmStatus.DELIVERED && a.fireAtMs <= now,
                        text = a.content.displayText(), time = whenLabel(a.fireAtMs, now, zone),
                    )
                }
            }
        }
        PrimaryButton("친구에게 알람 보내기", onSend, Modifier.fillMaxWidth().padding(top = 16.dp))
        InfoBox("알람은 친구 휴대폰에서 소리와 함께 울려요. 하루에 너무 많이 보내지 않도록 한 번에 ${FriendAlarmConfig.SLOT_COUNT}개까지만 걸어 둘 수 있어요.")
    }
}

@Composable
private fun AlarmRow(variant: Int, name: String, chip: String, hot: Boolean, text: String, time: String) {
    val c = DeepOff.colors
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        CharacterFace(variant, 44.dp)
        Column(Modifier.weight(1f).padding(start = 12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(name, style = DeepOff.type.rowTitle, color = c.text, maxLines = 1)
                Spacer(Modifier.width(8.dp))
                StatusChip(chip, hot)
            }
            Text(text, style = DeepOff.type.rowSub, color = c.text2, modifier = Modifier.padding(top = 2.dp), maxLines = 1)
        }
        Text(time, style = DeepOff.type.caption, color = c.text3)
    }
}

@Composable
fun InfoBox(text: String, modifier: Modifier = Modifier) {
    val c = DeepOff.colors
    Row(
        modifier.fillMaxWidth().padding(top = 14.dp).clip(RoundedCornerShape(20.dp)).background(c.tile).border(1.dp, c.hairline, RoundedCornerShape(20.dp)).padding(14.dp),
    ) {
        Icon(Icons.Rounded.Info, null, tint = c.text3, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(10.dp))
        Text(text, style = DeepOff.type.caption.copy(fontSize = 13.sp, lineHeight = 19.sp), color = c.text2)
    }
}

/** 알람 보내기 (alarm-send.html): who, what (presets or own text), when, a summary, send. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AlarmSendScreen(
    friends: List<FriendLeaderboardEntry>,
    initialFriendUid: String?,
    onBack: () -> Unit,
    onSend: (toUid: String, content: AlarmContent, fireAtMs: Long?, done: (Boolean, String) -> Unit) -> Unit,
) {
    val c = DeepOff.colors
    var to by remember { mutableStateOf(initialFriendUid ?: friends.firstOrNull()?.uid) }
    var preset by remember { mutableStateOf<AlarmPreset?>(AlarmPreset.WAKE) }
    var custom by remember { mutableStateOf("") }
    var whenIdx by remember { mutableIntStateOf(0) }
    var at by remember { mutableStateOf(LocalTime.now().plusHours(1).withMinute(0)) }
    var wheel by remember { mutableStateOf(false) }
    var sending by remember { mutableStateOf(false) }
    var result by remember { mutableStateOf<String?>(null) }
    val content = preset?.let { AlarmContent.preset(it) } ?: AlarmContent.custom(custom)
    fun fireAt(): Long? = when (whenIdx) {
        0 -> null
        1 -> System.currentTimeMillis() + 10 * 60_000L
        else -> {
            val zone = ZoneId.systemDefault()
            var t = java.time.LocalDate.now().atTime(at).atZone(zone)
            if (!t.toInstant().isAfter(Instant.now())) t = t.plusDays(1)
            t.toInstant().toEpochMilli()
        }
    }
    ScreenColumn {
        BackTitle("알람 보내기", onBack, centered = true)
        GroupTitle("누구에게", Modifier.padding(top = 0.dp))
        if (friends.isEmpty()) Caption("먼저 친구를 더해 주세요")
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            friends.forEach { f ->
                val on = f.uid == to
                Column(
                    Modifier.width(84.dp).clip(DeepOffShapes.PickerCard)
                        .background(if (on) c.accent.copy(alpha = 0.12f) else c.tile)
                        .border(if (on) 2.dp else 1.dp, if (on) c.accent else c.hairline, DeepOffShapes.PickerCard)
                        .semantics { role = Role.RadioButton; selected = on }
                        .clickable { to = f.uid }.padding(vertical = 12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    CharacterFace(characterVariant(f.characterId), 44.dp)
                    Text(f.nickname, style = DeepOff.type.caption.copy(fontWeight = FontWeight.SemiBold), color = c.text, maxLines = 1, modifier = Modifier.padding(top = 6.dp, start = 4.dp, end = 4.dp))
                }
            }
        }
        GroupTitle("어떤 알람")
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            AlarmPreset.entries.forEach { p -> DeepOffChip(p.label, preset == p, { preset = p }) }
            DeepOffChip("직접 쓰기", preset == null, { preset = null })
        }
        if (preset == null) {
            GlassTextField(custom, { if (it.length <= FriendAlarmConfig.MAX_CUSTOM_TEXT) custom = it }, "짧게 써요", Modifier.padding(top = 10.dp), trailing = "${custom.length}/${FriendAlarmConfig.MAX_CUSTOM_TEXT}")
        }
        GroupTitle("언제")
        SegmentedControl(listOf("지금", "10분 뒤", "시각 지정"), whenIdx, { whenIdx = it; if (it == 2) wheel = true })
        if (whenIdx == 2) {
            Row(Modifier.padding(top = 10.dp).clip(DeepOffShapes.Pill).clickable { wheel = true }.padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
                InfoChip(KoreanText.clock(at), large = true)
                Text("  바꾸기", style = DeepOff.type.label, color = c.text2)
            }
        }
        val name = friends.firstOrNull { it.uid == to }?.nickname ?: "친구"
        HeroGlass(Modifier.padding(top = 20.dp), padding = PaddingValues(18.dp)) {
            Text(
                "${name}님에게 " + when (whenIdx) { 0 -> "지금"; 1 -> "10분 뒤"; else -> KoreanText.clock(at) + "에" } + " 울려요",
                style = DeepOff.type.caption.copy(fontSize = 13.sp), color = c.text2,
            )
            Text(content?.displayText() ?: "알람 내용을 써 주세요", style = DeepOff.type.h2, color = c.text, modifier = Modifier.padding(top = 4.dp))
        }
        InfoBox("알람 내용과 시간만 보내요. '지금' 알람은 친구의 DeepOff가 열려 있거나 잠금 화면일 때 바로 울리고, 아니면 친구 휴대폰이 다음에 깨어날 때 울려요.")
        if (result != null) Caption(result!!, center = true, modifier = Modifier.padding(top = 10.dp))
        PrimaryButton(
            if (sending) "보내는 중…" else "알람 보내기",
            {
                val uid = to ?: return@PrimaryButton
                val ct = content ?: return@PrimaryButton
                sending = true
                onSend(uid, ct, fireAt()) { ok, msg -> sending = false; result = msg; if (ok) onBack() }
            },
            Modifier.fillMaxWidth().padding(top = 16.dp),
            enabled = !sending && to != null && content != null,
        )
    }
    if (wheel) {
        TimeWheel(at, onDismiss = { wheel = false }, onPick = { at = it; wheel = false })
    }
}

/** Picks a clock time with the 시간/분 wheels: minutes after midnight. */
@Composable
private fun TimeWheel(initial: LocalTime, onDismiss: () -> Unit, onPick: (LocalTime) -> Unit) {
    WheelSheet(
        initialMinutes = (initial.hour * 60 + initial.minute).coerceAtLeast(1),
        onDismiss = onDismiss,
        onConfirm = { onPick(LocalTime.of((it / 60) % 24, it % 60)) },
        title = "울릴 시각 (자정부터)",
        minMinutes = 1, maxMinutes = 24 * 60 - 1,
        chips = listOf(7 * 60, 8 * 60, 22 * 60, 23 * 60),
        note = { "${KoreanText.clock(LocalTime.of((it / 60) % 24, it % 60))}에 울려요" },
    )
}
