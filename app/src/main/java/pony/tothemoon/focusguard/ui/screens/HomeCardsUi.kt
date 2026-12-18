package pony.tothemoon.focusguard.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import pony.tothemoon.core.usage.DayFocus
import pony.tothemoon.core.usage.EmotionState
import pony.tothemoon.focusguard.ui.components.PrimaryButton
import pony.tothemoon.focusguard.ui.components.GlassButton
import pony.tothemoon.focusguard.ui.components.SegmentedControl
import pony.tothemoon.focusguard.ui.components.character.Character
import pony.tothemoon.focusguard.ui.components.character.angerShake
import pony.tothemoon.focusguard.ui.components.formatDuration
import pony.tothemoon.focusguard.ui.screens.model.HomeCards
import pony.tothemoon.focusguard.ui.screens.model.KoreanText
import pony.tothemoon.focusguard.ui.screens.model.LockChips
import pony.tothemoon.focusguard.ui.screens.model.LockProjection
import pony.tothemoon.focusguard.ui.screens.model.LockScope
import pony.tothemoon.focusguard.ui.screens.model.UsageCardModel
import pony.tothemoon.focusguard.ui.theme.DeepOff
import pony.tothemoon.focusguard.ui.theme.DeepOffShapes
import pony.tothemoon.focusguard.ui.theme.HomeCardShape
import java.time.LocalDate
import java.time.LocalTime
import java.time.temporal.ChronoUnit

private val CardPad = Modifier.padding(start = 22.dp, end = 22.dp, top = 22.dp, bottom = 20.dp)

/**
 * One face of the home stack. Since v18 the stage has one fixed height (the tallest face), so a shorter
 * face lays its content out inside it — a `weight` spacer pushes a part down — and a face that grows
 * past the stage (large font) scrolls inside the card instead of moving the pills under it. The weights
 * still fill the stage inside the scroll: with an infinite max height a Column divides its min height
 * (`RowColumnMeasurePolicy`: `targetSpace = if (mainAxisMax != Infinity) mainAxisMax else mainAxisMin`).
 * The scroll is off while everything fits, so the card's own swipe keeps every drag.
 */
@Composable
private fun CardFace(
    modifier: Modifier = CardPad,
    horizontalAlignment: Alignment.Horizontal = Alignment.Start,
    content: @Composable ColumnScope.() -> Unit,
) {
    val scroll = rememberScrollState()
    val overflows by remember { derivedStateOf { scroll.maxValue > 0 } }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(scroll, enabled = overflows).heightIn(min = maxHeight).then(modifier),
            horizontalAlignment = horizontalAlignment,
            content = content,
        )
    }
}

/** `.n`: the big card number, with the units in a smaller size ("1시간 30분"). */
@Composable
fun BigDuration(minutes: Int, modifier: Modifier = Modifier, size: Int = 66) {
    val long = minutes > 60 && minutes % 60 > 0
    val big = if (long) (size * 50 / 66) else size
    val small = (big * 0.41f).toInt()
    val h = minutes / 60
    val m = minutes % 60
    val text = buildAnnotatedString {
        if (h > 0) {
            append("$h"); withStyle(SpanStyle(fontSize = small.sp, fontWeight = FontWeight.SemiBold, letterSpacing = (-0.03).em)) { append("시간") }
            if (m > 0) append(" ")
        }
        if (m > 0 || h == 0) {
            append("$m"); withStyle(SpanStyle(fontSize = small.sp, fontWeight = FontWeight.SemiBold, letterSpacing = (-0.03).em)) { append("분") }
        }
    }
    Text(
        text,
        modifier = modifier,
        style = DeepOff.type.heroNumberLarge.copy(fontSize = big.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.06).em, lineHeight = (big * 0.95f).sp),
        color = DeepOff.colors.text,
        maxLines = 1,
    )
}

/** Header row of a home card (`.hc-h`). */
@Composable
private fun CardHead(title: String, modifier: Modifier = Modifier, trailing: @Composable () -> Unit = {}) {
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(title, style = DeepOff.type.rowTitle.copy(fontSize = 15.sp, fontWeight = FontWeight.Bold), color = DeepOff.colors.text, modifier = Modifier.weight(1f))
        trailing()
    }
}

