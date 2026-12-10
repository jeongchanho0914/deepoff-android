package pony.tothemoon.focusguard.ui.screens

import androidx.compose.animation.Crossfade
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import pony.tothemoon.core.safety.EmergencyUnlockState
import pony.tothemoon.focusguard.ui.components.GlassButton
import pony.tothemoon.focusguard.ui.components.PrimaryButton
import pony.tothemoon.focusguard.ui.components.character.Character
import pony.tothemoon.focusguard.ui.components.formatDuration
import pony.tothemoon.focusguard.ui.screens.model.AlwaysOpen
import pony.tothemoon.focusguard.ui.screens.model.EmergencyControl
import pony.tothemoon.focusguard.ui.screens.model.LockOverlayDisplay
import pony.tothemoon.focusguard.ui.theme.DeepOff
import pony.tothemoon.focusguard.ui.theme.GlassBackdrop

/** What the lock screen shows; the service fills it from the timer, settings and today's use. */
data class LockScreenModel(
    val characterVariant: Int,
    val remainingMs: Long,
    val totalMs: Long,
    val endClock: String,
    val line: String,
    val control: EmergencyControl,
    val waitMinutes: Int,
    val emergency: EmergencyUnlockState,
    /** Today's per-hour minutes (24), or null when usage access is off. */
    val hourly: List<Int>?,
    val todayMinutes: Int,
    /** Today minus yesterday at the same time (negative = less), or null. */
    val vsYesterdayMinutes: Int?,
    val openApps: List<SheetApp>,
    val nowHour: Int,
)

/**
 * The lock overlay (lock.html) and the emergency wait (emergency-wait.html) as one screen that
 * crossfades between them. 긴급전화 · 전화 · 알람 are on both, always.
 */
@Composable
fun LockOverlayScreen(
    model: LockScreenModel,
    onAlwaysOpen: (AlwaysOpen) -> Unit,
    onOpenApp: (String) -> Unit,
    onBeginWait: () -> Unit,
    onCancelWait: () -> Unit,
    onUnlock: () -> Unit,
    banner: @Composable () -> Unit = {},
) {
    GlassBackdrop(Modifier.fillMaxSize()) {
        Crossfade(model.emergency is EmergencyUnlockState.Idle, label = "lock_wait") { idle ->
            if (idle) LockFace(model, onAlwaysOpen, onOpenApp, onBeginWait, banner)
            else WaitFace(model, onAlwaysOpen, onCancelWait, onUnlock)
        }
    }
}

@Composable
private fun TopChips(left: String, right: String) {
    Row(Modifier.fillMaxWidth().padding(bottom = 18.dp), horizontalArrangement = Arrangement.SpaceBetween) {
        InfoChip(left, large = true)
        InfoChip(right, large = true)
    }
}

