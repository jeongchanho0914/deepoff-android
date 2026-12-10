package pony.tothemoon.focusguard.ui.screens

import androidx.compose.ui.unit.em
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.Accessibility
import androidx.compose.material.icons.rounded.AlarmOn
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.HourglassBottom
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.SentimentDissatisfied
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import pony.tothemoon.core.safety.EmergencyUnlockSettings
import pony.tothemoon.focusguard.ui.components.KeypadSheet
import pony.tothemoon.focusguard.ui.components.ListDivider
import pony.tothemoon.focusguard.ui.components.ListGroup
import pony.tothemoon.focusguard.ui.components.ListRow
import pony.tothemoon.focusguard.ui.components.RowTrailing
import pony.tothemoon.focusguard.ui.components.SegmentedControl
import pony.tothemoon.focusguard.ui.components.character.Character
import pony.tothemoon.focusguard.ui.components.formatDuration
import pony.tothemoon.focusguard.ui.theme.DeepOff
import pony.tothemoon.focusguard.ui.theme.DeepOffShapes
import pony.tothemoon.focusguard.ui.theme.HomeCardShape
import pony.tothemoon.focusguard.ui.theme.PaletteId
import pony.tothemoon.focusguard.ui.theme.Palettes
import pony.tothemoon.focusguard.ui.theme.ThemeMode
import pony.tothemoon.focusguard.ui.theme.ThemeSettings
import pony.tothemoon.focusguard.ui.theme.glass
import pony.tothemoon.focusguard.ui.theme.glassStyle

/** One permission row: granted rows show "✓ 켜짐", missing ones a 켜기 button. */
data class PermissionRow(val key: String, val title: String, val sub: String, val granted: Boolean, val optional: Boolean = false)

private fun paletteName(p: PaletteId) = when (p) {
    PaletteId.VERMILLION -> "버밀리언"
    PaletteId.PURPLE -> "딥 퍼플"
    PaletteId.BLUE -> "일렉트릭 블루"
}

private fun shapeName(s: HomeCardShape) = when (s) {
    HomeCardShape.BAR -> "한 줄 막대"
    HomeCardShape.TIMELINE -> "하루 타임라인"
    HomeCardShape.TWO_BARS -> "두 막대"
}

