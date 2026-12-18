package pony.tothemoon.focusguard.ui.screens

import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.addPathNodes
import android.os.Build
import android.view.HapticFeedbackConstants
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBackIos
import androidx.compose.material.icons.rounded.Alarm
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.changedToUpIgnoreConsumed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.runtime.withFrameMillis
import android.os.SystemClock
import pony.tothemoon.focusguard.ui.components.HoldGesture
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import pony.tothemoon.focusguard.ui.components.RoundGlassButton
import pony.tothemoon.focusguard.ui.components.TabBarDefaults
import pony.tothemoon.focusguard.ui.components.character.Character
import pony.tothemoon.focusguard.ui.rememberAppIcon
import pony.tothemoon.focusguard.ui.screens.model.AlwaysOpen
import pony.tothemoon.focusguard.ui.theme.DeepOff
import pony.tothemoon.focusguard.ui.theme.DeepOffShapes
import pony.tothemoon.focusguard.ui.theme.glass
import pony.tothemoon.focusguard.ui.theme.glassStyle

/** Screen padding (mockup `.screen`: 20 px sides, content clears the floating tab bar). */
val ScreenSide = 20.dp

/** A scrolling screen body under the status bar, with room for the floating tab bar. */
@Composable
fun ScreenColumn(
    modifier: Modifier = Modifier,
    bottomPadding: Dp = TabBarDefaults.ContentBottomPadding,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .windowInsetsPadding(WindowInsets.statusBars)
            .padding(start = ScreenSide, end = ScreenSide, top = 14.dp, bottom = bottomPadding),
        content = content,
    )
}

/** h1 title (34/700) with optional trailing actions; `.hdr`. */
@Composable
fun ScreenTitle(title: String, modifier: Modifier = Modifier, trailing: @Composable RowScope.() -> Unit = {}) {
    Row(
        modifier.fillMaxWidth().padding(bottom = 22.dp).defaultMinSize(minHeight = 48.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(title, style = DeepOff.type.h1, color = DeepOff.colors.text, modifier = Modifier.weight(1f).semantics { heading() })
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically, content = trailing)
    }
}

/** Back button + title (sub screens: 프로필, 사용 목표, 알람). [centered] puts the title in the middle. */
@Composable
fun BackTitle(title: String, onBack: () -> Unit, centered: Boolean = false, trailing: @Composable RowScope.() -> Unit = {}) {
    Row(
        Modifier.fillMaxWidth().padding(bottom = 22.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RoundGlassButton(Icons.AutoMirrored.Rounded.ArrowBackIos, "뒤로", onBack)
        Text(
            title,
            style = if (centered) DeepOff.type.title.copy(fontSize = 20.sp) else DeepOff.type.h2,
            color = DeepOff.colors.text,
            textAlign = if (centered) TextAlign.Center else TextAlign.Start,
            modifier = Modifier.weight(1f).padding(start = if (centered) 0.dp else 14.dp).semantics { heading() },
        )
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), content = trailing)
        if (centered) Spacer(Modifier.width(48.dp))
    }
}

/** Round glass button with an accent dot (`.cbtn .pip`). */
@Composable
fun PipButton(icon: ImageVector, description: String, pip: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Box(modifier) {
        RoundGlassButton(icon, description, onClick)
        if (pip) {
            Box(
                Modifier.align(Alignment.TopEnd).offset(x = (-12).dp, y = 11.dp).size(7.dp)
                    .clip(CircleShape).background(DeepOff.colors.accent),
            )
        }
    }
}

/** `.sec`: bold 17 title and a quiet right-hand note or link. */
@Composable
fun SectionHeader(title: String, modifier: Modifier = Modifier, note: String? = null, onNote: (() -> Unit)? = null) {
    Row(
        modifier.fillMaxWidth().padding(top = 26.dp, bottom = 12.dp),
        verticalAlignment = Alignment.Bottom,
    ) {
        Text(title, style = DeepOff.type.title, color = DeepOff.colors.text, modifier = Modifier.weight(1f).semantics { heading() })
        if (note != null) {
            Text(
                note,
                style = DeepOff.type.label.copy(fontWeight = FontWeight.Medium),
                color = DeepOff.colors.text3,
                modifier = if (onNote != null) Modifier.clip(DeepOffShapes.Pill).clickable(onClick = onNote).padding(4.dp) else Modifier,
            )
        }
    }
}

