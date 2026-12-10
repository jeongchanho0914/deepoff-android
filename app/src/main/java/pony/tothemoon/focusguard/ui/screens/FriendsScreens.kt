package pony.tothemoon.focusguard.ui.screens

import androidx.compose.foundation.layout.PaddingValues
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.AlarmAdd
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.NotificationsNone
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import pony.tothemoon.core.friendalarm.ProfileCharacter
import pony.tothemoon.focusguard.ui.screens.model.PrivacyCopy
import pony.tothemoon.focusguard.social.FriendLeaderboardEntry
import pony.tothemoon.focusguard.social.FriendRequestItem
import pony.tothemoon.focusguard.ui.components.ListDivider
import pony.tothemoon.focusguard.ui.components.ListGroup
import pony.tothemoon.focusguard.ui.components.ListRow
import pony.tothemoon.focusguard.ui.components.PrimaryButton
import pony.tothemoon.focusguard.ui.components.RoundGlassButton
import pony.tothemoon.focusguard.ui.components.RowTrailing
import pony.tothemoon.focusguard.ui.components.ToastItem
import pony.tothemoon.focusguard.ui.components.ToastStack
import pony.tothemoon.focusguard.ui.components.character.Character
import pony.tothemoon.focusguard.ui.components.formatDuration
import pony.tothemoon.focusguard.ui.theme.DeepOff
import pony.tothemoon.focusguard.ui.theme.DeepOffShapes
import pony.tothemoon.focusguard.ui.theme.glass
import pony.tothemoon.focusguard.ui.theme.glassStyle

/** Character variant index for a stored character id (index order == [ProfileCharacter] order). */
fun characterVariant(id: String?): Int = ProfileCharacter.fromId(id).ordinal

/** Who I am, as the friends and profile screens show it. */
data class MyProfile(val nickname: String, val code: String, val characterId: String?)

