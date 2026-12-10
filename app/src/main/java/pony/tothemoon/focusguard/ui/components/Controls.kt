package pony.tothemoon.focusguard.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Lock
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
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selectableGroup
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import pony.tothemoon.focusguard.ui.theme.DeepOff
import pony.tothemoon.focusguard.ui.theme.DeepOffShapes
import pony.tothemoon.focusguard.ui.theme.MotionTokens
import pony.tothemoon.focusguard.ui.theme.PaletteId
import pony.tothemoon.focusguard.ui.theme.glass
import pony.tothemoon.focusguard.ui.theme.glassStyle

/** Press feedback: scale .97 over 160 ms (DESIGN.md §4). */
@Composable
internal fun Modifier.pressScale(interaction: MutableInteractionSource): Modifier {
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) MotionTokens.PRESS_SCALE else 1f, DeepOff.motion.press(), label = "press")
    return graphicsLayer { scaleX = scale; scaleY = scale }
}

/** The one accent button: pill, 56 high, text on accent (black, or white for Blue). */
@Composable
fun PrimaryButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true) {
    val c = DeepOff.colors
    val interaction = remember { MutableInteractionSource() }
    Box(
        modifier
            .pressScale(interaction)
            .defaultMinSize(minHeight = 56.dp)
            .shadow(if (enabled) 12.dp else 0.dp, DeepOffShapes.Pill, ambientColor = c.accent, spotColor = c.accent)
            .clip(DeepOffShapes.Pill)
            .background(if (enabled) c.accent else c.tile2)
            .clickable(interaction, indication = null, enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = 24.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, style = DeepOff.type.rowTitle, color = if (enabled) c.onAccent else c.text3, textAlign = TextAlign.Center)
    }
}

/** A text-only action (`.btn.text`: 취소 in the wheel sheet): 48 dp tall, secondary ink, medium weight. */
@Composable
fun TextActionButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Box(
        modifier
            .defaultMinSize(minHeight = 48.dp)
            .clip(DeepOffShapes.Pill)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 16.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, style = DeepOff.type.rowTitle.copy(fontSize = 15.sp, fontWeight = FontWeight.Medium), color = DeepOff.colors.text2)
    }
}

/** A quiet glass pill button (취소, secondary actions). */
@Composable
fun GlassButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true) {
    val interaction = remember { MutableInteractionSource() }
    Box(
        modifier
            .pressScale(interaction)
            .defaultMinSize(minHeight = 56.dp)
            .glass(glassStyle(raised = true), DeepOffShapes.Pill, shadow = false)
            .clickable(interaction, indication = null, enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = 24.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, style = DeepOff.type.rowTitle, color = if (enabled) DeepOff.colors.text else DeepOff.colors.text3)
    }
}

/** Round glass icon button `cbtn`: 48 (xl = 56). */
@Composable
fun RoundGlassButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 48.dp,
) {
    val interaction = remember { MutableInteractionSource() }
    Box(
        modifier
            .pressScale(interaction)
            .size(size)
            .glass(glassStyle(raised = true), CircleShape)
            .clickable(interaction, indication = null, role = Role.Button, onClick = onClick)
            .semantics { this.contentDescription = contentDescription },
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = null, tint = DeepOff.colors.text, modifier = Modifier.size(if (size >= 56.dp) 22.dp else 20.dp))
    }
}

/**
 * Pill segment with a sliding glass thumb (`지금 | 이번 주`, `10분 · 30분 · 60분 · 직접`).
 * The thumb slides on the bounce curve; a light haptic tick on change.
 */