@Composable
private fun SoftPill(text: String, onClick: (() -> Unit)? = null, chevron: Boolean = false) {
    val c = DeepOff.colors
    Row(
        Modifier.defaultMinSize(minHeight = 32.dp).clip(DeepOffShapes.Pill)
            .background(if (c.isDark) c.paper.copy(alpha = 0.10f) else Color.White.copy(alpha = 0.7f))
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(start = 12.dp, end = if (chevron) 6.dp else 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(text, style = DeepOff.type.label, color = c.text)
        if (chevron) Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, tint = c.text, modifier = Modifier.size(16.dp))
    }
}

@Composable
private fun PrivacyLine(text: String) {
    Row(Modifier.padding(top = 16.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(Icons.Rounded.Lock, null, tint = DeepOff.colors.text3, modifier = Modifier.size(14.dp))
        Spacer(Modifier.width(6.dp))
        Text(text, style = DeepOff.type.caption.copy(fontSize = 12.5.sp), color = DeepOff.colors.text3)
    }
}

/** A two-part bar: [fill] of the scale in ink, [over] in accent after a 2 dp gap, optional goal tick. */
@Composable
private fun SplitBar(fill: Float, over: Float, height: Dp, modifier: Modifier = Modifier, goalAt: Float? = null, fillAlpha: Float = 1f) {
    val c = DeepOff.colors
    val track = if (c.isDark) c.paper.copy(alpha = 0.10f) else c.ink.copy(alpha = 0.08f)
    Canvas(modifier.fillMaxWidth().height(height)) {
        val r = size.height / 2
        drawRoundRect(track, cornerRadius = CornerRadius(r))
        val fw = size.width * fill.coerceIn(0f, 1f)
        if (fw > 0f) drawRoundRect(c.text.copy(alpha = fillAlpha), size = Size(fw, size.height), cornerRadius = CornerRadius(r))
        val ow = size.width * over.coerceIn(0f, 1f)
        if (ow > 0f) {
            val x = (fw + 2.dp.toPx()).coerceAtMost(size.width - ow)
            drawRoundRect(c.accent, topLeft = Offset(x, 0f), size = Size(ow.coerceAtLeast(8.dp.toPx()), size.height), cornerRadius = CornerRadius(r))
        }
        if (goalAt != null) {
            val gx = size.width * goalAt
            drawRoundRect(c.text.copy(alpha = 0.7f), topLeft = Offset(gx - 1.dp.toPx(), -5.dp.toPx()), size = Size(2.dp.toPx(), size.height + 10.dp.toPx()), cornerRadius = CornerRadius(1.dp.toPx()))
        }
    }
}

// ───────────────────────── 사용 ─────────────────────────

@Composable
fun UseCardContent(model: UsageCardModel, accessGranted: Boolean, onGoals: () -> Unit, onGrantAccess: () -> Unit) {
    val c = DeepOff.colors
    CardFace {
        CardHead("오늘 사용") { SoftPill("목표", onClick = onGoals, chevron = true) }
        if (!accessGranted) {
            Spacer(Modifier.height(18.dp))
            Text("사용 기록 권한이 필요해요", style = DeepOff.type.h2, color = c.text)
            Text("이 휴대폰 안에서만 계산해요. 아무 데도 보내지 않아요.", style = DeepOff.type.body, color = c.text2, modifier = Modifier.padding(top = 8.dp))
            Spacer(Modifier.height(18.dp))
            PrimaryButton("권한 켜기", onGrantAccess, Modifier.fillMaxWidth())
            return@CardFace
        }
        BigDuration(model.usedMinutes, Modifier.padding(top = 14.dp), size = 58)
        Text(
            buildAnnotatedString {
                append(if (model.goalMinutes != null) "하루 목표 ${formatDuration(model.goalMinutes)} · " else "")
                withStyle(SpanStyle(color = if (model.over) c.accentText else c.text, fontWeight = FontWeight.Bold)) { append(model.status) }
            },
            style = DeepOff.type.body, color = c.text2, modifier = Modifier.padding(top = 10.dp),
        )
        val goal = model.goalMinutes
        if (goal != null) {
            val scale = maxOf(goal, model.usedMinutes).coerceAtLeast(1).toFloat()
            SplitBar(
                fill = minOf(model.usedMinutes, goal) / scale,
                over = model.overMinutes / scale,
                height = 14.dp,
                goalAt = goal / scale,
                modifier = Modifier.padding(top = 16.dp).semantics { contentDescription = "오늘 ${formatDuration(model.usedMinutes)}, 목표 ${formatDuration(goal)}" },
            )
        }
        // v18: the app list sits at the bottom of the fixed-height card.
        Spacer(Modifier.weight(1f))
        Column(Modifier.padding(top = 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            model.apps.forEach { app ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    AppIcon(app.packageName, app.label, size = 30.dp)
                    Text(
                        app.label, style = DeepOff.type.label.copy(fontWeight = if (app.over) FontWeight.SemiBold else FontWeight.Medium, fontSize = 14.sp),
                        color = if (app.over) c.text else c.text2, maxLines = 1, overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(start = 10.dp).width(64.dp),
                    )
                    val s = maxOf(app.goalMinutes, app.usedMinutes).coerceAtLeast(1).toFloat()
                    SplitBar(minOf(app.usedMinutes, app.goalMinutes) / s, app.overMinutes / s, 8.dp, Modifier.weight(1f).padding(horizontal = 10.dp), fillAlpha = 0.7f)
                    Text(
                        buildAnnotatedString {
                            append(formatDuration(app.usedMinutes))
                            withStyle(SpanStyle(color = c.text3, fontWeight = FontWeight.Medium, fontSize = 12.sp)) { append(" / ${formatDuration(app.goalMinutes)}") }
                        },
                        style = DeepOff.type.label.copy(fontSize = 13.5.sp, fontWeight = FontWeight.Bold),
                        color = if (app.over) c.accentText else c.text,
                    )
                }
            }
        }
        PrivacyLine("앱 이름과 사용 시간은 이 휴대폰에만 있어요")
    }
}

// ───────────────────────── 기록 (잔디) ─────────────────────────

@Composable
fun RecordCardContent(days: List<DayFocus>, today: LocalDate = LocalDate.now()) {
    val c = DeepOff.colors
    val byDate = days.associate { it.date to it.minutes }
    var streak = 0
    var d = today
    while ((byDate[d] ?: 0) > 0) { streak++; d = d.minusDays(1) }
    val monday = today.minusDays((today.dayOfWeek.value - 1).toLong())
    val week = (0..ChronoUnit.DAYS.between(monday, today).toInt()).sumOf { byDate[monday.plusDays(it.toLong())] ?: 0 }
    val weeks = 15
    val firstMonday = monday.minusWeeks((weeks - 1).toLong())
    val levels = listOf(c.tile2, c.dataPeach, c.dataSalmon, c.accent, c.text)
    fun level(min: Int) = when { min <= 0 -> 0; min < 45 -> 1; min < 90 -> 2; min < 150 -> 3; else -> 4 }
    CardFace {
        CardHead("집중 기록") { Text("최근 15주", style = DeepOff.type.label.copy(fontWeight = FontWeight.Medium), color = c.text3) }
        Row(Modifier.fillMaxWidth().padding(top = 12.dp), verticalAlignment = Alignment.Bottom) {
            Text(
                buildAnnotatedString {
                    append("$streak"); withStyle(SpanStyle(fontSize = 21.sp, fontWeight = FontWeight.SemiBold)) { append("일 연속") }
                },
                style = DeepOff.type.heroNumberLarge.copy(fontSize = 58.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.06).em),
                color = c.text, modifier = Modifier.weight(1f),
            )
            Text(
                buildAnnotatedString {
                    append("이번 주 "); withStyle(SpanStyle(color = c.text, fontWeight = FontWeight.Bold)) { append(formatDuration(week)) }
                },
                style = DeepOff.type.body, color = c.text2, modifier = Modifier.padding(bottom = 6.dp),
            )
        }
        // v18: the grid sits at the bottom of the fixed-height card.
        Spacer(Modifier.weight(1f))
        // Month labels over the columns, then 월~일 rows × 15 week columns.
        Row(Modifier.fillMaxWidth().padding(top = 20.dp)) {
            Spacer(Modifier.width(24.dp))
            BoxWithConstraints(Modifier.weight(1f).height(14.dp)) {
                val colW = maxWidth / weeks
                var lastMonth = -1
                var lastCol = -9
                for (col in 0 until weeks) {
                    val sunday = firstMonday.plusWeeks(col.toLong()).plusDays(6)
                    if (sunday.monthValue != lastMonth) {
                        if (col - lastCol >= 3 && col < weeks - 1) {
                            Text("${sunday.monthValue}월", style = DeepOff.type.caption.copy(fontSize = 11.sp), color = c.text3, modifier = Modifier.offset(x = colW * col))
                            lastCol = col
                        }
                        lastMonth = sunday.monthValue
                    }
                }
            }
        }
        Row(Modifier.fillMaxWidth().padding(top = 5.dp)) {
            Spacer(Modifier.width(24.dp))
            BoxWithConstraints(Modifier.weight(1f)) {
                val gap = 4.dp
                val cell = (maxWidth - gap * (weeks - 1)) / weeks
                Column(verticalArrangement = Arrangement.spacedBy(gap)) {
                    for (row in 0 until 7) {
                        Row(horizontalArrangement = Arrangement.spacedBy(gap)) {
                            for (col in 0 until weeks) {
                                val date = firstMonday.plusWeeks(col.toLong()).plusDays(row.toLong())
                                val future = date.isAfter(today)
                                Box(
                                    Modifier.size(cell).clip(RoundedCornerShape(4.dp))
                                        .background(if (future) Color.Transparent else levels[level(byDate[date] ?: 0)])
                                        .then(if (date == today) Modifier.border(2.dp, c.text, RoundedCornerShape(4.dp)) else Modifier),
                                )
                            }
                        }
                    }
                }
                // Day labels in the left gutter.
                Column(Modifier.offset(x = (-24).dp).width(20.dp), verticalArrangement = Arrangement.spacedBy(gap)) {
                    listOf("월", "", "수", "", "금", "", "").forEach {
                        Box(Modifier.height(cell), contentAlignment = Alignment.CenterStart) {
                            Text(it, style = DeepOff.type.caption.copy(fontSize = 10.5.sp), color = c.text3)
                        }
                    }
                }
            }
        }
        Row(Modifier.fillMaxWidth().padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(4.dp, Alignment.End), verticalAlignment = Alignment.CenterVertically) {
            Text("적게", style = DeepOff.type.caption.copy(fontSize = 11.5.sp), color = c.text3, modifier = Modifier.padding(end = 4.dp))
            levels.forEach { Box(Modifier.size(12.dp).clip(RoundedCornerShape(3.dp)).background(it)) }
            Text("많이", style = DeepOff.type.caption.copy(fontSize = 11.5.sp), color = c.text3, modifier = Modifier.padding(start = 4.dp))
        }
    }
}