/** `.gh` group title (21/700) used on settings-like screens. */
@Composable
fun GroupTitle(title: String, modifier: Modifier = Modifier) {
    Text(
        title,
        style = DeepOff.type.groupTitle,
        color = DeepOff.colors.text,
        modifier = modifier.padding(start = 4.dp, top = 30.dp, bottom = 12.dp).semantics { heading() },
    )
}

/** `.tchip`: a small pill with a time or a status. [large] = `.tchip.lg` on glass. */
@Composable
fun InfoChip(text: String, modifier: Modifier = Modifier, large: Boolean = false) {
    val c = DeepOff.colors
    Box(
        modifier
            .defaultMinSize(minHeight = if (large) 36.dp else 30.dp)
            .clip(DeepOffShapes.Pill)
            .background(if (large) c.glass2 else if (c.isDark) c.paper.copy(alpha = 0.14f) else c.ink.copy(alpha = 0.08f))
            .padding(horizontal = if (large) 16.dp else 14.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, style = DeepOff.type.label.copy(fontSize = if (large) 14.sp else 13.sp), color = c.text, maxLines = 1)
    }
}

/** Quiet caption line (12–13, text-3). */
@Composable
fun Caption(text: String, modifier: Modifier = Modifier, center: Boolean = false) {
    Text(
        text,
        style = DeepOff.type.caption.copy(fontSize = 13.sp),
        color = DeepOff.colors.text3,
        textAlign = if (center) TextAlign.Center else TextAlign.Start,
        modifier = modifier.fillMaxWidth(),
    )
}

/** A glass card with the hero wash (`.lc.hot`, `.herog`, `.pcard`). */
@Composable
fun HeroGlass(
    modifier: Modifier = Modifier,
    shape: Shape = DeepOffShapes.HeroCard,
    hot: Boolean = true,
    padding: PaddingValues = PaddingValues(20.dp),
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        modifier
            .fillMaxWidth()
            .glass(glassStyle(raised = !hot, hero = hot), shape)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(padding),
        content = content,
    )
}

/** Icon tile 40 (radius 14) or 36 (radius 12) in the sheet summary. */
@Composable
fun IconTile(icon: ImageVector, modifier: Modifier = Modifier, size: Dp = 40.dp, filled: Boolean = false, tint: Color? = null) {
    val c = DeepOff.colors
    Box(
        modifier.size(size).clip(RoundedCornerShape(if (size < 40.dp) 12.dp else 14.dp))
            .background(if (filled) c.ink else c.tile2),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, null, tint = tint ?: if (filled) c.paper else c.text, modifier = Modifier.size(size * 0.5f))
    }
}

/** A real installed app icon, or a soft monogram tile when the app is not installed. */
@Composable
fun AppIcon(packageName: String, label: String, modifier: Modifier = Modifier, size: Dp = 40.dp, ring: Boolean = false) {
    val c = DeepOff.colors
    val icon = rememberAppIcon(packageName)
    Box(
        modifier
            .size(size)
            .clip(CircleShape)
            .background(c.glassSolid)
            .then(if (ring) Modifier.border(2.dp, c.glassSolid, CircleShape) else Modifier)
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        if (icon != null) {
            Image(icon, contentDescription = null, modifier = Modifier.size(size * 0.78f).clip(CircleShape))
        } else {
            Text(label.take(1), style = DeepOff.type.label.copy(fontSize = (size.value * 0.4f).sp), color = c.text2)
        }
    }
}

/**
 * A character sized like the mockup's `.eyes` / `.avs` box: the body fills 88 % of [box].
 * [Character] draws in a 150-unit view with room around the body for accessories and anger
 * effects (body = 59 %), so it is drawn 1.5× and allowed to spill past its slot, which keeps the
 * layout the mockup's size.
 */
@Composable
fun MockCharacter(
    variant: Int,
    box: Dp,
    modifier: Modifier = Modifier,
    stage: Int = 0,
    live: Boolean = false,
    sleeping: Boolean = false,
    praise: Boolean = false,
    glance: Offset? = null,
) {
    Box(modifier.size(box), contentAlignment = Alignment.Center) {
        Character(
            variant = variant, size = box * CHARACTER_DRAW_SCALE, stage = stage, live = live,
            sleeping = sleeping, praise = praise, glance = glance,
            modifier = Modifier.wrapContentSize(unbounded = true),
        )
    }
}

/** 150-unit view ÷ 100-unit body box (body 88 of 100 in the mockup, 88 of 150 in [Character]). */
private const val CHARACTER_DRAW_SCALE = 1.5f

