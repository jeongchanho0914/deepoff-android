package pony.tothemoon.focusguard.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import java.time.ZoneId
import pony.tothemoon.core.friendalarm.AlarmContent
import pony.tothemoon.core.friendalarm.AlarmPreset
import pony.tothemoon.core.friendalarm.FriendAlarm
import pony.tothemoon.core.friendalarm.FriendAlarmConfig
import pony.tothemoon.core.friendalarm.FriendAlarmPolicy
import pony.tothemoon.core.friendalarm.FriendAlarmTiming
import pony.tothemoon.core.friendalarm.ProfileCharacter
import pony.tothemoon.focusguard.social.FriendLeaderboardEntry

private enum class When { NOW, TEN, AT }

/**
 * A basic send flow (the polished screen comes with ui-screens): who, which phrase, when, one button. The alarm only
 * ever carries a phrase and a time. Copy is honest about the missing push: a "now" alarm rings right away only while
 * the friend's DeepOff is open or showing the lock screen, otherwise on their phone's next wake.
 */
@Composable
fun SendAlarmDialog(
    friend: FriendLeaderboardEntry,
    sent: List<FriendAlarm>,
    onSend: (AlarmContent, Long?, (Boolean, String) -> Unit) -> Unit,
    onDismiss: () -> Unit,
) {
    val palette = LocalDeepOffPalette.current
    var preset by remember { mutableIntStateOf(0) } // index into presets; presets.size = own text
    var own by remember { mutableStateOf("") }
    var whenKind by remember { mutableStateOf(When.NOW) }
    var minutes by remember {
        val soon = java.time.LocalTime.now().plusMinutes(30)
        mutableIntStateOf(soon.hour * 60 + (soon.minute / 5) * 5)
    }
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    val presets = AlarmPreset.entries
    val isOwn = preset == presets.size
    val content = if (isOwn) AlarmContent.custom(own) else AlarmContent.preset(presets[preset])
    val name = friend.nickname.ifBlank { friend.username }

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            shape = RoundedCornerShape(24.dp),
            color = palette.canvas,
            border = BorderStroke(0.5.dp, palette.divider),
        ) {
            Column(
                Modifier.verticalScroll(rememberScrollState()).padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    CharacterAvatar(ProfileCharacter.fromId(friend.characterId), size = 56.dp)
                    Text("$name 에게 알람 보내기", color = palette.textPrimary, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                }
                Text("어떤 알람", color = palette.textSecondary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    (presets.map { it.label } + "직접 쓰기").forEachIndexed { i, label ->
                        Chip(label, selected = preset == i) { preset = i }
                    }
                }
                if (isOwn) {
                    OutlinedTextField(
                        value = own,
                        onValueChange = { own = it.take(FriendAlarmConfig.MAX_CUSTOM_TEXT) },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        placeholder = { Text("문구 쓰기 (16자까지)") },
                        supportingText = { Text("${own.length} / ${FriendAlarmConfig.MAX_CUSTOM_TEXT}") },
                    )
                }
                Text("언제", color = palette.textSecondary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Chip("지금", whenKind == When.NOW) { whenKind = When.NOW }
                    Chip("10분 뒤", whenKind == When.TEN) { whenKind = When.TEN }
                    Chip("시각 지정", whenKind == When.AT) { whenKind = When.AT }
                }
                if (whenKind == When.AT) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        TextButton(onClick = { minutes = (minutes - 5 + 1440) % 1440 }) { Text("−5분") }
                        Text(clock(minutes), color = palette.textPrimary, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                        TextButton(onClick = { minutes = (minutes + 5) % 1440 }) { Text("+5분") }
                    }
                }
                Text(
                    when (whenKind) {
                        When.NOW -> "친구 폰에서 DeepOff 화면이나 잠금 화면이 켜져 있으면 바로 울려요. 아니면 친구 폰이 다음에 깨어날 때 울려요(최대 약 15분, 폰이 꺼져 있으면 더 걸려요)."
                        else -> "시각 알람은 친구 폰이 깨어 있을 때 그 폰에 예약돼요. 폰이 꺼져 있거나 인터넷이 없으면 늦게 예약될 수 있어요."
                    } + " 알람에는 문구와 시각만 담겨요. 앱 사용 정보는 보내지 않아요.",
                    color = palette.textSecondary, fontSize = 12.sp,
                )
                message?.let { Text(it, color = palette.accent, fontSize = 13.sp) }
                val mine = sent.filter { it.to == friend.uid }.sortedByDescending { it.createdAtMs }.take(3)
                if (mine.isNotEmpty()) {
                    Text("보낸 알람", color = palette.textSecondary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    val now = System.currentTimeMillis()
                    mine.forEach { a ->
                        Text(
                            "“${a.content.displayText()}” · ${FriendAlarmPolicy.senderStatusLabel(a.status, a.fireAtMs, now, a.reply)}",
                            color = palette.textPrimary, fontSize = 13.sp,
                        )
                    }
                }
                Button(
                    enabled = content != null && !busy,
                    onClick = {
                        val c = content ?: return@Button
                        val fireAt = when (whenKind) {
                            When.NOW -> null
                            When.TEN -> System.currentTimeMillis() + FriendAlarmTiming.TEN_MINUTES_MS
                            When.AT -> FriendAlarmTiming.nextOccurrenceMs(minutes, System.currentTimeMillis(), ZoneId.systemDefault())
                        }
                        busy = true
                        onSend(c, fireAt) { ok, msg ->
                            busy = false
                            message = msg
                            if (ok) onDismiss()
                        }
                    },
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = palette.accent, contentColor = palette.onAccent),
                    modifier = Modifier.fillMaxWidth().height(48.dp),
                ) { Text("알람 보내기", fontWeight = FontWeight.Bold) }
                TextButton(onClick = onDismiss, modifier = Modifier.fillMaxWidth()) { Text("닫기", color = palette.textSecondary) }
            }
        }
    }
}

@Composable
private fun Chip(label: String, selected: Boolean, onClick: () -> Unit) {
    val palette = LocalDeepOffPalette.current
    Text(
        label,
        color = if (selected) palette.onAccent else palette.textPrimary,
        fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
        modifier = Modifier
            .background(if (selected) palette.accent else palette.surfaceElevated, RoundedCornerShape(999.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 10.dp),
    )
}

private fun clock(minutesOfDay: Int): String {
    val h = minutesOfDay / 60
    return (if (h < 12) "오전 " else "오후 ") + "${if (h % 12 == 0) 12 else h % 12}:${"%02d".format(minutesOfDay % 60)}"
}

/** Settings row: pick one of the ten characters. Friends see the choice. */
@Composable
fun CharacterPicker(
    selectedId: String?,
    onSelect: (String) -> Unit,
) {
    val palette = LocalDeepOffPalette.current
    val selected = ProfileCharacter.fromId(selectedId)
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("캐릭터 (친구에게 보여요)", color = palette.textSecondary, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold)
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            ProfileCharacter.ALL.forEach { c ->
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier
                        .background(
                            if (c == selected) palette.accentSoft else androidx.compose.ui.graphics.Color.Transparent,
                            RoundedCornerShape(14.dp),
                        )
                        .clickable { onSelect(c.id) }
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                ) {
                    CharacterAvatar(c, size = 48.dp)
                    Text(c.koreanName, color = palette.textPrimary, fontSize = 11.sp)
                }
            }
        }
    }
}