// ───────────────────────── 캐릭터 ─────────────────────────

private val STAGE_NAMES = listOf("평온", "눈치", "언짢음", "화남", "폭발")
private val STAGE_LINES = listOf(
    "오늘 목표 안에서 잘 쓰고 있어요",
    "목표의 80%를 썼어요. 슬슬 마무리해 볼까요?",
    "오늘 목표를 다 썼어요. 눈이 가늘어졌어요",
    "목표보다 30분 넘게 썼어요. 화났어요. 지금 내려놓아요",
    "목표를 한참 넘겼어요! 지금 멈춰요. 잠가야 진정해요",
)

fun stageName(stage: Int) = STAGE_NAMES[stage.coerceIn(0, 4)]
fun stageLine(stage: Int) = STAGE_LINES[stage.coerceIn(0, 4)]

@Composable
fun MoodChip(stage: Int, praise: Boolean = false) {
    val c = DeepOff.colors
    val bg = when {
        praise || stage >= 4 -> c.accent
        stage == 3 -> c.accent.copy(alpha = if (c.isDark) 0.5f else 0.42f)
        stage == 2 -> c.accent.copy(alpha = if (c.isDark) 0.22f else 0.18f)
        else -> if (c.isDark) c.paper.copy(alpha = 0.12f) else Color.White.copy(alpha = 0.7f)
    }
    Box(Modifier.clip(DeepOffShapes.Pill).background(bg).padding(horizontal = 12.dp, vertical = 5.dp)) {
        Text(if (praise) "칭찬" else stageName(stage), style = DeepOff.type.label.copy(fontWeight = FontWeight.Bold), color = if (praise || stage >= 4) c.onAccent else c.text)
    }
}