@Composable
private fun LockFace(
    m: LockScreenModel,
    onAlwaysOpen: (AlwaysOpen) -> Unit,
    onOpenApp: (String) -> Unit,
    onBeginWait: () -> Unit,
    banner: @Composable () -> Unit,
) {
    val c = DeepOff.colors
    BoxWithConstraints(
        Modifier.fillMaxSize()
            .windowInsetsPadding(WindowInsets.statusBars).windowInsetsPadding(WindowInsets.navigationBars),
    ) {
    Column(
        Modifier.verticalScroll(rememberScrollState()).heightIn(min = maxHeight)
            .padding(horizontal = ScreenSide, vertical = 14.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        TopChips("집중 잠금", "${m.endClock}까지")
        banner()
        HeroGlass(padding = PaddingValues(start = 20.dp, end = 20.dp, top = 22.dp, bottom = 22.dp)) {
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                MockCharacter(m.characterVariant, box = 128.dp, live = true)
                BigClock(LockOverlayDisplay.countdown(m.remainingMs), Modifier.padding(top = 8.dp))
                Text("${m.endClock}에 끝나요", style = DeepOff.type.body, color = c.text2, modifier = Modifier.padding(top = 8.dp))
                ProgressLine(m.remainingMs.toFloat() / m.totalMs.coerceAtLeast(1L), Modifier.padding(top = 18.dp).widthIn(max = 280.dp))
                if (m.hourly != null) UsageMini(m)
                Caption(m.line.ifBlank { "화면을 건드리면 눈이 따라와요" }, center = true, modifier = Modifier.padding(top = 12.dp))
            }
        }
        if (m.openApps.isNotEmpty()) {
            Row(
                Modifier.padding(top = 16.dp).horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                m.openApps.forEach { app ->
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.clip(RoundedCornerShape(16.dp)).clickable { onOpenApp(app.packageName) }
                            .semantics(mergeDescendants = true) { contentDescription = "${app.label} 열기" }.padding(4.dp),
                    ) {
                        AppIcon(app.packageName, app.label, size = 48.dp)
                        Text(app.label, style = DeepOff.type.caption.copy(fontSize = 11.sp), color = c.text2, maxLines = 1, modifier = Modifier.padding(top = 4.dp))
                    }
                }
            }
        }
        Spacer(Modifier.weight(1f).heightIn(min = 22.dp))
        AlwaysOpenRow(AlwaysOpen.entries, onAlwaysOpen)
        Spacer(Modifier.height(14.dp))
        when (val ctl = m.control) {
            is EmergencyControl.Hold -> HoldButton(ctl.label, ctl.holdMs, onBeginWait, holdingLabel = "계속 누르세요…", doneLabel = "기다림을 시작해요")
            is EmergencyControl.Off -> Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(ctl.line, style = DeepOff.type.body.copy(fontWeight = FontWeight.SemiBold), color = c.text2)
                Text(ctl.hint, style = DeepOff.type.caption, color = c.text3)
            }
        }
    }
    }
}

/** `.lockv .big`: the 64 sp countdown, SemiBold like the mockup. */
@Composable
private fun BigClock(text: String, modifier: Modifier = Modifier) {
    Text(
        text,
        style = DeepOff.type.timer.copy(fontSize = 64.sp, fontWeight = FontWeight.SemiBold, letterSpacing = (-0.05).em),
        color = DeepOff.colors.text,
        modifier = modifier.semantics { liveRegion = LiveRegionMode.Polite },
    )
}

/** `.usage`: today's total big, the change against yesterday at this hour, per-hour bars and the 0–24 axis. */
@Composable
private fun UsageMini(m: LockScreenModel) {
    val c = DeepOff.colors
    val hourly = m.hourly ?: return
    Column(
        Modifier.fillMaxWidth().padding(top = 16.dp).clip(RoundedCornerShape(26.dp))
            .background(if (c.isDark) c.ink.copy(alpha = 0.22f) else Color.White.copy(alpha = 0.42f))
            .padding(start = 14.dp, end = 14.dp, top = 12.dp, bottom = 10.dp),
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom) {
            Column(Modifier.weight(1f)) {
                Text("오늘 화면 시간", style = DeepOff.type.caption.copy(fontSize = 12.sp), color = c.text3)
                Text(
                    formatDuration(m.todayMinutes),
                    style = DeepOff.type.title.copy(fontSize = 24.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.04).em),
                    color = c.text,
                )
            }
            m.vsYesterdayMinutes?.let { d ->
                Text(
                    buildAnnotatedString {
                        append(if (d == 0) "어제 이맘때와 " else "어제 이맘때보다 ")
                        withStyle(SpanStyle(color = c.text, fontWeight = FontWeight.SemiBold)) {
                            append(
                                when {
                                    d < 0 -> "${formatDuration(-d)} 적어요"
                                    d > 0 -> "${formatDuration(d)} 많아요"
                                    else -> "같아요"
                                },
                            )
                        }
                    },
                    style = DeepOff.type.caption.copy(fontSize = 12.sp), color = c.text3, textAlign = TextAlign.End,
                    modifier = Modifier.padding(start = 10.dp),
                )
            }
        }
        Canvas(Modifier.fillMaxWidth().height(64.dp).padding(top = 8.dp)) {
            val n = 24
            val step = size.width / n
            val bw = step * 0.62f
            val maxV = maxOf(30, hourly.maxOrNull() ?: 0).toFloat()
            for (i in 0 until n) {
                val x = i * step + (step - bw) / 2
                if (i > m.nowHour) {
                    // Hours still to come: a short flat dash (`.u-f`).
                    drawRoundRect(c.text.copy(alpha = 0.18f), Offset(x, size.height - 3.dp.toPx()), Size(bw, 3.dp.toPx()), CornerRadius(1.5.dp.toPx()))
                } else {
                    val v = hourly.getOrElse(i) { 0 }
                    val h = maxOf(3.dp.toPx(), (size.height - 3.dp.toPx()) * (v / maxV))
                    drawRoundRect(
                        if (i == m.nowHour) c.accent else c.text.copy(alpha = 0.5f),
                        Offset(x, size.height - h), Size(bw, h), CornerRadius(bw / 2),
                    )
                }
            }
        }
        Row(Modifier.fillMaxWidth().padding(top = 4.dp), horizontalArrangement = Arrangement.SpaceBetween) {
            listOf("0시", "6", "12", "18", "24").forEach { Text(it, style = DeepOff.type.caption.copy(fontSize = 10.sp), color = c.text3) }
        }
    }
}

