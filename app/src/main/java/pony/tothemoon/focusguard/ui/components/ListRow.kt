package pony.tothemoon.focusguard.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Timer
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.selection.toggleable
import pony.tothemoon.focusguard.ui.theme.DeepOff
import pony.tothemoon.focusguard.ui.theme.DeepOffShapes
import pony.tothemoon.focusguard.ui.theme.GlassSurface

/** What sits at the right end of a [ListRow]. */
sealed interface RowTrailing {
    data object None : RowTrailing
    data object Chevron : RowTrailing
    data object Check : RowTrailing
    data class Switch(val checked: Boolean, val onCheckedChange: (Boolean) -> Unit) : RowTrailing
}

/**
 * A glass group of rows (radius 32), optionally with a bold 21 px group title above it
 * (DESIGN.md §5 "List row", Toss TDS ListRow/List). Put [ListDivider] between rows.
 */
@Composable
fun ListGroup(modifier: Modifier = Modifier, title: String? = null, content: @Composable ColumnScope.() -> Unit) {
    Column(modifier) {
        if (title != null) {
            Text(
                title,
                style = DeepOff.type.groupTitle,
                color = DeepOff.colors.text,
                modifier = Modifier.padding(start = 4.dp, bottom = 10.dp).semantics { heading() },
            )
        }
        GlassSurface(Modifier.fillMaxWidth(), shape = DeepOffShapes.ListGroup, raised = true) {
            Column(Modifier.padding(vertical = 4.dp), content = content)
        }
    }
}

/** Hairline between rows, inset past the icon tile (18 + 40 + 14). */
@Composable
fun ListDivider(inset: Boolean = true) {
    Box(
        Modifier
            .padding(start = if (inset) 72.dp else 18.dp, end = 18.dp)
            .fillMaxWidth()
            .height(1.dp)
            .background(DeepOff.colors.hairline),
    )
}

/** 40×40 squircle icon tile (radius 14); the first row's may be filled with paper. */
@Composable
fun RowIconTile(icon: ImageVector, modifier: Modifier = Modifier, filled: Boolean = false) {
    val c = DeepOff.colors
    Box(
        modifier
            .size(40.dp)
            .clip(DeepOffShapes.IconTile)
            .background(if (filled) c.paper else c.tile2),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = null, tint = if (filled) c.ink else c.text, modifier = Modifier.size(22.dp))
    }
}

/**
 * Settings row: min height 60, padding 10/18, gap 14 — icon tile, title 16/600 + sub, value
 * (text-2 15/600), then a chevron, a check or a switch. A switch row toggles on tap anywhere.
 * [below] stacks a control under the header (`.row.col`, e.g. the wait-time segment).
 */
@Composable
fun ListRow(
    title: String,
    modifier: Modifier = Modifier,
    sub: String? = null,
    icon: (@Composable () -> Unit)? = null,
    value: String? = null,
    trailing: RowTrailing = RowTrailing.None,
    onClick: (() -> Unit)? = null,
    below: (@Composable () -> Unit)? = null,
) {
    val c = DeepOff.colors
    val interaction = when {
        trailing is RowTrailing.Switch -> Modifier.toggleable(trailing.checked, role = Role.Switch, onValueChange = trailing.onCheckedChange)
        onClick != null -> Modifier.clickable(role = Role.Button, onClick = onClick)
        else -> Modifier
    }
    Column(
        modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 60.dp)
            .then(interaction)
            .padding(horizontal = 18.dp, vertical = 10.dp),
    ) {
        Row(
            Modifier.fillMaxWidth().defaultMinSize(minHeight = 40.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            icon?.invoke()
            Column(Modifier.weight(1f)) {
                Text(title, style = DeepOff.type.rowTitle, color = c.text, maxLines = 2, overflow = TextOverflow.Ellipsis)
                if (sub != null) Text(sub, style = DeepOff.type.rowSub, color = c.textSettings)
            }
            if (value != null) Text(value, style = DeepOff.type.value, color = c.text2)
            when (trailing) {
                RowTrailing.None -> Unit
                RowTrailing.Chevron -> Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, tint = c.text3, modifier = Modifier.size(18.dp))
                RowTrailing.Check -> Icon(Icons.Rounded.Check, null, tint = c.accentText, modifier = Modifier.size(20.dp))
                is RowTrailing.Switch -> DeepOffSwitch(trailing.checked, onCheckedChange = null)
            }
        }
        if (below != null) {
            Spacer(Modifier.height(10.dp))
            below()
        }
    }
}

@Preview(name = "List group · settings", widthDp = 390)
@Composable
private fun ListGroupPreview() = PreviewSurface {
    var emer by remember { mutableStateOf(true) }
    ListGroup(title = "잠금") {
        ListRow(
            "긴급 해제 사용",
            sub = "길게 누르면 기다린 뒤 풀려요",
            icon = { RowIconTile(Icons.Rounded.Lock, filled = true) },
            trailing = RowTrailing.Switch(emer) { emer = it },
            below = if (emer) ({ SegmentedControl(listOf("10분", "30분", "60분", "직접"), 1, {}) }) else null,
        )
        ListDivider()
        ListRow("사용 목표", icon = { RowIconTile(Icons.Rounded.Timer) }, value = "3시간", trailing = RowTrailing.Chevron, onClick = {})
        ListDivider()
        ListRow("색 테마", icon = { RowIconTile(Icons.Rounded.Palette) }, value = "버밀리언", trailing = RowTrailing.Chevron, onClick = {})
        ListDivider()
        ListRow("어둡게", icon = { RowIconTile(Icons.Rounded.DarkMode) }, trailing = RowTrailing.Check, onClick = {})
    }
}