@Composable
fun CharacterCardContent(
    variant: Int,
    name: String,
    emotion: EmotionState,
    totalMinutes: Int,
    goalMinutes: Int?,
    live: Boolean,
    onCustomize: () -> Unit,
    stageOverride: Int? = null,
) {
    val c = DeepOff.colors
    val stage = stageOverride ?: emotion.stage.level
    val praise = emotion.praise && stage == 0
    CardFace(CardPad.angerShake(stage), horizontalAlignment = Alignment.CenterHorizontally) {
        CardHead(name) { MoodChip(stage, praise) }
        // v18: the face sits in the middle of the fixed-height card, the button at the bottom.
        Spacer(Modifier.weight(1f))
        MockCharacter(variant, box = 150.dp, stage = stage, live = live, praise = praise, modifier = Modifier.padding(top = 14.dp))
        Text(
            if (praise) "어제 목표를 지켰어요! $name${KoreanText.subjectParticle(name)} 개운하게 일어났어요" else stageLine(stage),
            style = TextStyle(fontFamily = DeepOff.type.title.fontFamily, fontSize = 20.sp, fontWeight = FontWeight.SemiBold, lineHeight = 27.sp, letterSpacing = (-0.03).em),
            color = c.text2, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 16.dp),
        )
        if (!praise) {
            val line = emotion.worstApp?.let { emotion.line } ?: "오늘 ${formatDuration(totalMinutes)}" + (goalMinutes?.let { " · 목표 ${formatDuration(it)}" } ?: "")
            Row(
                Modifier.padding(top = 14.dp).clip(DeepOffShapes.Pill)
                    .background(if (c.isDark) c.paper.copy(alpha = 0.08f) else Color.White.copy(alpha = 0.65f))
                    .padding(horizontal = 14.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                emotion.worstApp?.let { AppIcon(it.packageName, it.packageName, size = 22.dp); Spacer(Modifier.width(8.dp)) }
                Text(line, style = DeepOff.type.label.copy(fontSize = 14.sp), color = c.text, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        Spacer(Modifier.weight(1f))
        // v18: the same quiet button at every mood; it opens the character customize screen.
        GlassButton(HomeCards.customizeLabel(name), onCustomize, Modifier.fillMaxWidth().padding(top = 18.dp))
    }
}

// ───────────────────────── 잠그기 ─────────────────────────

@Composable
private fun QuickChip(label: String, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val c = DeepOff.colors
    Box(
        modifier.height(42.dp).clip(DeepOffShapes.Pill)
            .background(if (selected) c.text else if (c.isDark) c.paper.copy(alpha = 0.08f) else Color.White.copy(alpha = 0.55f))
            .semantics { role = Role.RadioButton; this.selected = selected }
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(label, style = DeepOff.type.value.copy(fontSize = 15.sp), color = if (selected) c.ground else c.text2, maxLines = 1)
    }
}

@Composable
fun LockCardContent(
    minutes: Int,
    custom: Boolean,
    scope: LockScope,
    appCount: Int,
    projection: LockProjection,
    shape: HomeCardShape,
    now: LocalTime,
    onPreset: (Int) -> Unit,
    onCustom: () -> Unit,
    onScope: (LockScope) -> Unit,
    onPickApps: () -> Unit,
    onLockNow: () -> Unit,
) {
    val c = DeepOff.colors
    val end = KoreanText.endAt(now, minutes)
    CardFace {
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            LockChips.chips(minutes, custom).forEach { chip ->
                QuickChip(chip.label, chip.selected, onClick = { if (chip.isCustom) onCustom() else onPreset(chip.minutes) }, modifier = Modifier.weight(1f))
            }
        }
        if (shape == HomeCardShape.TWO_BARS) {
            Row(Modifier.fillMaxWidth().padding(top = 22.dp), verticalAlignment = Alignment.Bottom) {
                Column(Modifier.weight(1f)) {
                    BigDuration(minutes, size = 50)
                    EndLine(end, scope, appCount, onPickApps)
                }
                TwoBars(projection)
            }
        } else {
            BigDuration(minutes, Modifier.padding(top = 22.dp))
            EndLine(end, scope, appCount, onPickApps)
            Column(Modifier.padding(top = 26.dp)) {
                GraphHead(projection)
                if (shape == HomeCardShape.TIMELINE) Timeline(projection) else OneBar(projection)
            }
        }
        SegmentedControl(
            items = listOf("휴대폰 전체", "고른 앱만"),
            selectedIndex = if (scope == LockScope.WHOLE_PHONE) 0 else 1,
            onSelect = { onScope(if (it == 0) LockScope.WHOLE_PHONE else LockScope.APPS_ONLY) },
            modifier = Modifier.fillMaxWidth().padding(top = 20.dp),
        )
        Spacer(Modifier.weight(1f))
        PrimaryButton("지금 잠그기", onLockNow, Modifier.fillMaxWidth().padding(top = 12.dp).semantics {
            contentDescription = "${formatDuration(minutes)} ${if (scope == LockScope.WHOLE_PHONE) "휴대폰 전체" else "고른 앱만"} 지금 잠그기"
        })
    }
}

@Composable
private fun EndLine(end: String, scope: LockScope, appCount: Int, onPickApps: () -> Unit) {
    val c = DeepOff.colors
    val apps = scope == LockScope.APPS_ONLY
    Text(
        buildAnnotatedString {
            append("${end}에 끝나요")
            if (apps) withStyle(SpanStyle(color = c.text, fontWeight = FontWeight.SemiBold)) { append(" · 고른 앱 ${appCount}개만") }
        },
        style = DeepOff.type.body.copy(fontSize = 17.sp, fontWeight = FontWeight.Medium),
        color = c.text2,
        modifier = Modifier.padding(top = 12.dp).then(if (apps) Modifier.clickable(onClick = onPickApps) else Modifier),
    )
}

@Composable
private fun GraphHead(p: LockProjection) {
    val c = DeepOff.colors
    Row(Modifier.fillMaxWidth().semantics(mergeDescendants = true) {}, verticalAlignment = Alignment.Bottom) {
        Text(
            buildAnnotatedString {
                append("잠그면 오늘 ")
                withStyle(SpanStyle(color = c.text, fontWeight = FontWeight.Bold, fontSize = 17.sp)) { append(formatDuration(p.afterMinutes)) }
                if (p.changes) withStyle(SpanStyle(color = c.text3, fontSize = 14.sp, textDecoration = TextDecoration.LineThrough)) { append("  ${formatDuration(p.expectedMinutes)}") }
            },
            style = DeepOff.type.label.copy(fontSize = 14.sp, fontWeight = FontWeight.Medium), color = c.text2, modifier = Modifier.weight(1f),
        )
        CutLabel(p)
    }
}

@Composable
private fun CutLabel(p: LockProjection) {
    val c = DeepOff.colors
    if (p.changes) {
        Text("−${formatDuration(p.savedMinutes)}", style = DeepOff.type.title.copy(fontSize = 21.sp, fontWeight = FontWeight.ExtraBold), color = c.accentText)
    } else {
        Text("변화 없음", style = DeepOff.type.value, color = c.text3)
    }
}

@Composable
private fun OneBar(p: LockProjection) {
    val full = p.expectedMinutes.coerceAtLeast(1).toFloat()
    SplitBar(p.afterMinutes / full, if (p.changes) p.savedMinutes / full else 0f, 16.dp, Modifier.padding(top = 12.dp))
}

@Composable
private fun Timeline(p: LockProjection) {
    val c = DeepOff.colors
    val start = 6
    val n = 18
    Column(Modifier.padding(top = 12.dp)) {
        Canvas(Modifier.fillMaxWidth().height(64.dp)) {
            val step = size.width / n
            val bw = step * 0.56f
            val maxV = 24f
            fun x0(t: Double) = ((t - start) * step).toFloat()
            val l = x0(maxOf(start.toDouble(), p.nowHour))
            val w = maxOf(10f, x0(p.lockEndHour) - l)
            drawRoundRect(c.accent.copy(alpha = 0.18f), topLeft = Offset(l, -6.dp.toPx()), size = Size(w, size.height + 12.dp.toPx()), cornerRadius = CornerRadius(6.dp.toPx()))
            val cur = p.nowHour.toInt()
            for (i in start until start + n) {
                val v = when {
                    i < cur -> p.todayHourly[i].toFloat()
                    i == cur -> maxOf(p.todayHourly[i].toFloat(), (p.usualHourly[i] * 0.6).toFloat())
                    else -> p.usualHourly[i].toFloat()
                }
                val h = maxOf(3.dp.toPx(), (size.height - 2) * (v / maxV).coerceAtMost(1f))
                val x = x0(i.toDouble()) + (step - bw) / 2
                val inLock = (i + 1) > p.nowHour && i < p.lockEndHour && i >= cur
                val top = Offset(x, size.height - h)
                if (inLock) {
                    drawRoundRect(c.accent, topLeft = top, size = Size(bw, h), cornerRadius = CornerRadius(bw / 2), style = Stroke(1.5.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(3.dp.toPx(), 2.5.dp.toPx()))))
                } else {
                    drawRoundRect(c.text.copy(alpha = if (i > cur) 0.26f else 0.9f), topLeft = top, size = Size(bw, h), cornerRadius = CornerRadius(bw / 2))
                }
            }
        }
        BoxWithConstraints(Modifier.fillMaxWidth().padding(top = 6.dp)) {
            val nx = (((p.nowHour - start) / n).coerceIn(0.0, 1.0)).toFloat()
            Text("오전 6시", style = DeepOff.type.caption.copy(fontSize = 11.sp), color = c.text3)
            Text("지금부터 잠금", style = DeepOff.type.caption.copy(fontSize = 11.sp, fontWeight = FontWeight.SemiBold), color = c.accentText,
                modifier = Modifier.offset(x = (maxWidth * nx - 34.dp).coerceIn(48.dp, maxWidth - 120.dp)))
            if (nx < 0.78f) Text("자정", style = DeepOff.type.caption.copy(fontSize = 11.sp), color = c.text3, modifier = Modifier.align(Alignment.TopEnd))
        }
    }
}

@Composable
private fun TwoBars(p: LockProjection) {
    val c = DeepOff.colors
    val full = p.expectedMinutes.coerceAtLeast(1).toFloat()
    val hMax = 92.dp
    Column(horizontalAlignment = Alignment.End) {
        CutLabel(p)
        Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.Bottom) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Box(Modifier.width(30.dp).height(hMax).clip(RoundedCornerShape(8.dp)).background(c.text.copy(alpha = 0.3f)))
                Text("안 잠그면", style = DeepOff.type.caption.copy(fontSize = 11.sp), color = c.text3, modifier = Modifier.padding(top = 6.dp))
                Text(formatDuration(p.expectedMinutes), style = DeepOff.type.caption.copy(fontWeight = FontWeight.Bold), color = c.text2)
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                val after = hMax * (p.afterMinutes / full)
                Box(Modifier.width(30.dp).height(hMax), contentAlignment = Alignment.BottomCenter) {
                    Canvas(Modifier.fillMaxSize()) {
                        val top = size.height - after.toPx()
                        if (p.changes) drawRoundRect(c.accent, size = Size(size.width, top - 2.dp.toPx()), cornerRadius = CornerRadius(8.dp.toPx()),
                            style = Stroke(1.2.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(2.dp.toPx(), 1.5.dp.toPx()))))
                        drawRoundRect(c.text, topLeft = Offset(0f, top), size = Size(size.width, after.toPx()), cornerRadius = CornerRadius(8.dp.toPx()))
                    }
                }
                Text("잠그면", style = DeepOff.type.caption.copy(fontSize = 11.sp), color = c.text3, modifier = Modifier.padding(top = 6.dp))
                Text(formatDuration(p.afterMinutes), style = DeepOff.type.caption.copy(fontWeight = FontWeight.Bold), color = c.text)
            }
        }
    }
}

@Suppress("unused")
private fun Modifier.square() = this.aspectRatio(1f)
