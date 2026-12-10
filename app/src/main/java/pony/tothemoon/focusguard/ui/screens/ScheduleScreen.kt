package pony.tothemoon.focusguard.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.MenuBook
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Work
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import pony.tothemoon.core.database.ReservedLockEntity
import pony.tothemoon.focusguard.ui.components.RoundGlassButton
import pony.tothemoon.focusguard.ui.screens.model.ScheduleText
import pony.tothemoon.focusguard.ui.theme.DeepOff
import pony.tothemoon.focusguard.ui.theme.DeepOffShapes
import pony.tothemoon.focusguard.ui.theme.glass
import pony.tothemoon.focusguard.ui.theme.glassStyle

/** A reservation as the cards show it. */
data class ReservationRow(
    val lock: ReservedLockEntity,
    val keptPercent: Int?,
)

private fun iconFor(lock: ReservedLockEntity): ImageVector {
    val l = lock.label
    return when {
        lock.startHour >= 21 || lock.startHour < 5 || "밤" in l || "잠" in l -> Icons.Rounded.Bedtime
        "공부" in l || "책" in l -> Icons.Rounded.MenuBook
        else -> Icons.Rounded.Work
    }
}

/** `.lc`: circle icon · title/sub · ✓ percent / time chip · days ›. The first card is the "hot" one. */
@Composable
fun ReservationCard(row: ReservationRow, hot: Boolean, onClick: () -> Unit, onStartNow: (() -> Unit)? = null, modifier: Modifier = Modifier) {
    val c = DeepOff.colors
    val l = row.lock
    val title = l.label.ifBlank { "예약 잠금" }
    val length = ScheduleText.length(l.startHour, l.startMinute, l.endHour, l.endMinute)
    Column(
        modifier
            .fillMaxWidth()
            .padding(bottom = 10.dp)
            .alpha(if (l.isEnabled) 1f else 0.75f)
            .glass(glassStyle(hero = hot), DeepOffShapes.ListGroup)
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.size(40.dp).clip(CircleShape).background(if (hot) c.ink else c.tile2),
                contentAlignment = Alignment.Center,
            ) { Icon(iconFor(l), null, tint = if (hot) c.paper else c.text, modifier = Modifier.size(20.dp)) }
            Column(Modifier.weight(1f).padding(start = 12.dp)) {
                Text(title, style = DeepOff.type.rowTitle.copy(fontSize = 15.sp), color = c.text, maxLines = 1)
                Text(if (l.isEnabled) length else "$length · 꺼져 있어요", style = DeepOff.type.rowSub, color = c.text3)
            }
            if (row.keptPercent != null) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.semantics { contentDescription = "이번 주 ${row.keptPercent}% 지켰어요" }) {
                    Box(Modifier.size(20.dp).clip(CircleShape).background(c.paper), contentAlignment = Alignment.Center) {
                        Icon(Icons.Rounded.Check, null, tint = c.ink, modifier = Modifier.size(12.dp))
                    }
                    Spacer(Modifier.width(6.dp))
                    Text("${row.keptPercent}%", style = DeepOff.type.label, color = c.text)
                }
            } else {
                Text("0%", style = DeepOff.type.label, color = c.text3)
            }
        }
        Row(Modifier.fillMaxWidth().padding(top = 14.dp), verticalAlignment = Alignment.CenterVertically) {
            InfoChip(ScheduleText.start(l.startHour, l.startMinute))
            if (onStartNow != null) {
                Spacer(Modifier.width(8.dp))
                Row(
                    Modifier.clip(DeepOffShapes.Pill).clickable(onClick = onStartNow).padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Rounded.PlayArrow, null, tint = c.text2, modifier = Modifier.size(16.dp))
                    Text("지금 시작", style = DeepOff.type.label.copy(fontSize = 12.5.sp), color = c.text2)
                }
            }
            Spacer(Modifier.weight(1f))
            Text(ScheduleText.days(l.repeatType, l.daysOfWeek), style = DeepOff.type.label, color = c.text)
            Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, tint = c.text, modifier = Modifier.size(16.dp))
        }
    }
}

/** 예약 (schedule.html): next start chip, the reservation cards, the kept-rate note, edit and add. */
@Composable
fun ScheduleScreen(
    rows: List<ReservationRow>,
    nextLabel: String?,
    onOpen: (ReservedLockEntity) -> Unit,
    onAdd: () -> Unit,
) {
    ScreenColumn {
        ScreenTitle("예약") { if (nextLabel != null) InfoChip(nextLabel, large = true) }
        if (rows.isEmpty()) {
            HeroGlass(hot = false) {
                Text("아직 예약한 잠금이 없어요", style = DeepOff.type.title, color = DeepOff.colors.text)
                Text("매일 같은 시간에 자동으로 잠가요. 수업, 업무, 잠들기 전에 좋아요.", style = DeepOff.type.body, color = DeepOff.colors.text2, modifier = Modifier.padding(top = 6.dp))
            }
        }
        rows.forEachIndexed { i, row ->
            ReservationCard(row, hot = i == 0 && row.lock.isEnabled, onClick = { onOpen(row.lock) })
        }
        if (rows.isNotEmpty()) Caption("퍼센트는 이번 주에 끝까지 지킨 비율이에요", center = true, modifier = Modifier.padding(top = 4.dp))
        Row(Modifier.fillMaxWidth().padding(top = 22.dp), horizontalArrangement = Arrangement.spacedBy(14.dp, Alignment.CenterHorizontally)) {
            RoundGlassButton(Icons.Rounded.Add, "예약 추가", onAdd)
        }
    }
}
