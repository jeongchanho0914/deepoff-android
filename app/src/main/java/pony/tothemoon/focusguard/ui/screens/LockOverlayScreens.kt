package pony.tothemoon.focusguard.ui.screens

import androidx.compose.animation.Crossfade
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState())
            .windowInsetsPadding(WindowInsets.statusBars).windowInsetsPadding(WindowInsets.navigationBars)
            .padding(horizontal = ScreenSide, vertical = 14.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        TopChips("집중 잠금", "${m.endClock}까지")
        banner()
        HeroGlass(padding = PaddingValues(start = 20.dp, end = 20.dp, top = 22.dp, bottom = 20.dp)) {
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                Character(m.characterVariant, size = 112.dp, live = true)
                Text(
                    LockOverlayDisplay.countdown(m.remainingMs),
                    style = DeepOff.type.timer.copy(fontSize = 64.sp, letterSpacing = (-0.04).em),
                    color = c.text,
                    modifier = Modifier.padding(top = 14.dp).semantics { liveRegion = LiveRegionMode.Polite },
                )
                Text("${m.endClock}에 끝나요", style = DeepOff.type.body, color = c.text2)
                Text(m.line, style = DeepOff.type.body.copy(fontWeight = FontWeight.SemiBold), color = c.text, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 14.dp))
                ProgressLine(1f - m.remainingMs.toFloat() / m.totalMs.coerceAtLeast(1L), Modifier.padding(top = 16.dp, start = 24.dp, end = 24.dp))
                if (m.hourly != null) UsageMini(m)
            }
        }
        Text("화면을 건드리면 눈이 따라와요", style = DeepOff.type.caption, color = c.text3, modifier = Modifier.padding(top = 10.dp))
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
        Spacer(Modifier.height(22.dp))
        AlwaysOpenRow(AlwaysOpen.entries, onAlwaysOpen)
        Spacer(Modifier.height(22.dp))
        when (val ctl = m.control) {
            is EmergencyControl.Hold -> HoldButton(ctl.label, ctl.holdMs, onBeginWait, holdingLabel = "계속 누르세요…", doneLabel = "기다림을 시작해요")
            is EmergencyControl.Off -> Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(ctl.line, style = DeepOff.type.body.copy(fontWeight = FontWeight.SemiBold), color = c.text2)
                Text(ctl.hint, style = DeepOff.type.caption, color = c.text3)
            }
        }
    }
}

@Composable
private fun UsageMini(m: LockScreenModel) {
    val c = DeepOff.colors
    val hourly = m.hourly ?: return
    Column(
        Modifier.fillMaxWidth().padding(top = 18.dp).clip(RoundedCornerShape(22.dp))
            .background(if (c.isDark) c.paper.copy(alpha = 0.06f) else c.ink.copy(alpha = 0.04f)).padding(14.dp),
    ) {
        Row(verticalAlignment = Alignment.Bottom) {
            Text(
                buildAnnotatedString {
                    append("오늘 화면 시간 ")
                    withStyle(SpanStyle(color = c.text, fontWeight = FontWeight.Bold)) { append(formatDuration(m.todayMinutes)) }
                },
                style = DeepOff.type.label.copy(fontWeight = FontWeight.Medium), color = c.text2, modifier = Modifier.weight(1f),
            )
        }
        m.vsYesterdayMinutes?.let { d ->
            Text(
                when {
                    d < 0 -> "어제 이맘때보다 ${formatDuration(-d)} 적어요"
                    d > 0 -> "어제 이맘때보다 ${formatDuration(d)} 많아요"
                    else -> "어제 이맘때와 같아요"
                },
                style = DeepOff.type.caption, color = if (d < 0) c.accentText else c.text3, modifier = Modifier.padding(top = 2.dp),
            )
        }
        Canvas(Modifier.fillMaxWidth().height(40.dp).padding(top = 10.dp)) {
            val n = 24
            val step = size.width / n
            val bw = step * 0.55f
            val maxV = maxOf(20, hourly.maxOrNull() ?: 0).toFloat()
            for (i in 0 until n) {
                val v = hourly.getOrElse(i) { 0 }
                val h = maxOf(2.dp.toPx(), size.height * (v / maxV))
                drawRoundRect(
                    if (i == m.nowHour) c.accent else c.text.copy(alpha = if (i > m.nowHour) 0.15f else 0.7f),
                    Offset(i * step + (step - bw) / 2, size.height - h), Size(bw, h), CornerRadius(bw / 2),
                )
            }
        }
    }
}

@Composable
private fun WaitFace(m: LockScreenModel, onAlwaysOpen: (AlwaysOpen) -> Unit, onCancelWait: () -> Unit, onUnlock: () -> Unit) {
    val c = DeepOff.colors
    val w = LockOverlayDisplay.waitScreen(m.emergency, m.waitMinutes)
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState())
            .windowInsetsPadding(WindowInsets.statusBars).windowInsetsPadding(WindowInsets.navigationBars)
            .padding(horizontal = ScreenSide, vertical = 14.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        TopChips("긴급 해제 대기", w.chip)
        Spacer(Modifier.height(24.dp))
        Character(m.characterVariant, size = 150.dp, live = true, sleeping = !w.ready)
        Text(
            w.clock,
            style = DeepOff.type.timer.copy(fontSize = 64.sp, letterSpacing = (-0.04).em),
            color = c.text, modifier = Modifier.padding(top = 22.dp).semantics { liveRegion = LiveRegionMode.Polite },
        )
        Text(w.line, style = DeepOff.type.body, color = c.text2)
        Text(
            if (w.ready) "지금 풀면 이번 잠금은 지키지 못한 걸로 남아요" else "조금만 기다리면 마음이 바뀔 수도 있어요",
            style = DeepOff.type.body.copy(fontWeight = FontWeight.SemiBold), color = c.text, textAlign = TextAlign.Center,
            modifier = Modifier.padding(top = 16.dp),
        )
        Caption("기다리는 동안에도 긴급전화·전화·알람은 그대로 쓸 수 있어요", center = true, modifier = Modifier.padding(top = 18.dp))
        Spacer(Modifier.height(24.dp))
        AlwaysOpenRow(AlwaysOpen.entries, onAlwaysOpen)
        Spacer(Modifier.height(26.dp))
        if (w.ready) {
            GlassButton("계속 집중하기", onCancelWait, Modifier.fillMaxWidth())
            Spacer(Modifier.height(10.dp))
            PrimaryButton(w.action, onUnlock, Modifier.fillMaxWidth())
        } else {
            PrimaryButton(w.action, onCancelWait, Modifier.fillMaxWidth())
        }
    }
}

