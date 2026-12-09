package pony.tothemoon.focusguard.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Backspace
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
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import pony.tothemoon.focusguard.ui.theme.DeepOff
import pony.tothemoon.focusguard.ui.theme.DeepOffShapes
import pony.tothemoon.focusguard.ui.theme.glass
import pony.tothemoon.focusguard.ui.theme.glassStyle
import pony.tothemoon.focusguard.ui.theme.tabular
import java.time.LocalTime

/** "오후 9:06" for now + [minutes]. */
fun formatEndTime(minutes: Int, now: LocalTime = LocalTime.now()): String {
    val end = now.plusMinutes(minutes.toLong())
    val h = end.hour
    return (if (h < 12) "오전 " else "오후 ") + (if (h % 12 == 0) 12 else h % 12) + ":" + end.minute.toString().padStart(2, '0')
}

private val KEYS = listOf("1", "2", "3", "4", "5", "6", "7", "8", "9", "00", "0", "back")

/**
 * The keypad content (DESIGN.md §5 "Keypad sheet"): title, big `h시간 m분` readout, a note or the
 * reason the value is invalid (accent, and 완료 disabled), quick chips, a 3×4 keypad. Hardware
 * keys: digits, Backspace, Enter (commits when valid), Esc (cancels).
 */
@Composable
fun DurationKeypad(
    state: DurationKeypadState,
    onStateChange: (DurationKeypadState) -> Unit,
    onCancel: () -> Unit,
    onConfirm: (Int) -> Unit,
    modifier: Modifier = Modifier,
    title: String = "직접 정하기",
    chips: List<Int> = DurationKeypadState.DEFAULT_CHIPS,
    note: (Int) -> String = { "${formatEndTime(it)}에 끝나요" },
) {
    val c = DeepOff.colors
    val t = DeepOff.type
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
    val error = state.error
    Column(
        modifier
            .focusRequester(focus)
            .focusable()
            .onKeyEvent { e ->
                if (e.type != KeyEventType.KeyDown) return@onKeyEvent false
                val digit = when (e.key) {
                    Key.Zero, Key.NumPad0 -> "0"; Key.One, Key.NumPad1 -> "1"; Key.Two, Key.NumPad2 -> "2"
                    Key.Three, Key.NumPad3 -> "3"; Key.Four, Key.NumPad4 -> "4"; Key.Five, Key.NumPad5 -> "5"
                    Key.Six, Key.NumPad6 -> "6"; Key.Seven, Key.NumPad7 -> "7"; Key.Eight, Key.NumPad8 -> "8"
                    Key.Nine, Key.NumPad9 -> "9"; else -> null
                }
                when {
                    digit != null -> { onStateChange(state.press(digit)); true }
                    e.key == Key.Backspace -> { onStateChange(state.backspace()); true }
                    e.key == Key.Enter || e.key == Key.NumPadEnter -> { if (state.canConfirm) onConfirm(state.totalMinutes); true }
                    e.key == Key.Escape -> { onCancel(); true }
                    else -> false
                }
            }
            .padding(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(title, style = t.label, color = c.text2)
        Row(
            verticalAlignment = Alignment.Bottom,
            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
        ) {
            val numColour = if (error != null) c.accentText else c.text
            Text("${state.hours}", style = t.heroNumberLarge.tabular(), color = numColour)
            Text("시간", style = t.title, color = c.text2, modifier = Modifier.padding(start = 4.dp, end = 12.dp, bottom = 8.dp))
            Text("${state.minutes}", style = t.heroNumberLarge.tabular(), color = numColour)
            Text("분", style = t.title, color = c.text2, modifier = Modifier.padding(start = 4.dp, bottom = 8.dp))
        }
        Text(
            error ?: note(state.totalMinutes),
            style = t.rowSub,
            color = if (error != null) c.accentText else c.text2,
            textAlign = TextAlign.Center,
            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            chips.forEach { m -> DeepOffChip(formatDuration(m), selected = state.totalMinutes == m, onClick = { onStateChange(state.chip(m)) }) }
        }
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            KEYS.chunked(3).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    row.forEach { k ->
                        Box(
                            Modifier
                                .width(96.dp)
                                .height(56.dp)
                                .clip(DeepOffShapes.Pill)
                                .background(c.tile)
                                .clickable(role = Role.Button) { onStateChange(if (k == "back") state.backspace() else state.press(k)) }
                                .then(if (k == "back") Modifier.semantics { contentDescription = "지우기" } else Modifier),
                            contentAlignment = Alignment.Center,
                        ) {
                            if (k == "back") {
                                Icon(Icons.AutoMirrored.Rounded.Backspace, contentDescription = null, tint = c.text, modifier = Modifier.size(22.dp))
                            } else {
                                Text(k, style = t.h2.tabular(), color = c.text)
                            }
                        }
                    }
                }
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            GlassButton("취소", onCancel, Modifier.weight(1f))
            PrimaryButton("완료", { onConfirm(state.totalMinutes) }, Modifier.weight(1f), enabled = state.canConfirm)
        }
    }
}

/**
 * The keypad as a bottom sheet: radius 40, 8 dp inset from the screen edges, sheet glass.
 * Used for the lock length, the emergency wait (5분–3시간), the daily goal and app goals.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun KeypadSheet(
    initialMinutes: Int,
    onDismiss: () -> Unit,
    onConfirm: (Int) -> Unit,
    title: String = "직접 정하기",
    minMinutes: Int = DurationKeypadState.DEFAULT_MIN,
    maxMinutes: Int = DurationKeypadState.DEFAULT_MAX,
    chips: List<Int> = DurationKeypadState.DEFAULT_CHIPS,
    note: (Int) -> String = { "${formatEndTime(it)}에 끝나요" },
) {
    var state by remember { mutableStateOf(DurationKeypadState.open(initialMinutes, minMinutes, maxMinutes)) }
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
        Box(
            Modifier
                .padding(horizontal = 8.dp)
                .navigationBarsPadding()
                .padding(bottom = 8.dp)
                .glass(glassStyle(solid = true), DeepOffShapes.Sheet),
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Box(Modifier.padding(top = 10.dp).size(40.dp, 5.dp).clip(DeepOffShapes.Pill).background(DeepOff.colors.text3))
                DurationKeypad(
                    state = state,
                    onStateChange = { state = it },
                    onCancel = onDismiss,
                    onConfirm = { onConfirm(it) },
                    title = title,
                    chips = chips,
                    note = note,
                )
            }
        }
    }
}

@Preview(name = "Keypad · valid", widthDp = 400, heightDp = 640)
@Composable
private fun KeypadPreview() = PreviewSurface {
    var s by remember { mutableStateOf(DurationKeypadState.open(85)) }
    Box(Modifier.glass(glassStyle(solid = true), DeepOffShapes.Sheet)) {
        DurationKeypad(s, { s = it }, onCancel = {}, onConfirm = {}, note = { "${formatEndTime(it, LocalTime.of(21, 55))}에 끝나요" })
    }
}

@Preview(name = "Keypad · over the limit", widthDp = 400, heightDp = 640)
@Composable
private fun KeypadErrorPreview() = PreviewSurface {
    val s = DurationKeypadState.open(30).press("1").press("3").press("0").press("0")
    Box(Modifier.glass(glassStyle(solid = true), DeepOffShapes.Sheet)) {
        DurationKeypad(s, {}, onCancel = {}, onConfirm = {})
    }
}