@Composable
private fun WaitFace(m: LockScreenModel, onAlwaysOpen: (AlwaysOpen) -> Unit, onCancelWait: () -> Unit, onUnlock: () -> Unit) {
    val c = DeepOff.colors
    val w = LockOverlayDisplay.waitScreen(m.emergency, m.waitMinutes, m.remainingMs, m.endClock)
    val waitLeft = ((m.emergency as? EmergencyUnlockState.Waiting)?.remainingMs ?: 0L).toFloat() /
        (m.waitMinutes * 60_000L).coerceAtLeast(1L)
    BoxWithConstraints(
        Modifier.fillMaxSize()
            .windowInsetsPadding(WindowInsets.statusBars).windowInsetsPadding(WindowInsets.navigationBars),
    ) {
    // Fills the screen so the buttons sit at the bottom (`.spacer`), and still scrolls on short screens.
    Column(
        Modifier.verticalScroll(rememberScrollState()).heightIn(min = maxHeight)
            .padding(horizontal = ScreenSide, vertical = 14.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        TopChips("긴급 해제 대기", w.chip)
        // `.herog`: the sleeping character, the countdown, when it opens, the time left as a line.
        HeroGlass(padding = PaddingValues(start = 20.dp, end = 20.dp, top = 22.dp, bottom = 26.dp)) {
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                MockCharacter(m.characterVariant, box = 128.dp, live = true, sleeping = !w.ready)
                BigClock(w.clock, Modifier.padding(top = 8.dp))
                Text(w.line, style = DeepOff.type.body, color = c.text2, modifier = Modifier.padding(top = 8.dp))
                ProgressLine(waitLeft, Modifier.padding(top = 18.dp).widthIn(max = 280.dp))
                Caption(
                    if (w.ready) "지금 풀면 이번 잠금은 지키지 못한 걸로 남아요" else "기다리는 동안에도 긴급전화·전화·알람은 그대로 쓸 수 있어요",
                    center = true, modifier = Modifier.padding(top = 14.dp).widthIn(max = 260.dp),
                )
            }
        }
        Spacer(Modifier.weight(1f).heightIn(min = 24.dp))
        AlwaysOpenRow(AlwaysOpen.entries, onAlwaysOpen)
        Spacer(Modifier.height(14.dp))
        if (w.ready) {
            GlassButton("계속 집중하기", onCancelWait, Modifier.fillMaxWidth())
            Spacer(Modifier.height(10.dp))
            PrimaryButton(w.action, onUnlock, Modifier.fillMaxWidth())
        } else {
            PrimaryButton(w.action, onCancelWait, Modifier.fillMaxWidth())
        }
    }
}
}
