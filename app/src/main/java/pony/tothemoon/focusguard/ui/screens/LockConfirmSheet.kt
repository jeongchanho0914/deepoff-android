package pony.tothemoon.focusguard.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import pony.tothemoon.focusguard.ui.components.character.Character
import pony.tothemoon.focusguard.ui.screens.model.LockConfirmSheetModel
import pony.tothemoon.focusguard.ui.screens.model.LockStart
import pony.tothemoon.focusguard.ui.theme.DeepOff
import pony.tothemoon.focusguard.ui.theme.DeepOffShapes
import pony.tothemoon.focusguard.ui.theme.glass
import pony.tothemoon.focusguard.ui.theme.glassStyle

/** One package the summary shows as an overlapping icon. */
data class SheetApp(val packageName: String, val label: String)

/**
 * The sheet shown before every manual lock (DESIGN.md §9): character, title, end time and scope, a
 * summary (잠겨요 · 열려 있어요 · 일찍 풀려면, or the warning box when emergency unlock is off),
 * "다음부터 묻지 않기" (emergency on only), 취소 and the hold button.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LockConfirmSheet(
    model: LockConfirmSheetModel,
    characterVariant: Int,
    lockedApps: List<SheetApp>,
    openApps: List<SheetApp>,
    onDismiss: () -> Unit,
    onHeld: (LockStart) -> Unit,
    onConfirmed: (skipNextTime: Boolean, start: LockStart) -> Unit,
) {
    val sheet = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheet,
        containerColor = Color.Transparent,
        contentColor = DeepOff.colors.text,
        tonalElevation = 0.dp,
        shape = DeepOffShapes.Sheet,
        dragHandle = null,
    ) {
        LockConfirmContent(model, characterVariant, lockedApps, openApps, onDismiss, onHeld, onConfirmed)
    }
}

@Composable
fun LockConfirmContent(
    model: LockConfirmSheetModel,
    characterVariant: Int,
    lockedApps: List<SheetApp>,
    openApps: List<SheetApp>,
    onDismiss: () -> Unit,
    onHeld: (LockStart) -> Unit,
    onConfirmed: (skipNextTime: Boolean, start: LockStart) -> Unit,
) {
    val c = DeepOff.colors
    var skip by remember { mutableStateOf(false) }
    var holding by remember { mutableStateOf(false) }
    // The instant the hold completed: the sheet shows its end time, and the lock starts from it.
    var start by remember { mutableStateOf<LockStart?>(null) }
    val done = start != null
    LaunchedEffect(start) {
        start?.let {
            delay(260)
            onConfirmed(skip, it)
        }
    }
    Box(
        Modifier
            .padding(horizontal = 8.dp)
            .navigationBarsPadding()
            .padding(bottom = 8.dp)
            .glass(glassStyle(solid = true), DeepOffShapes.Sheet)
            .semantics { paneTitle = model.title },
    ) {
        Column(Modifier.padding(start = 16.dp, end = 16.dp, bottom = 16.dp)) {
            Box(Modifier.fillMaxWidth().padding(top = 10.dp, bottom = 18.dp), contentAlignment = Alignment.Center) {
                Box(Modifier.size(40.dp, 5.dp).clip(DeepOffShapes.Pill).background(c.text3))
            }
            Row(Modifier.padding(horizontal = 4.dp).padding(bottom = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                MockCharacter(
                    variant = characterVariant,
                    box = 64.dp,
                    live = true,
                    glance = if (holding) Offset(0.15f, 0.8f) else null,
                )
                Spacer(Modifier.width(14.dp))
                Column {
                    Text(model.title, style = DeepOff.type.h2.copy(fontSize = 22.sp), color = c.text)
                    Text(
                        buildAnnotatedString {
                            withStyle(SpanStyle(color = c.text, fontWeight = FontWeight.SemiBold)) { append(model.endTime) }
                            append("까지 · ${model.scopeLabel}")
                        },
                        style = DeepOff.type.label.copy(fontSize = 14.sp, fontWeight = FontWeight.Normal), color = c.text2,
                        modifier = Modifier.padding(top = 2.dp),
                    )
                }
            }
            // Summary group (tile fill, radius 24, hairlines from the text start).
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(c.tile).border(1.dp, c.hairline, RoundedCornerShape(24.dp))) {
                SummaryRow(Icons.Rounded.Lock, "잠겨요", model.lockedValue, lockedApps)
                Hairline(start = 62.dp)
                SummaryRow(Icons.Rounded.Call, "열려 있어요", "긴급전화 · 전화 · 알람", openApps)
                if (model.earlyUnlock != null) {
                    Hairline(start = 62.dp)
                    SummaryRow(Icons.Rounded.Schedule, "일찍 풀려면", model.earlyUnlock, emptyList())
                }
            }
            if (model.warningTitle != null) {
                Row(
                    Modifier.fillMaxWidth().padding(top = 10.dp).clip(RoundedCornerShape(24.dp))
                        .background(c.accent.copy(alpha = 0.14f))
                        .border(1.5.dp, c.accent.copy(alpha = 0.5f), RoundedCornerShape(24.dp))
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                ) {
                    Icon(Icons.Rounded.WarningAmber, null, tint = c.accentText, modifier = Modifier.size(22.dp))
                    Spacer(Modifier.width(12.dp))
                    Column {
                        Text(model.warningTitle, style = DeepOff.type.rowTitle.copy(fontSize = 15.5.sp, fontWeight = FontWeight.Bold), color = c.accentText)
                        Text(model.warningBody.orEmpty(), style = DeepOff.type.label.copy(fontSize = 13.5.sp, fontWeight = FontWeight.Normal), color = c.text2, modifier = Modifier.padding(top = 2.dp))
                    }
                }
            }
            if (model.showSkip) {
                Row(
                    Modifier.padding(top = 6.dp).defaultMinSize(minHeight = 44.dp).clip(DeepOffShapes.Pill)
                        .toggleable(skip, role = Role.Checkbox) { skip = it }
                        .padding(horizontal = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        Modifier.size(22.dp).clip(RoundedCornerShape(7.dp))
                            .background(if (skip) c.accent else Color.Transparent)
                            .then(if (skip) Modifier else Modifier.border(1.5.dp, c.text3, RoundedCornerShape(7.dp))),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (skip) Icon(Icons.Rounded.Check, null, tint = c.onAccent, modifier = Modifier.size(14.dp))
                    }
                    Spacer(Modifier.width(10.dp))
                    Text("다음부터 묻지 않기", style = DeepOff.type.label.copy(fontSize = 14.sp, fontWeight = FontWeight.Normal), color = c.text2)
                }
            }
            Row(Modifier.fillMaxWidth().padding(top = if (model.showSkip) 6.dp else 14.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier.weight(1f).height(48.dp).clip(DeepOffShapes.Pill).clickable(enabled = !done, onClick = onDismiss),
                    contentAlignment = Alignment.Center,
                ) { Text("취소", style = DeepOff.type.body.copy(fontWeight = FontWeight.Medium), color = c.text2) }
                HoldButton(
                    label = "길게 눌러 잠그기",
                    holdMs = model.holdMs,
                    doneLabel = "잠갔어요",
                    look = HoldLook.CONFIRM,
                    onHoldChange = { holding = it },
                    onComplete = {
                        val at = LockStart(System.currentTimeMillis(), android.os.SystemClock.elapsedRealtime())
                        start = at
                        onHeld(at)
                    },
                    modifier = Modifier.weight(2f),
                )
            }
        }
    }
}

@Composable
private fun SummaryRow(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, value: String, apps: List<SheetApp>) {
    val c = DeepOff.colors
    Row(Modifier.fillMaxWidth().defaultMinSize(minHeight = 62.dp).padding(horizontal = 14.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        IconTile(icon, size = 36.dp)
        Column(Modifier.weight(1f).padding(start = 12.dp), verticalArrangement = Arrangement.spacedBy(1.dp)) {
            Text(label, style = DeepOff.type.caption.copy(fontSize = 12.5.sp), color = c.text3)
            Text(value, style = DeepOff.type.rowTitle.copy(fontSize = 15.sp), color = c.text)
        }
        if (apps.isNotEmpty()) {
            Row(Modifier.padding(start = 8.dp)) {
                apps.take(4).forEachIndexed { i, app ->
                    AppIcon(app.packageName, app.label, size = 30.dp, ring = true, modifier = Modifier.offset(x = (-8 * i).dp))
                }
            }
        }
    }
}