/** 친구 (friends.html): my card, news (requests, alarms), today's focus list with an alarm button per friend. */
@Composable
fun FriendsScreen(
    me: MyProfile,
    entries: List<FriendLeaderboardEntry>,
    requests: List<FriendRequestItem>,
    alarmNews: List<ToastItem>,
    alarmPip: Boolean,
    status: String?,
    onAlarms: () -> Unit,
    onProfile: () -> Unit,
    onAddFriend: (String) -> Unit,
    onAccept: (String) -> Unit,
    onReject: (String) -> Unit,
    onRemove: (String) -> Unit,
    onSendAlarm: (FriendLeaderboardEntry?) -> Unit,
    onDismissNews: (ToastItem) -> Unit,
) {
    val c = DeepOff.colors
    var adding by remember { mutableStateOf(false) }
    var options by remember { mutableStateOf<FriendLeaderboardEntry?>(null) }
    ScreenColumn {
        ScreenTitle("친구") {
            PipButton(Icons.Rounded.NotificationsNone, "알람", alarmPip, onAlarms)
            RoundGlassButton(Icons.Rounded.PersonAdd, "친구 추가", { adding = true })
        }
        HeroGlass(onClick = onProfile, padding = androidx.compose.foundation.layout.PaddingValues(18.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Character(characterVariant(me.characterId), size = 64.dp, live = true)
                Column(Modifier.weight(1f).padding(start = 14.dp)) {
                    Text(me.nickname.ifBlank { "나" }, style = DeepOff.type.h2.copy(fontSize = 22.sp), color = c.text)
                    Text("친구 코드 ${me.code}", style = DeepOff.type.rowSub, color = c.text2)
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("프로필", style = DeepOff.type.label, color = c.text)
                    Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, tint = c.text, modifier = Modifier.size(16.dp))
                }
            }
        }
        Row(Modifier.fillMaxWidth().padding(top = 12.dp), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.Shield, null, tint = c.text3, modifier = Modifier.size(14.dp))
            Spacer(Modifier.width(6.dp))
            Text(PrivacyCopy.FRIENDS_SEE, style = DeepOff.type.caption.copy(fontSize = 13.sp), color = c.text3)
        }
        if (status != null) Caption(status, center = true, modifier = Modifier.padding(top = 6.dp))
        val news = requests.map {
            ToastItem(
                id = it.createdAtMs,
                title = "${it.fromDisplayName.ifBlank { it.fromUsername }}님이 친구를 신청했어요",
                body = "수락하면 서로 집중 시간을 볼 수 있어요",
                mark = it.fromDisplayName.take(1),
                action = "수락",
                doneTitle = "친구가 됐어요",
            )
        } + alarmNews
        if (news.isNotEmpty()) {
            SectionHeader("새 소식", note = "탭하면 펼쳐져요")
            ToastStack(
                news,
                onDismiss = { item ->
                    val req = requests.firstOrNull { it.createdAtMs == item.id }
                    if (req != null) onReject(req.fromUid) else onDismissNews(item)
                },
                onAction = { item -> requests.firstOrNull { it.createdAtMs == item.id }?.let { onAccept(it.fromUid) } },
            )
        }
        val ranked = entries.sortedByDescending { it.todayFocusMinutes }
        val top = ranked.maxOfOrNull { it.todayFocusMinutes }?.coerceAtLeast(1) ?: 1
        GroupTitle("오늘 집중한 시간")
        ListGroup {
            if (ranked.none { !it.isMe }) {
                ListRow(
                    title = "아직 친구가 없어요",
                    sub = "친구 코드나 아이디로 친구를 더해요",
                    trailing = RowTrailing.Chevron,
                    onClick = { adding = true },
                )
            }
            ranked.forEachIndexed { i, e ->
                if (i > 0) ListDivider()
                FriendRow(e, top, onAlarm = { onSendAlarm(e) }, onClick = if (e.isMe) onProfile else ({ options = e }))
            }
        }
    }
    if (adding) AddFriendSheet(onDismiss = { adding = false }, onAdd = { onAddFriend(it); adding = false })
    options?.let { e ->
        SmallSheet(e.nickname, onDismiss = { options = null }) {
            PrimaryButton("알람 보내기", { options = null; onSendAlarm(e) }, Modifier.fillMaxWidth())
            Box(
                Modifier.fillMaxWidth().padding(top = 8.dp).height(48.dp).clip(DeepOffShapes.Pill).clickable { onRemove(e.uid); options = null },
                contentAlignment = Alignment.Center,
            ) { Text("친구 끊기", style = DeepOff.type.body, color = c.accentText) }
        }
    }
}

@Composable
private fun FriendRow(e: FriendLeaderboardEntry, top: Int, onAlarm: () -> Unit, onClick: () -> Unit) {
    val c = DeepOff.colors
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 12.dp)
            .semantics(mergeDescendants = true) { contentDescription = "${e.nickname} 오늘 집중 ${formatDuration(e.todayFocusMinutes)}" },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box {
            CharacterFace(characterVariant(e.characterId), 44.dp)
            if (e.isFocusingNow) Box(Modifier.align(Alignment.BottomEnd).size(12.dp).clip(CircleShape).background(c.glassSolid).padding(2.dp).clip(CircleShape).background(c.accent))
        }
        Column(Modifier.weight(1f).padding(start = 12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(if (e.isMe) "나" else e.nickname, style = DeepOff.type.rowTitle, color = c.text, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                if (e.isFocusingNow) Text("  집중 중", style = DeepOff.type.caption, color = c.accentText)
            }
            Box(Modifier.padding(top = 7.dp).fillMaxWidth().height(6.dp).clip(DeepOffShapes.Pill).background(c.tile2)) {
                Box(Modifier.fillMaxWidth(e.todayFocusMinutes.toFloat() / top).height(6.dp).clip(DeepOffShapes.Pill).background(if (e.isMe) c.accent else c.text))
            }
        }
        Text(formatDuration(e.todayFocusMinutes), style = DeepOff.type.value, color = c.text, modifier = Modifier.padding(start = 12.dp), textAlign = TextAlign.End, maxLines = 1, softWrap = false)
        if (!e.isMe) {
            Spacer(Modifier.width(8.dp))
            RoundGlassButton(Icons.Rounded.AlarmAdd, "${e.nickname}에게 알람 보내기", onAlarm, size = 40.dp)
        } else {
            Spacer(Modifier.width(48.dp))
        }
    }
}

