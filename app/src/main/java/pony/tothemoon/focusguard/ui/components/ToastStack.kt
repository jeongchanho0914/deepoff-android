package pony.tothemoon.focusguard.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import kotlinx.coroutines.launch
import pony.tothemoon.focusguard.ui.theme.DeepOff
import pony.tothemoon.focusguard.ui.theme.DeepOffShapes
import pony.tothemoon.focusguard.ui.theme.glass
import pony.tothemoon.focusguard.ui.theme.glassStyle

/** One toast. [action] changes the text to [doneTitle]/[doneBody] when tapped. */
data class ToastItem(
    val id: Long,
    val title: String,
    val body: String,
    val mark: String = "",
    val action: String? = null,
    val doneTitle: String = "처리했어요",
    val doneBody: String = "",
)

/**
 * Toast stack (DESIGN.md §5, bencho toast-stack): newest in front; collapsed, three show with a
 * 14 dp peek and scale `1 − 0.05k`; a tap opens them into a list with a 10 dp gap. One spring
 * (stiffness 380, damping 34) for every move; dismiss slides 60 dp right and fades in 220 ms.
 * Collapsed back toasts are hidden from TalkBack and dimmer.
 */
@Composable
fun ToastStack(
    items: List<ToastItem>,
    onDismiss: (ToastItem) -> Unit,
    modifier: Modifier = Modifier,
    onAction: (ToastItem) -> Unit = {},
    emptyText: String = "아직 아무것도 없어요",
) {
    val c = DeepOff.colors
    val motion = DeepOff.motion
    var open by remember { mutableStateOf(false) }
    val done = remember { mutableStateListOf<Long>() }
    val n = items.size
    val height by animateFloatAsState(ToastStackMath.height(n, open), motion.toastSpring(), label = "toastHeight")

    if (n == 0) {
        Box(modifier.fillMaxWidth().height(ToastStackMath.EMPTY_HEIGHT.dp), contentAlignment = Alignment.Center) {
            Text(emptyText, style = DeepOff.type.rowSub, color = c.text3)
        }
        return
    }
    Box(
        modifier
            .fillMaxWidth()
            .height(height.dp)
            .clickable(remember { MutableInteractionSource() }, indication = null, role = Role.Button) { open = !open }
            .semantics { stateDescription = if (open) "펼침" else "접힘" },
    ) {
        items.forEachIndexed { k, item ->
            key(item.id) {
                val place = ToastStackMath.place(k, n, open)
                val y = remember { Animatable(place.y + 24f) }
                val alpha = remember { Animatable(0f) }
                val x = remember { Animatable(0f) }
                val scale by animateFloatAsState(place.scale, motion.toastSpring(), label = "toastScale")
                val scope = rememberCoroutineScope()
                LaunchedEffect(place.y) { y.animateTo(place.y, motion.toastSpring()) }
                LaunchedEffect(place.alpha) { alpha.animateTo(place.alpha, motion.toastSpring()) }
                val hidden = !open && k > 0
                val isDone = item.id in done
                Row(
                    Modifier
                        .zIndex((ToastStackMath.SHOWN + 1 - k).toFloat())
                        .fillMaxWidth()
                        .height(ToastStackMath.HEIGHT.dp)
                        .graphicsLayer {
                            translationY = y.value.dp.toPx()
                            translationX = x.value.dp.toPx()
                            this.alpha = alpha.value
                            scaleX = scale
                            scaleY = scale
                        }
                        .glass(glassStyle(raised = k == 0 || open, solid = true), DeepOffShapes.Pill)
                        .then(if (k > 0 && !open) Modifier.background(c.paper.copy(alpha = 0.045f), DeepOffShapes.Pill) else Modifier)
                        .then(if (hidden) Modifier.clearAndSetSemantics { } else Modifier)
                        .padding(start = 10.dp, end = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Box(Modifier.size(44.dp).clip(CircleShape).background(c.tile2), contentAlignment = Alignment.Center) {
                        Text(item.mark, style = DeepOff.type.label, color = c.text)
                    }
                    Column(Modifier.weight(1f)) {
                        Text(if (isDone) item.doneTitle else item.title, style = DeepOff.type.label, color = c.text, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        val body = if (isDone) item.doneBody else item.body
                        if (body.isNotEmpty()) Text(body, style = DeepOff.type.caption, color = c.text2, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    if (item.action != null && !isDone && !hidden) {
                        Text(
                            item.action,
                            style = DeepOff.type.label,
                            color = c.accentText,
                            modifier = Modifier
                                .clip(DeepOffShapes.Pill)
                                .clickable(role = Role.Button) {
                                    done += item.id
                                    onAction(item)
                                }
                                .padding(horizontal = 10.dp, vertical = 12.dp),
                        )
                    }
                    if (!hidden) {
                        Box(
                            Modifier
                                .size(44.dp)
                                .clip(CircleShape)
                                .clickable(role = Role.Button) {
                                    scope.launch {
                                        launch { x.animateTo(60f, motion.toastExit()) }
                                        alpha.animateTo(0f, motion.toastExit())
                                        onDismiss(item)
                                    }
                                }
                                .semantics { contentDescription = "지우기" },
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(Icons.Rounded.Close, contentDescription = null, tint = c.text3, modifier = Modifier.size(18.dp))
                        }
                    }
                }
            }
        }
    }
}

@Preview(name = "Toast stack", widthDp = 390, heightDp = 260)
@Composable
private fun ToastStackPreview() = PreviewSurface {
    val items = remember {
        mutableStateListOf(
            ToastItem(3, "유튜브 쇼츠를 막았어요", "오후 9:41 · 3번째", "▶", action = "괜찮아요"),
            ToastItem(2, "인스타그램 릴스를 막았어요", "오후 9:12", "◎"),
            ToastItem(1, "틱톡을 막았어요", "오후 8:55", "♪"),
        )
    }
    ToastStack(items, onDismiss = { items.remove(it) })
}