/** A still character, e.g. avatars in lists (DESIGN.md: static variant); [size] is the mockup box. */
@Composable
fun CharacterFace(variant: Int, size: Dp, modifier: Modifier = Modifier, stage: Int = 0) {
    MockCharacter(variant, size, modifier, stage = stage)
}

/** `.line`: a 3 dp progress line (paper on dark, ink on light). */
@Composable
fun ProgressLine(progress: Float, modifier: Modifier = Modifier) {
    val c = DeepOff.colors
    val track = if (c.isDark) c.paper.copy(alpha = 0.16f) else c.ink.copy(alpha = 0.14f)
    val fill = if (c.isDark) c.paper else c.ink
    Box(
        modifier.fillMaxWidth().height(3.dp).clip(RoundedCornerShape(2.dp)).background(track).drawBehind {
            drawRoundRect(fill, size = Size(size.width * progress.coerceIn(0f, 1f), size.height), cornerRadius = CornerRadius(2.dp.toPx()))
        },
    )
}

/** The mockup's `siren` line icon (24-unit view, 1.8 stroke, round caps) for 긴급전화. */
val SirenIcon: ImageVector by lazy {
    ImageVector.Builder("Siren", 24.dp, 24.dp, 24f, 24f).addPath(
        pathData = addPathNodes("M7 17v-5a5 5 0 0 1 10 0v5M5 17h14v3H5zM12 3v2M4.5 6l1.5 1.2M19.5 6 18 7.2"),
        fill = null,
        stroke = SolidColor(Color.Black),
        strokeLineWidth = 1.8f,
        strokeLineCap = StrokeCap.Round,
        strokeLineJoin = StrokeJoin.Round,
    ).build()
}

/** 긴급전화 · 전화 · 알람: always reachable from the lock and wait screens (`.calls`). */
@Composable
fun AlwaysOpenRow(items: List<AlwaysOpen>, onOpen: (AlwaysOpen) -> Unit, modifier: Modifier = Modifier) {
    Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(26.dp, Alignment.CenterHorizontally)) {
        items.forEach { item ->
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                RoundGlassButton(
                    icon = when (item) {
                        AlwaysOpen.EMERGENCY_CALL -> SirenIcon
                        AlwaysOpen.PHONE -> Icons.Rounded.Call
                        AlwaysOpen.ALARM -> Icons.Rounded.Alarm
                    },
                    contentDescription = item.label,
                    onClick = { onOpen(item) },
                    size = 64.dp,
                )
                Text(item.label, style = DeepOff.type.caption, color = DeepOff.colors.text2)
            }
        }
    }
}

/** How a hold button looks: the lock screen's glass pill, or the confirm sheet's accent-tinted pill. */
enum class HoldLook { GLASS, CONFIRM }

/**
 * Press and hold for [holdMs] (DESIGN.md §5 "the hold button"): the accent fill sweeps left → right,
 * the label turns `--on-accent` under it; releasing early drains the fill and nothing happens. TalkBack
 * users complete it with a long press. A light tick when the hold starts and a confirm when it ends.
 */