@Composable
fun SegmentedControl(
    items: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val c = DeepOff.colors
    val haptics = LocalHapticFeedback.current
    val safe = selectedIndex.coerceIn(0, (items.size - 1).coerceAtLeast(0))
    BoxWithConstraints(
        modifier
            .fillMaxWidth()
            .height(48.dp)
            .glass(glassStyle(), DeepOffShapes.Pill, shadow = false)
            .padding(4.dp),
    ) {
        if (items.isEmpty()) return@BoxWithConstraints
        val w = maxWidth / items.size
        val x by animateDpAsState(w * safe, DeepOff.motion.switch(), label = "segment")
        Box(
            Modifier
                .offset(x = x)
                .width(w)
                .fillMaxHeight()
                .glass(glassStyle(raised = true), DeepOffShapes.Pill, shadow = false),
        )
        Row(Modifier.fillMaxSize().semantics { selectableGroup() }) {
            items.forEachIndexed { i, label ->
                val selected = i == safe
                Box(
                    Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .selectable(
                            selected = selected,
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            role = Role.Tab,
                        ) {
                            if (i != safe) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onSelect(i)
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(label, style = DeepOff.type.label, color = if (selected) c.text else c.text2)
                }
            }
        }
    }
}

/** Choice chip (time presets, quick durations): pill, ≥44 touch target, selected = accent outline. */
@Composable
fun DeepOffChip(label: String, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val c = DeepOff.colors
    val haptics = LocalHapticFeedback.current
    val interaction = remember { MutableInteractionSource() }
    val outline by animateColorAsState(if (selected) c.accentText else Color.Transparent, DeepOff.motion.colour(), label = "chip")
    Box(
        modifier
            .pressScale(interaction)
            .defaultMinSize(minHeight = 44.dp, minWidth = 44.dp)
            .glass(glassStyle(raised = selected), DeepOffShapes.Pill, shadow = false)
            .border(1.5.dp, outline, DeepOffShapes.Pill)
            .selectable(selected, interactionSource = interaction, indication = null, role = Role.RadioButton) {
                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onClick()
            }
            .padding(horizontal = 16.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(label, style = DeepOff.type.label, color = if (selected) c.text else c.text2)
    }
}

/** Static time chip in list cards (`오전 9:00`). */
@Composable
fun TimeChip(text: String, modifier: Modifier = Modifier) {
    Box(
        modifier
            .clip(DeepOffShapes.Pill)
            .background(DeepOff.colors.tile2)
            .padding(horizontal = 12.dp, vertical = 6.dp),
    ) {
        Text(text, style = DeepOff.type.label, color = DeepOff.colors.text)
    }
}

/** Switch: 52×32 track, 26 knob, accent when on, knob slides on the bounce curve (260 ms). */
@Composable
fun DeepOffSwitch(checked: Boolean, onCheckedChange: ((Boolean) -> Unit)?, modifier: Modifier = Modifier) {
    val c = DeepOff.colors
    val track by animateColorAsState(if (checked) c.accent else c.tile2, DeepOff.motion.colour(), label = "track")
    val x by animateDpAsState(if (checked) 23.dp else 3.dp, DeepOff.motion.switch(), label = "knob")
    Box(
        modifier
            .size(52.dp, 32.dp)
            .clip(DeepOffShapes.Pill)
            .background(track)
            .border(1.dp, if (checked) Color.Transparent else c.hairline, DeepOffShapes.Pill)
            .then(
                if (onCheckedChange != null) {
                    Modifier.toggleable(checked, role = Role.Switch, onValueChange = onCheckedChange)
                } else {
                    Modifier
                },
            ),
    ) {
        Box(
            Modifier
                .offset(x = x, y = 3.dp)
                .size(26.dp)
                .shadow(3.dp, CircleShape)
                .background(if (c.isDark) c.paper else Color.White, CircleShape),
        )
    }
}

@Preview(name = "Controls · vermillion dark", widthDp = 380)
@Composable
private fun ControlsPreview() = PreviewSurface {
    var seg by remember { mutableIntStateOf(1) }
    var chip by remember { mutableIntStateOf(0) }
    var on by remember { mutableStateOf(true) }
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        PrimaryButton("지금 잠그기", onClick = {}, modifier = Modifier.fillMaxWidth())
        GlassButton("취소", onClick = {}, modifier = Modifier.fillMaxWidth())
        SegmentedControl(listOf("10분", "30분", "60분", "직접"), seg, { seg = it })
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            listOf("30분", "1시간", "2시간").forEachIndexed { i, s -> DeepOffChip(s, chip == i, { chip = i }) }
            TimeChip("오전 9:00")
        }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            DeepOffSwitch(on, { on = it })
            DeepOffSwitch(false, {})
            RoundGlassButton(Icons.Rounded.Lock, "바로 잠그기", {})
        }
    }
}

@Preview(name = "Controls · blue light", widthDp = 380)
@Composable
private fun ControlsBluePreview() = PreviewSurface(palette = PaletteId.BLUE, dark = false) {
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        PrimaryButton("지금 잠그기", onClick = {}, modifier = Modifier.fillMaxWidth())
        SegmentedControl(listOf("숏폼", "열어 둘 앱"), 0, {})
        DeepOffSwitch(true, {})
    }
}