/** A small glass sheet with a title and a few actions. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SmallSheet(title: String, onDismiss: () -> Unit, content: @Composable () -> Unit) {
    val c = DeepOff.colors
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = Color.Transparent, contentColor = c.text, tonalElevation = 0.dp,
        shape = DeepOffShapes.Sheet, dragHandle = null,
    ) {
        Column(
            Modifier.padding(horizontal = 8.dp).navigationBarsPadding().padding(bottom = 8.dp)
                .glass(glassStyle(solid = true), DeepOffShapes.Sheet).padding(20.dp),
        ) {
            Box(Modifier.fillMaxWidth().padding(bottom = 16.dp), contentAlignment = Alignment.Center) {
                Box(Modifier.size(40.dp, 5.dp).clip(DeepOffShapes.Pill).background(c.text3))
            }
            Text(title, style = DeepOff.type.h2, color = c.text, modifier = Modifier.padding(bottom = 16.dp))
            content()
        }
    }
}

@Composable
fun GlassTextField(value: String, onChange: (String) -> Unit, placeholder: String, modifier: Modifier = Modifier, trailing: String? = null) {
    val c = DeepOff.colors
    Row(
        modifier.fillMaxWidth().height(56.dp).clip(RoundedCornerShape(18.dp)).background(c.tile2).padding(horizontal = 18.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.weight(1f)) {
            if (value.isEmpty()) Text(placeholder, style = DeepOff.type.body, color = c.text3)
            BasicTextField(value, onChange, singleLine = true, textStyle = DeepOff.type.body.copy(color = c.text, fontWeight = FontWeight.Medium), cursorBrush = SolidColor(c.accent), modifier = Modifier.fillMaxWidth())
        }
        if (trailing != null) Text(trailing, style = DeepOff.type.caption, color = c.text3)
    }
}

@Composable
private fun AddFriendSheet(onDismiss: () -> Unit, onAdd: (String) -> Unit) {
    var text by remember { mutableStateOf("") }
    SmallSheet("친구 추가", onDismiss) {
        GlassTextField(text, { text = it.trim() }, "아이디나 친구 코드")
        Caption("친구가 수락하면 서로 닉네임·캐릭터·집중 시간·잠금 상태·연속 일수가 보여요.", modifier = Modifier.padding(top = 10.dp, start = 4.dp))
        PrimaryButton("친구 신청", { onAdd(text) }, Modifier.fillMaxWidth().padding(top = 14.dp), enabled = text.length >= 2)
    }
}

// ───────────────────────── 프로필 ─────────────────────────

/** 프로필 (profile.html): big character, 10-character picker, nickname, friend code with copy, alarms. */
@Composable
fun ProfileScreen(
    me: MyProfile,
    onBack: () -> Unit,
    onPick: (String) -> Unit,
    onSaveNickname: (String) -> Unit,
    onAlarms: () -> Unit,
) {
    val c = DeepOff.colors
    val context = LocalContext.current
    val chosen = ProfileCharacter.fromId(me.characterId)
    var nickname by remember(me.nickname) { mutableStateOf(me.nickname) }
    ScreenColumn {
        BackTitle("프로필", onBack, centered = true)
        // `.phero`: the chosen character big in a glass card, its name, then the nickname.
        HeroGlass(padding = PaddingValues(top = 26.dp, bottom = 22.dp, start = 20.dp, end = 20.dp)) {
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                MockCharacter(chosen.ordinal, box = 116.dp, live = true)
                Text(chosen.koreanName, style = DeepOff.type.h2, color = c.text, modifier = Modifier.padding(top = 14.dp))
                Text(me.nickname.ifBlank { "나" }, style = DeepOff.type.caption.copy(fontSize = 13.sp), color = c.text3)
            }
        }
        Row(Modifier.fillMaxWidth().padding(top = 26.dp, bottom = 12.dp, start = 4.dp), verticalAlignment = Alignment.Bottom) {
            Text("캐릭터 고르기", style = DeepOff.type.groupTitle.copy(fontSize = 19.sp), color = c.text, modifier = Modifier.weight(1f))
            Text("${chosen.ordinal + 1}/${ProfileCharacter.entries.size}", style = DeepOff.type.label, color = c.text3)
        }
        Column(
            Modifier.fillMaxWidth().glass(glassStyle(raised = true), DeepOffShapes.ListGroup).padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            ProfileCharacter.entries.chunked(5).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    row.forEach { ch ->
                        val on = ch == chosen
                        Column(
                            Modifier.weight(1f).clip(DeepOffShapes.PickerCard)
                                .background(if (on) c.accent.copy(alpha = 0.12f) else Color.Transparent)
                                .then(if (on) Modifier.border(2.dp, c.accent, DeepOffShapes.PickerCard) else Modifier)
                                .semantics { role = Role.RadioButton; selected = on; contentDescription = ch.koreanName }
                                .clickable { onPick(ch.id) }
                                .padding(vertical = 8.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Box(Modifier.fillMaxWidth().aspectRatio(1f), contentAlignment = Alignment.Center) {
                                CharacterFace(ch.ordinal, 46.dp)
                                if (on) Box(
                                    Modifier.align(Alignment.TopEnd).offset(x = (-2).dp, y = 2.dp).size(18.dp).clip(CircleShape).background(c.accent),
                                    contentAlignment = Alignment.Center,
                                ) { Icon(Icons.Rounded.Check, null, tint = c.onAccent, modifier = Modifier.size(12.dp)) }
                            }
                            Text(ch.koreanName, style = DeepOff.type.caption.copy(fontSize = 11.5.sp), color = if (on) c.text else c.text3, maxLines = 1)
                        }
                    }
                }
            }
        }
        GroupTitle("닉네임")
        GlassTextField(nickname, { if (it.length <= 10) nickname = it }, "친구에게 보일 이름", trailing = "${nickname.length}/10")
        if (nickname.isNotBlank() && nickname != me.nickname) {
            PrimaryButton("이름 바꾸기", { onSaveNickname(nickname.trim()) }, Modifier.fillMaxWidth().padding(top = 10.dp))
        }
        GroupTitle("내 친구 코드")
        HeroGlass(hot = false, padding = androidx.compose.foundation.layout.PaddingValues(horizontal = 20.dp, vertical = 16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(me.code, style = DeepOff.type.h2.copy(letterSpacing = 2.sp), color = c.text)
                    Text("친구가 이 코드로 나를 찾아요", style = DeepOff.type.rowSub, color = c.text3)
                }
                RoundGlassButton(Icons.Rounded.ContentCopy, "친구 코드 복사", {
                    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                    cm.setPrimaryClip(ClipData.newPlainText("friend code", me.code))
                    Toast.makeText(context, "복사했어요", Toast.LENGTH_SHORT).show()
                })
            }
        }
        Spacer(Modifier.height(12.dp))
        ListGroup {
            ListRow(title = "알람", sub = "받은 알람과 보낸 알람", icon = { IconTile(Icons.Rounded.NotificationsNone) }, trailing = RowTrailing.Chevron, onClick = onAlarms)
        }
        Caption(PrivacyCopy.FRIENDS_CAPTION, center = true, modifier = Modifier.padding(top = 14.dp))
    }
}