@Composable
fun HoldButton(
    label: String,
    holdMs: Long,
    onComplete: () -> Unit,
    modifier: Modifier = Modifier,
    holdingLabel: String = "계속 누르세요…",
    doneLabel: String = label,
    look: HoldLook = HoldLook.GLASS,
    onHoldChange: (Boolean) -> Unit = {},
) {
    val c = DeepOff.colors
    val view = LocalView.current
    val scope = rememberCoroutineScope()
    val progress = remember { Animatable(0f) }
    var holding by remember { mutableStateOf(false) }
    var done by remember { mutableStateOf(false) }
    val complete by rememberUpdatedState(onComplete)
    val holdChange by rememberUpdatedState(onHoldChange)
    val text = when {
        done -> doneLabel
        holding -> holdingLabel
        else -> label
    }
    fun finish() {
        if (done) return
        done = true
        scope.launch { progress.snapTo(1f) }
        holding = false
        holdChange(false)
        view.performHapticFeedback(if (Build.VERSION.SDK_INT >= 30) HapticFeedbackConstants.CONFIRM else HapticFeedbackConstants.LONG_PRESS)
        complete()
    }
    val shape = DeepOffShapes.Pill
    Box(
        modifier
            .fillMaxWidth()
            .height(56.dp)
            .then(
                if (look == HoldLook.GLASS) {
                    Modifier.glass(glassStyle(raised = true), shape)
                } else {
                    Modifier.clip(shape).background(c.accent.copy(alpha = 0.16f)).border(1.5.dp, c.accent.copy(alpha = 0.55f), shape)
                },
            )
            .semantics {
                role = Role.Button
                contentDescription = label
                onLongClick(label = label) { finish(); true }
            }
            .pointerInput(holdMs) {
                // Our own loop instead of detectTapGestures: it consumes every move, so the sheet's drag
                // never takes the press over, and the time comes from the events (see HoldGesture).
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    if (done) return@awaitEachGesture
                    down.consume()
                    val gesture = HoldGesture(holdMs, viewConfiguration.touchSlop)
                    gesture.press(down.uptimeMillis, down.position.x, down.position.y, size.width.toFloat(), size.height.toFloat())
                    holding = true
                    holdChange(true)
                    view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                    val ticker: Job = scope.launch {
                        progress.snapTo(0f)
                        while (gesture.phase == HoldGesture.Phase.HOLDING) {
                            withFrameMillis { }
                            val now = SystemClock.uptimeMillis()
                            gesture.frame(now)
                            progress.snapTo(gesture.progress(now))
                        }
                        if (gesture.phase == HoldGesture.Phase.DONE) finish()
                    }
                    try {
                        while (gesture.phase == HoldGesture.Phase.HOLDING) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull { it.id == down.id }
                            when {
                                change == null -> gesture.cancel()
                                change.changedToUpIgnoreConsumed() -> gesture.release(change.uptimeMillis)
                                else -> gesture.move(change.uptimeMillis, change.position.x, change.position.y)
                            }
                            change?.consume()
                        }
                    } finally {
                        // Also when the pointer coroutine itself is reset mid-hold: a lost press never completes.
                        gesture.cancel()
                        when {
                            gesture.phase == HoldGesture.Phase.DONE -> finish()
                            !done -> {
                                ticker.cancel()
                                holding = false
                                holdChange(false)
                                scope.launch { progress.animateTo(0f, tween(260)) }
                            }
                            else -> ticker.cancel()
                        }
                    }
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        // Label under the fill, then the fill with the label in on-accent clipped to the fill width.
        Text(text, style = DeepOff.type.rowTitle, color = c.text)
        Box(
            Modifier.matchParentSize().drawBehind {
                val w = size.width * progress.value
                if (w > 0f) drawRoundRect(c.accent, size = Size(w, size.height), cornerRadius = CornerRadius(size.height / 2))
            },
        )
        Box(Modifier.matchParentSize().clipFraction(progress.value), contentAlignment = Alignment.Center) {
            Text(text, style = DeepOff.type.rowTitle, color = c.onAccent, maxLines = 1, overflow = TextOverflow.Clip)
        }
    }
}

/** Clips the content to the left [fraction] of its width. */
private fun Modifier.clipFraction(fraction: Float): Modifier = this.drawWithContent {
    clipRect(right = size.width * fraction.coerceIn(0f, 1f)) { this@drawWithContent.drawContent() }
}

/** Glass row group helper with a thin hairline below, for custom rows. */
@Composable
fun Hairline(modifier: Modifier = Modifier, start: Dp = 0.dp) {
    Box(modifier.padding(start = start).fillMaxWidth().height(1.dp).background(DeepOff.colors.hairline))
}

/** A vertical gradient that matches `.lc.hot` / hero cards on top of the glass. */
@Composable
fun heroWash(): Brush {
    val c = DeepOff.colors
    return Brush.linearGradient(listOf(c.wash.copy(alpha = if (c.isDark) 0.36f else 0.24f), Color.Transparent))
}

@Composable
fun BoxScope.Dot(color: Color, modifier: Modifier = Modifier, size: Dp = 8.dp) {
    Box(modifier.size(size).clip(CircleShape).background(color))
}

@Composable
fun FullHeightBox(modifier: Modifier = Modifier, content: @Composable BoxScope.() -> Unit) {
    Box(modifier.fillMaxHeight(), content = content)
}

/** Korean names for the apps the goals and block lists usually show, used when the app is not installed. */
private val KNOWN_APPS = mapOf(
    "com.google.android.youtube" to "유튜브",
    "com.instagram.android" to "인스타그램",
    "com.zhiliaoapp.musically" to "틱톡",
    "com.ss.android.ugc.trill" to "틱톡",
    "com.kakao.talk" to "카카오톡",
    "com.nhn.android.search" to "네이버",
    "com.facebook.katana" to "페이스북",
    "com.twitter.android" to "X",
    "com.netflix.mediaclient" to "넷플릭스",
)

fun knownAppLabel(packageName: String): String = KNOWN_APPS[packageName] ?: packageName.substringAfterLast('.')