/** 설정 (settings.html): profile card; 잠금; 필요한 권한; 개인정보; 화면; 더 보기; 정보. */
@Composable
fun SettingsScreen(
    me: MyProfile,
    versionName: String,
    hasUpdate: Boolean,
    emergency: EmergencyUnlockSettings,
    confirmBeforeLock: Boolean,
    dailyGoalMinutes: Int?,
    allowedAppCount: Int,
    permissions: List<PermissionRow>,
    theme: ThemeSettings,
    onProfile: () -> Unit,
    onEmergency: (Boolean) -> Unit,
    onEmergencyWait: (Int) -> Unit,
    onConfirmBeforeLock: (Boolean) -> Unit,
    onGoals: () -> Unit,
    onAllowedApps: () -> Unit,
    onPermission: (String) -> Unit,
    onTheme: (ThemeSettings) -> Unit,
    onMore: () -> Unit,
    onStats: () -> Unit,
    onUpdate: () -> Unit,
    onSignOut: () -> Unit,
) {
    val c = DeepOff.colors
    var waitKeypad by remember { mutableStateOf(false) }
    ScreenColumn {
        ScreenTitle("설정") { InfoChip(if (hasUpdate) "v$versionName · 업데이트 있어요" else "v$versionName · 최신", large = true) }
        // Big profile card.
        // `.pcard`: the character big on the left, nickname, friend code and a small inverted 프로필 편집 pill.
        HeroGlass(onClick = onProfile, padding = PaddingValues(18.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                MockCharacter(characterVariant(me.characterId), box = 118.dp, live = true)
                Column(Modifier.weight(1f).padding(start = 16.dp)) {
                    Text(me.nickname.ifBlank { "나" }, style = DeepOff.type.h2, color = c.text, maxLines = 1)
                    Text(me.code, style = DeepOff.type.rowSub.copy(fontWeight = FontWeight.SemiBold, letterSpacing = 0.06.em), color = c.text2)
                    Row(
                        Modifier.padding(top = 10.dp).height(36.dp).clip(DeepOffShapes.Pill)
                            .background(if (c.isDark) c.paper else c.ink).padding(horizontal = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Icons.Rounded.Edit, null, Modifier.size(15.dp), tint = if (c.isDark) c.ink else c.paper)
                        Text("프로필 편집", style = DeepOff.type.label.copy(fontWeight = FontWeight.SemiBold), color = if (c.isDark) c.ink else c.paper, modifier = Modifier.padding(start = 6.dp))
                    }
                }
            }
        }

        GroupTitle("잠금")
        ListGroup {
            ListRow(
                title = "긴급 해제 사용",
                sub = if (emergency.enabled) "길게 눌러 풀면 ${formatDuration(emergency.waitMinutes)} 기다려요" else "잠그면 끝날 때까지 풀 수 없어요",
                icon = { IconTile(Icons.Rounded.LockOpen) },
                trailing = RowTrailing.Switch(emergency.enabled, onEmergency),
                below = {
                    AnimatedVisibility(emergency.enabled) {
                        Column(Modifier.padding(start = 68.dp, end = 16.dp, bottom = 14.dp)) {
                            Text("기다리는 시간", style = DeepOff.type.caption, color = c.text3, modifier = Modifier.padding(bottom = 8.dp))
                            val presets = listOf(10, 30, 60)
                            val idx = presets.indexOf(emergency.waitMinutes).let { if (it < 0) 3 else it }
                            SegmentedControl(
                                listOf("10분", "30분", "60분", if (idx == 3) formatDuration(emergency.waitMinutes) else "직접"),
                                idx,
                                { if (it < 3) onEmergencyWait(presets[it]) else waitKeypad = true },
                            )
                        }
                    }
                },
            )
            ListDivider()
            ListRow(
                title = "잠그기 전에 확인",
                sub = if (emergency.enabled) "잠그기 전에 무엇이 잠기는지 한 번 더 보여 줘요" else "긴급 해제가 꺼져 있으면 항상 물어봐요",
                icon = { IconTile(Icons.Rounded.VerifiedUser) },
                trailing = RowTrailing.Switch(confirmBeforeLock || !emergency.enabled) { if (emergency.enabled) onConfirmBeforeLock(it) },
            )
            ListDivider()
            ListRow(
                title = "사용 목표",
                sub = "넘길수록 캐릭터가 점점 화내요",
                icon = { IconTile(Icons.Rounded.SentimentDissatisfied) },
                value = dailyGoalMinutes?.let { formatDuration(it) } ?: "없음",
                trailing = RowTrailing.Chevron,
                onClick = onGoals,
            )
            ListDivider()
            ListRow(
                title = "잠금 중에도 열 앱",
                sub = "전화·문자·지도처럼 꼭 필요한 앱",
                icon = { IconTile(Icons.Rounded.Apps) },
                value = "${allowedAppCount}개",
                trailing = RowTrailing.Chevron,
                onClick = onAllowedApps,
            )
        }

        GroupTitle("필요한 권한")
        ListGroup {
            permissions.forEachIndexed { i, p ->
                if (i > 0) ListDivider()
                PermissionItem(p) { onPermission(p.key) }
            }
        }

        GroupTitle("개인정보")
        ListGroup {
            ListRow(
                title = "친구에게 앱 이름 숨기기",
                sub = "앱 이름과 사용 시간은 이 휴대폰에만 있어요",
                icon = { IconTile(Icons.Rounded.Shield) },
                trailing = RowTrailing.Check,
            )
        }

        GroupTitle("화면")
        Column(Modifier.fillMaxWidth().glass(glassStyle(raised = true), DeepOffShapes.ListGroup).padding(16.dp)) {
            Text("모드", style = DeepOff.type.caption, color = c.text3, modifier = Modifier.padding(start = 4.dp, bottom = 8.dp))
            SegmentedControl(ThemeMode.entries.map { it.label }, theme.mode.ordinal, { onTheme(theme.copy(mode = ThemeMode.entries[it])) })
            Text("색 테마", style = DeepOff.type.caption, color = c.text3, modifier = Modifier.padding(start = 4.dp, top = 18.dp, bottom = 8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                PaletteId.entries.forEach { p ->
                    PaletteCard(p, theme.palette == p, Modifier.weight(1f)) { onTheme(theme.copy(palette = p)) }
                }
            }
            Text("잠그기 카드 모양", style = DeepOff.type.caption, color = c.text3, modifier = Modifier.padding(start = 4.dp, top = 18.dp, bottom = 8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                HomeCardShape.entries.forEach { s ->
                    ShapeCard(s, theme.homeCardShape == s, Modifier.weight(1f)) { onTheme(theme.copy(homeCardShape = s)) }
                }
            }
        }

        GroupTitle("더 보기")
        ListGroup {
            ListRow(title = "통계", sub = "지난 기록과 앱별 사용", icon = { IconTile(Icons.Rounded.BarChart) }, trailing = RowTrailing.Chevron, onClick = onStats)
            ListDivider()
            ListRow(title = "고급 설정", sub = "사이트 차단, 앱 사용 제한, 미니멀 모드 등", icon = { IconTile(Icons.Rounded.Tune) }, trailing = RowTrailing.Chevron, onClick = onMore)
        }

        GroupTitle("정보")
        ListGroup {
            ListRow(
                title = "업데이트",
                sub = if (hasUpdate) "새 버전이 있어요" else "최신 버전이에요",
                icon = { IconTile(Icons.Rounded.SystemUpdate) },
                trailing = RowTrailing.Chevron,
                onClick = onUpdate,
            )
            ListDivider()
            ListRow(title = "버전", icon = { IconTile(Icons.Rounded.Bolt) }, value = versionName)
            ListDivider()
            ListRow(title = "로그아웃", icon = { IconTile(Icons.AutoMirrored.Rounded.Logout) }, trailing = RowTrailing.Chevron, onClick = onSignOut)
        }
    }
    if (waitKeypad) {
        KeypadSheet(
            initialMinutes = emergency.waitMinutes, onDismiss = { waitKeypad = false },
            onConfirm = { onEmergencyWait(it); waitKeypad = false }, title = "기다리는 시간",
            minMinutes = 5, maxMinutes = 180, chips = listOf(5, 15, 45, 90),
            note = { "길게 눌러 풀면 ${formatDuration(it)} 기다려요" },
        )
    }
}

private fun permissionIcon(key: String) = when (key) {
    "accessibility" -> Icons.Rounded.Accessibility
    "overlay" -> Icons.Rounded.Layers
    "usage" -> Icons.Rounded.HourglassBottom
    "alarm" -> Icons.Rounded.AlarmOn
    "phone" -> Icons.Rounded.Call
    "battery" -> Icons.Rounded.BatteryChargingFull
    else -> Icons.Rounded.Shield
}

@Composable
private fun PaletteCard(p: PaletteId, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val c = DeepOff.colors
    val spec = Palettes.of(p)
    Column(
        modifier.clip(DeepOffShapes.PickerCard).background(c.tile)
            .border(if (selected) 2.dp else 1.dp, if (selected) c.text else c.hairline, DeepOffShapes.PickerCard)
            .semantics { role = Role.RadioButton; this.selected = selected; contentDescription = paletteName(p) }
            .clickable(onClick = onClick).padding(12.dp),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy((-6).dp)) {
            listOf(spec.accent, spec.salmon, spec.peach).forEach {
                Box(Modifier.size(22.dp).clip(CircleShape).background(Color(it)).border(2.dp, c.glassSolid, CircleShape))
            }
        }
        Text(paletteName(p), style = DeepOff.type.label.copy(fontSize = 13.sp), color = c.text, maxLines = 1, modifier = Modifier.padding(top = 10.dp))
    }
}

@Composable
private fun ShapeCard(s: HomeCardShape, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val c = DeepOff.colors
    Column(
        modifier.clip(DeepOffShapes.PickerCard).background(c.tile)
            .border(if (selected) 2.dp else 1.dp, if (selected) c.text else c.hairline, DeepOffShapes.PickerCard)
            .semantics { role = Role.RadioButton; this.selected = selected; contentDescription = shapeName(s) }
            .clickable(onClick = onClick).padding(12.dp),
    ) {
        Canvas(Modifier.fillMaxWidth().height(34.dp)) {
            val ink = c.text
            val acc = c.accent
            val r = CornerRadius(3.dp.toPx())
            when (s) {
                HomeCardShape.BAR -> {
                    val y = size.height / 2 - 4.dp.toPx()
                    drawRoundRect(ink, Offset(0f, y), Size(size.width * 0.62f, 8.dp.toPx()), r)
                    drawRoundRect(acc, Offset(size.width * 0.65f, y), Size(size.width * 0.35f, 8.dp.toPx()), r)
                }
                HomeCardShape.TIMELINE -> {
                    val n = 9
                    val w = size.width / n
                    val hs = listOf(0.3f, 0.5f, 0.4f, 0.7f, 0.9f, 0.8f, 0.6f, 0.4f, 0.3f)
                    drawRoundRect(acc.copy(alpha = 0.2f), Offset(w * 4, 0f), Size(w * 3, size.height), r)
                    hs.forEachIndexed { i, h ->
                        drawRoundRect(if (i in 4..6) acc else ink, Offset(i * w + w * 0.2f, size.height * (1 - h)), Size(w * 0.6f, size.height * h), r)
                    }
                }
                HomeCardShape.TWO_BARS -> {
                    val bw = size.width * 0.22f
                    drawRoundRect(ink.copy(alpha = 0.3f), Offset(size.width * 0.22f, 0f), Size(bw, size.height), r)
                    drawRoundRect(ink, Offset(size.width * 0.56f, size.height * 0.4f), Size(bw, size.height * 0.6f), r)
                }
            }
        }
        Text(shapeName(s), style = DeepOff.type.label.copy(fontSize = 13.sp), color = c.text, maxLines = 1, modifier = Modifier.padding(top = 10.dp))
    }
}

@Composable
private fun PermissionItem(p: PermissionRow, onClick: () -> Unit) {
    val c = DeepOff.colors
    Row(
        Modifier.fillMaxWidth().then(if (p.granted) Modifier else Modifier.clickable(onClick = onClick))
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconTile(permissionIcon(p.key))
        Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
            Text(p.title, style = DeepOff.type.rowTitle, color = c.text)
            Text(p.sub, style = DeepOff.type.rowSub, color = c.text3)
        }
        if (p.granted) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.Check, null, tint = c.text2, modifier = Modifier.size(15.dp))
                Spacer(Modifier.width(2.dp))
                Text("켜짐", style = DeepOff.type.label, color = c.text2)
            }
        } else {
            Box(
                Modifier.clip(DeepOffShapes.Pill).background(if (p.optional) c.tile2 else c.accent)
                    .padding(horizontal = 14.dp, vertical = 7.dp),
            ) { Text("켜기", style = DeepOff.type.label.copy(fontWeight = FontWeight.Bold), color = if (p.optional) c.text else c.onAccent) }
        }
    }
}
