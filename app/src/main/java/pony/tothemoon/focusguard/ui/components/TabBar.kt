package pony.tothemoon.focusguard.ui.components

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Group
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import pony.tothemoon.focusguard.ui.theme.DeepOff
import pony.tothemoon.focusguard.ui.theme.DeepOffShapes
import pony.tothemoon.focusguard.ui.theme.glass
import pony.tothemoon.focusguard.ui.theme.glassStyle

data class TabItem(val label: String, val icon: ImageVector)

object TabBarDefaults {
    val Tabs = listOf(
        TabItem("홈", Icons.Rounded.Home),
        TabItem("예약", Icons.Rounded.CalendarMonth),
        TabItem("차단", Icons.Rounded.Shield),
        TabItem("친구", Icons.Rounded.Group),
        TabItem("설정", Icons.Rounded.Tune),
    )
    val Height = 64.dp

    /** Bottom padding screens leave for the floating bar (DESIGN.md §5 "Tab bar"). */
    val ContentBottomPadding = 132.dp
}

/**
 * Floating glass tab bar: an icon-only pill (64 high) with a lighter glass indicator that slides
 * under the current tab on the bounce curve, plus a separate round 바로 잠그기 button.
 * It sits 8 dp above the navigation-bar inset. Labels are read by TalkBack.
 */
@Composable
fun FloatingTabBar(
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    onLockNow: () -> Unit,
    modifier: Modifier = Modifier,
    tabs: List<TabItem> = TabBarDefaults.Tabs,
) {
    val c = DeepOff.colors
    val haptics = LocalHapticFeedback.current
    Row(
        modifier
            .fillMaxWidth()
            .windowInsetsPadding(WindowInsets.navigationBars)
            .padding(start = 16.dp, end = 16.dp, bottom = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BoxWithConstraints(
            Modifier
                .weight(1f)
                .height(TabBarDefaults.Height)
                .glass(glassStyle(), DeepOffShapes.Pill)
                .padding(6.dp),
        ) {
            val w = maxWidth / tabs.size.coerceAtLeast(1)
            val safe = selectedIndex.coerceIn(-1, tabs.size - 1)
            if (safe >= 0) {
                val x by animateDpAsState(w * safe, DeepOff.motion.switch(), label = "tab")
                Box(
                    Modifier
                        .offset(x = x)
                        .width(w)
                        .fillMaxHeight()
                        .glass(glassStyle(raised = true), DeepOffShapes.Pill, shadow = false),
                )
            }
            Row(Modifier.fillMaxSize().selectableGroup()) {
                tabs.forEachIndexed { i, tab ->
                    val selected = i == safe
                    Box(
                        Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .selectable(selected, interactionSource = remember { MutableInteractionSource() }, indication = null, role = Role.Tab) {
                                if (!selected) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onSelect(i)
                            }
                            .semantics { contentDescription = tab.label },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(tab.icon, contentDescription = null, tint = if (selected) c.text else c.text2, modifier = Modifier.size(24.dp))
                    }
                }
            }
        }
        RoundGlassButton(Icons.Rounded.Lock, "바로 잠그기", onLockNow, size = TabBarDefaults.Height)
    }
}

@Preview(name = "Tab bar", widthDp = 390)
@Composable
private fun TabBarPreview() = PreviewSurface {
    var sel by remember { mutableIntStateOf(0) }
    FloatingTabBar(sel, { sel = it }, onLockNow = {})
}
