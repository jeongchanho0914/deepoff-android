package pony.tothemoon.focusguard.ui

import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.provider.Settings
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.core.graphics.drawable.toBitmap
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PlayDisabled
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import pony.tothemoon.focusguard.ui.screens.model.OnboardingTerms
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

data class OnboardingAppUsage(
    val packageName: String,
    val label: String,
    val avgDailyMinutes: Int,
    val isSns: Boolean,
)

data class OnboardingUsageReport(
    val avgDailyMinutes: Int,
    val snsDailyMinutes: Int,
    val analyzedDays: Int,
    val topApps: List<OnboardingAppUsage>,
    val isEstimatedFallback: Boolean = false,
)

data class OnboardingProjection(
    val currentDailyMinutes: Int,
    val snsDailyMinutes: Int,
    val otherSavedDailyMinutes: Int,
    val savedDailyMinutes: Int,
    val afterDailyMinutes: Int,
    val reductionPercent: Int,
    val yearHours: Int,
    val yearDays: Int,
    val tenYearHours: Int,
    val tenYearDays: Int,
    val savedYearHours: Int,
    val savedYearDays: Int,
    val savedTenYearHours: Int,
    val savedTenYearDays: Int,
    val afterYearDays: Int,
    val afterTenYearDays: Int,
) {
    companion object {
        fun from(avgDailyMinutes: Int, snsDailyMinutes: Int): OnboardingProjection {
            val safeDaily = avgDailyMinutes.coerceAtLeast(30)
            val safeSns = snsDailyMinutes.coerceIn(0, safeDaily)

            // SNS 시간 100% 제거 + 전체 활동 약 55% 절감 목표
            val targetOverallSave = (safeDaily * 0.55).roundToInt()
            val savedDaily = maxOf(targetOverallSave, safeSns).coerceIn(1, safeDaily)
            val otherSaved = (savedDaily - safeSns).coerceAtLeast(0)
            val afterDaily = (safeDaily - savedDaily).coerceAtLeast(0)
            val reductionPct = ((savedDaily * 100.0) / safeDaily).roundToInt().coerceIn(55, 95)

            val yearHoursD = (safeDaily * 365.0) / 60.0
            val yearDaysD = yearHoursD / 24.0
            val tenYearHoursD = yearHoursD * 10.0
            val tenYearDaysD = yearDaysD * 10.0

            val savedYearHoursD = (savedDaily * 365.0) / 60.0
            val savedYearDaysD = savedYearHoursD / 24.0
            val savedTenYearHoursD = savedYearHoursD * 10.0
            val savedTenYearDaysD = savedYearDaysD * 10.0

            val afterYearDaysD = (afterDaily * 365.0) / 60.0 / 24.0
            val afterTenYearDaysD = afterYearDaysD * 10.0

            return OnboardingProjection(
                currentDailyMinutes = safeDaily,
                snsDailyMinutes = safeSns,
                otherSavedDailyMinutes = otherSaved,
                savedDailyMinutes = savedDaily,
                afterDailyMinutes = afterDaily,
                reductionPercent = reductionPct,
                yearHours = yearHoursD.roundToInt(),
                yearDays = yearDaysD.roundToInt(),
                tenYearHours = tenYearHoursD.roundToInt(),
                tenYearDays = tenYearDaysD.roundToInt(),
                savedYearHours = savedYearHoursD.roundToInt(),
                savedYearDays = savedYearDaysD.roundToInt(),
                savedTenYearHours = savedTenYearHoursD.roundToInt(),
                savedTenYearDays = savedTenYearDaysD.roundToInt(),
                afterYearDays = afterYearDaysD.roundToInt(),
                afterTenYearDays = afterTenYearDaysD.roundToInt(),
            )
        }
    }
}

object OnboardingAnalyzer {
    private val SNS_PACKAGES = setOf(
        "com.instagram.android",
        "com.instagram.barcelona",
        "com.google.android.youtube",
        "com.zhiliaoapp.musically",
        "com.ss.android.ugc.trill",
        "com.facebook.katana",
        "com.facebook.orca",
        "com.twitter.android",
        "com.snapchat.android",
        "com.reddit.frontpage",
        "com.pinterest",
        "tv.twitch.android.app",
        "com.navercorp.game.android.community",
        "kr.co.nowcom.mobile.afreeca",
        "com.discord",
        "com.everytime.v2",
        "com.teamblind.blind",
        "com.kakao.story",
        "com.nhn.android.band",
        "net.daum.android.cafe",
        "com.nhn.android.navercorp.cafe",
    )

    private val SNS_KEYWORDS = listOf(
        "instagram", "youtube", "tiktok", "musically", "facebook",
        "twitter", "snapchat", "reddit", "threads", "twitch", "discord",
        "chzzk", "afreeca", "everytime", "reels", "shorts",
    )

    fun isSnsPackage(packageName: String): Boolean {
        val lower = packageName.lowercase()
        if (lower in SNS_PACKAGES) return true
        return SNS_KEYWORDS.any { lower.contains(it) }
    }

    suspend fun analyzeRecentUsage(context: Context): OnboardingUsageReport = withContext(Dispatchers.IO) {
        val usm = context.getSystemService(Context.USAGE_STATS_SERVICE) as? UsageStatsManager
            ?: return@withContext fallbackReport()
        val pm = context.packageManager

        val launcherIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val launchablePkgs = runCatching {
            pm.queryIntentActivities(launcherIntent, 0)
                .mapNotNull { it.activityInfo?.packageName }
                .toSet()
        }.getOrDefault(emptySet())

        val zone = ZoneId.systemDefault()
        val today = LocalDate.now()
        val now = System.currentTimeMillis()

        fun queryDayMillis(startMs: Long, endMs: Long): Map<String, Long> {
            val events = runCatching { usm.queryEvents(startMs, endMs) }.getOrNull()
            if (events != null) {
                val activeStart = mutableMapOf<String, Long>()
                val totals = mutableMapOf<String, Long>()
                val ev = UsageEvents.Event()
                while (events.hasNextEvent()) {
                    events.getNextEvent(ev)
                    val pkg = ev.packageName ?: continue
                    when (ev.eventType) {
                        UsageEvents.Event.ACTIVITY_RESUMED -> activeStart[pkg] = ev.timeStamp
                        UsageEvents.Event.ACTIVITY_PAUSED,
                        UsageEvents.Event.ACTIVITY_STOPPED,
                        -> {
                            val st = activeStart.remove(pkg)
                            if (st != null && ev.timeStamp > st) {
                                val delta = (ev.timeStamp - st).coerceAtMost(4 * 60 * 60_000L)
                                totals[pkg] = (totals[pkg] ?: 0L) + delta
                            }
                        }
                    }
                }
                if (totals.isNotEmpty()) return totals
            }
            val stats = runCatching { usm.queryUsageStats(UsageStatsManager.INTERVAL_DAILY, startMs, endMs) }
                .getOrNull().orEmpty()
            return stats.groupBy { it.packageName }
                .mapValues { (_, list) -> list.sumOf { it.totalTimeInForeground } }
        }

        val perPkgTotalMs = mutableMapOf<String, Long>()
        var nonZeroDays = 0

        for (offset in 6 downTo 0) {
            val d = today.minusDays(offset.toLong())
            val start = d.atStartOfDay(zone).toInstant().toEpochMilli()
            val end = if (offset == 0) now else d.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
            val raw = queryDayMillis(start, end)
            val filtered = raw.filterKeys { pkg ->
                pkg != context.packageName &&
                    !pkg.contains("launcher", ignoreCase = true) &&
                    !pkg.contains("systemui", ignoreCase = true) &&
                    (launchablePkgs.isEmpty() || pkg in launchablePkgs)
            }
            val daySum = filtered.values.sum()
            if (daySum >= 5 * 60_000L) {
                nonZeroDays++
                filtered.forEach { (pkg, ms) ->
                    perPkgTotalMs[pkg] = (perPkgTotalMs[pkg] ?: 0L) + ms
                }
            }
        }

        if (nonZeroDays == 0 || perPkgTotalMs.isEmpty()) {
            return@withContext fallbackReport()
        }

        val avgDailyMs = (perPkgTotalMs.values.sum() / nonZeroDays).coerceAtMost(18 * 60 * 60_000L)
        val avgDailyMinutes = (avgDailyMs / 60_000L).toInt().coerceAtLeast(30)

        val snsTotalMs = perPkgTotalMs.filterKeys { isSnsPackage(it) }.values.sum()
        val snsDailyMinutes = ((snsTotalMs / nonZeroDays) / 60_000L).toInt().coerceIn(0, avgDailyMinutes)

        val topApps = perPkgTotalMs.entries
            .sortedByDescending { it.value }
            .take(5)
            .map { (pkg, totalMs) ->
                val label = runCatching {
                    val info = pm.getApplicationInfo(pkg, 0)
                    pm.getApplicationLabel(info).toString()
                }.getOrDefault(pkg.substringAfterLast('.'))
                OnboardingAppUsage(
                    packageName = pkg,
                    label = label,
                    avgDailyMinutes = ((totalMs / nonZeroDays) / 60_000L).toInt().coerceAtLeast(1),
                    isSns = isSnsPackage(pkg),
                )
            }

        OnboardingUsageReport(
            avgDailyMinutes = avgDailyMinutes,
            snsDailyMinutes = snsDailyMinutes,
            analyzedDays = nonZeroDays,
            topApps = topApps,
            isEstimatedFallback = false,
        )
    }

    private fun fallbackReport(): OnboardingUsageReport = OnboardingUsageReport(
        avgDailyMinutes = 300,
        snsDailyMinutes = 115,
        analyzedDays = 7,
        topApps = listOf(
            OnboardingAppUsage("com.google.android.youtube", "YouTube", 72, true),
            OnboardingAppUsage("com.instagram.android", "Instagram", 43, true),
            OnboardingAppUsage("com.kakao.talk", "카카오톡", 38, false),
            OnboardingAppUsage("com.android.chrome", "Chrome", 26, false),
            OnboardingAppUsage("com.nhn.android.search", "네이버", 19, false),
        ),
        isEstimatedFallback = true,
    )
}

private fun formatMinutesKorean(totalMinutes: Int): String {
    val h = totalMinutes / 60
    val m = totalMinutes % 60
    return when {
        h > 0 && m > 0 -> "${h}시간 ${m}분"
        h > 0 -> "${h}시간"
        else -> "${m}분"
    }
}

private fun formatDaysAsYearsMonths(days: Int): String {
    val years = days / 365
    val months = ((days % 365) / 30.4).roundToInt()
    return when {
        years > 0 && months > 0 -> "약 ${years}년 ${months}개월"
        years > 0 -> "약 ${years}년"
        months > 0 -> "약 ${months}개월"
        else -> "${days}일"
    }
}

@Composable
fun DeepOffOnboardingScreen(
    hasUsageStatsPermission: Boolean,
    onComplete: () -> Unit,
    onDeclineAndExit: () -> Unit,
) {
    val context = LocalContext.current
    var step by remember { mutableIntStateOf(0) }
    var waitingForPermissionReturn by remember { mutableStateOf(false) }
    var isAnalyzing by remember { mutableStateOf(false) }
    var report by remember { mutableStateOf<OnboardingUsageReport?>(null) }
    var termsChecked by remember { mutableStateOf(false) }

    // 권한 허용 후 앱으로 복귀하면 자동으로 1단계(실제 사용량 분석)로 진입
    LaunchedEffect(hasUsageStatsPermission, waitingForPermissionReturn) {
        if (hasUsageStatsPermission && waitingForPermissionReturn && step == 0) {
            waitingForPermissionReturn = false
            step = 1
        }
    }

    // 1단계 진입 시 실제 사용 기록 분석 + 매끄러운 스캔 애니메이션
    LaunchedEffect(step) {
        if (step == 1 && report == null) {
            isAnalyzing = true
            val analyzed = OnboardingAnalyzer.analyzeRecentUsage(context)
            delay(950)
            report = analyzed
            isAnalyzing = false
        }
    }

    val projection = remember(report) {
        val r = report ?: OnboardingUsageReport(300, 115, 7, emptyList(), true)
        OnboardingProjection.from(r.avgDailyMinutes, r.snsDailyMinutes)
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(FocusColors.BgBlack)
            .statusBarsPadding()
            .navigationBarsPadding(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 22.dp, vertical = 14.dp),
        ) {
            // 단계별 본문 (방향성 슬라이드 + 페이드 전환)
            AnimatedContent(
                targetState = step,
                modifier = Modifier.weight(1f),
                transitionSpec = {
                    if (targetState > initialState) {
                        (slideInHorizontally(tween(380, easing = FastOutSlowInEasing)) { it / 3 } + fadeIn(tween(320)))
                            .togetherWith(slideOutHorizontally(tween(300)) { -it / 4 } + fadeOut(tween(220)))
                    } else {
                        (slideInHorizontally(tween(380, easing = FastOutSlowInEasing)) { -it / 3 } + fadeIn(tween(320)))
                            .togetherWith(slideOutHorizontally(tween(300)) { it / 4 } + fadeOut(tween(220)))
                    }
                },
                label = "onboarding_step_content",
            ) { currentStep ->
                when (currentStep) {
                    0 -> OnboardingIntroStep(hasUsageStatsPermission = hasUsageStatsPermission)
                    1 -> OnboardingUsageAnalysisStep(isAnalyzing = isAnalyzing, report = report)
                    2 -> OnboardingCumulativeShockStep(projection = projection)
                    3 -> OnboardingSavingsStep(projection = projection)
                    else -> OnboardingTermsAndStartStep(
                        termsChecked = termsChecked,
                        onToggleTerms = { termsChecked = !termsChecked },
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            // 하단 액션 버튼 영역
            when (step) {
                0 -> {
                    Button(
                        onClick = {
                            if (hasUsageStatsPermission) {
                                step = 1
                            } else {
                                waitingForPermissionReturn = true
                                pony.tothemoon.core.usage.UsageAccess.openSettings(context)
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(56.dp),
                        shape = RoundedCornerShape(18.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = FocusColors.AccentBlue,
                            contentColor = FocusColors.PureWhite,
                        ),
                    ) {
                        Text(
                            text = if (hasUsageStatsPermission) "내 스마트폰 현실 확인하기" else "권한 허용하고 내 현실 확인하기",
                            fontSize = 15.5.sp,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                    if (!hasUsageStatsPermission) {
                        Text(
                            text = "정확한 일평균 사용 시간과 SNS 사용량 분석을 위해 최초 1회 권한이 필요합니다",
                            color = FocusColors.TextMuted,
                            fontSize = 11.5.sp,
                            textAlign = TextAlign.Center,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 8.dp),
                        )
                    }
                }

                1, 2, 3 -> {
                    val canProceed = !(step == 1 && isAnalyzing)
                    Button(
                        onClick = { if (canProceed) step++ },
                        enabled = canProceed,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(56.dp),
                        shape = RoundedCornerShape(18.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = FocusColors.AccentBlue,
                            contentColor = FocusColors.PureWhite,
                            disabledContainerColor = FocusColors.SurfaceElevated,
                            disabledContentColor = FocusColors.TextMuted,
                        ),
                    ) {
                        Text(
                            text = when (step) {
                                1 -> if (isAnalyzing) "사용 패턴 분석 중..." else "다음"
                                2 -> "DeepOff로 얼마나 되찾을까?"
                                else -> "다음"
                            },
                            fontSize = 15.5.sp,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }

                else -> {
                    Button(
                        onClick = { onComplete() },
                        enabled = termsChecked,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(56.dp),
                        shape = RoundedCornerShape(18.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = FocusColors.AccentBlue,
                            contentColor = FocusColors.PureWhite,
                            disabledContainerColor = FocusColors.SurfaceElevated,
                            disabledContentColor = FocusColors.TextMuted,
                        ),
                    ) {
                        Text(
                            text = "약관 동의하고 DeepOff 시작하기",
                            fontSize = 15.5.sp,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                    TextButton(
                        onClick = onDeclineAndExit,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            text = "동의 안 함 (앱 종료)",
                            color = FocusColors.TextMuted,
                            fontSize = 12.5.sp,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun OnboardingIntroStep(hasUsageStatsPermission: Boolean) {
    val infiniteTransition = rememberInfiniteTransition(label = "intro_aura")
    val orbitAngle by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(9000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "orbit_angle",
    )
    val pulse1 by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(2600, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "pulse_1",
    )
    val pulse2 by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(2600, delayMillis = 1300, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "pulse_2",
    )
    val floatY by infiniteTransition.animateFloat(
        initialValue = -6f,
        targetValue = 6f,
        animationSpec = infiniteRepeatable(
            animation = tween(2400, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "float_y",
    )

    val badgeEntrance = remember { Animatable(0f) }
    val titleEntrance = remember { Animatable(0f) }
    val subEntrance = remember { Animatable(0f) }

    LaunchedEffect(Unit) {
        badgeEntrance.animateTo(1f, spring(dampingRatio = 0.62f, stiffness = Spring.StiffnessMediumLow))
    }
    LaunchedEffect(Unit) {
        delay(180)
        titleEntrance.animateTo(1f, spring(dampingRatio = 0.72f, stiffness = Spring.StiffnessLow))
    }
    LaunchedEffect(Unit) {
        delay(360)
        subEntrance.animateTo(1f, tween(520, easing = FastOutSlowInEasing))
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        // 오비탈 펄스 & 글로우 히어로 애니메이션
        Box(
            modifier = Modifier
                .size(230.dp)
                .graphicsLayer {
                    scaleX = 0.78f + 0.22f * badgeEntrance.value
                    scaleY = 0.78f + 0.22f * badgeEntrance.value
                    alpha = badgeEntrance.value
                },
            contentAlignment = Alignment.Center,
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val center = Offset(size.width / 2f, size.height / 2f)
                val maxR = size.minDimension / 2f

                // 배경 방사형 오렌지 글로우
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            FocusColors.AccentBlue.copy(alpha = 0.30f),
                            FocusColors.AccentBlue.copy(alpha = 0.08f),
                            Color.Transparent,
                        ),
                        center = center,
                        radius = maxR,
                    ),
                    radius = maxR,
                    center = center,
                )

                // 확장되는 레이더 펄스 링 2겹
                listOf(pulse1, pulse2).forEach { p ->
                    val r = maxR * (0.36f + 0.62f * p)
                    drawCircle(
                        color = FocusColors.AccentBlue.copy(alpha = (1f - p) * 0.48f),
                        radius = r,
                        center = center,
                        style = Stroke(width = 2.dp.toPx()),
                    )
                }

                // 회전하는 오비탈 아크
                val orbitR = maxR * 0.64f
                drawArc(
                    brush = Brush.sweepGradient(
                        colors = listOf(
                            Color.Transparent,
                            FocusColors.AccentSoft.copy(alpha = 0.35f),
                            FocusColors.AccentBlue,
                            Color.Transparent,
                        ),
                        center = center,
                    ),
                    startAngle = orbitAngle,
                    sweepAngle = 210f,
                    useCenter = false,
                    topLeft = Offset(center.x - orbitR, center.y - orbitR),
                    size = Size(orbitR * 2f, orbitR * 2f),
                    style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round),
                )

                // 궤도 위 빛나는 위성 파티클 2개
                val rad1 = orbitAngle * PI / 180.0
                val p1 = Offset(
                    center.x + (orbitR * cos(rad1)).toFloat(),
                    center.y + (orbitR * sin(rad1)).toFloat(),
                )
                drawCircle(color = FocusColors.PureWhite, radius = 4.dp.toPx(), center = p1)
                drawCircle(color = FocusColors.AccentBlue.copy(alpha = 0.45f), radius = 10.dp.toPx(), center = p1)

                val rad2 = (orbitAngle + 180f) * PI / 180.0
                val p2 = Offset(
                    center.x + (orbitR * 0.82f * cos(rad2)).toFloat(),
                    center.y + (orbitR * 0.82f * sin(rad2)).toFloat(),
                )
                drawCircle(color = FocusColors.AccentSoft, radius = 3.dp.toPx(), center = p2)
            }

            // 중앙 부유 엠블럼
            Box(
                modifier = Modifier
                    .size(86.dp)
                    .graphicsLayer { translationY = floatY }
                    .clip(CircleShape)
                    .background(
                        Brush.verticalGradient(
                            listOf(Color(0xFFFF9333), FocusColors.AccentBlue, Color(0xFFD95A00)),
                        ),
                    )
                    .border(1.5.dp, Color.White.copy(alpha = 0.35f), CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Default.Lock,
                    contentDescription = "DeepOff",
                    tint = FocusColors.PureWhite,
                    modifier = Modifier.size(38.dp),
                )
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        Box(
            modifier = Modifier
                .graphicsLayer { alpha = badgeEntrance.value }
                .clip(RoundedCornerShape(999.dp))
                .background(FocusColors.DangerSubtle.copy(alpha = 0.16f))
                .border(1.dp, FocusColors.DangerSubtle.copy(alpha = 0.45f), RoundedCornerShape(999.dp))
                .padding(horizontal = 12.dp, vertical = 5.dp),
        ) {
            Text(
                text = "스마트폰 중독 현실 자각",
                color = Color(0xFFFF8A90),
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
            )
        }

        Spacer(modifier = Modifier.height(16.dp))

        Text(
            text = buildAnnotatedString {
                append("지금 이 순간에도\n당신의 인생은\n")
                withStyle(SpanStyle(color = FocusColors.AccentBlue)) {
                    append("화면 속으로 사라지고")
                }
                append(" 있습니다")
            },
            color = FocusColors.PureWhite,
            fontSize = 28.sp,
            fontWeight = FontWeight.ExtraBold,
            lineHeight = 36.sp,
            textAlign = TextAlign.Center,
            modifier = Modifier.graphicsLayer {
                alpha = titleEntrance.value
                translationY = (1f - titleEntrance.value) * 28f
            },
        )

        Spacer(modifier = Modifier.height(14.dp))

        Text(
            text = if (hasUsageStatsPermission) {
                "무의식적으로 켠 쇼츠·릴스·SNS.\n당신이 진짜로 버리고 있는 인생의 시간이 얼마인지\n지금 바로 냉정한 숫자로 마주해 보세요."
            } else {
                "\"잠깐만 봐야지\" 하고 넘긴 쇼츠와 릴스.\n당신이 실제로 빼앗긴 시간이 몇 달, 몇 년인지\n지금 바로 잔인할 정도로 정확하게 보여드릴게요."
            },
            color = FocusColors.TextSecondary,
            fontSize = 14.sp,
            lineHeight = 21.sp,
            textAlign = TextAlign.Center,
            modifier = Modifier.graphicsLayer {
                alpha = subEntrance.value
                translationY = (1f - subEntrance.value) * 18f
            },
        )
    }
}

@Composable
private fun OnboardingUsageAnalysisStep(
    isAnalyzing: Boolean,
    report: OnboardingUsageReport?,
) {
    if (isAnalyzing || report == null) {
        val infiniteTransition = rememberInfiniteTransition(label = "scan_anim")
        val sweep by infiniteTransition.animateFloat(
            initialValue = 0f,
            targetValue = 360f,
            animationSpec = infiniteRepeatable(tween(1300, easing = LinearEasing)),
            label = "scan_sweep",
        )
        Column(
            modifier = Modifier.fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Box(modifier = Modifier.size(136.dp), contentAlignment = Alignment.Center) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    drawCircle(
                        color = FocusColors.SurfaceElevated,
                        style = Stroke(width = 6.dp.toPx()),
                    )
                    drawArc(
                        brush = Brush.sweepGradient(
                            listOf(Color.Transparent, FocusColors.AccentSoft, FocusColors.AccentBlue),
                        ),
                        startAngle = sweep,
                        sweepAngle = 220f,
                        useCenter = false,
                        style = Stroke(width = 6.dp.toPx(), cap = StrokeCap.Round),
                    )
                }
                Icon(
                    imageVector = Icons.Default.AutoAwesome,
                    contentDescription = null,
                    tint = FocusColors.AccentBlue,
                    modifier = Modifier.size(36.dp),
                )
            }
            Spacer(modifier = Modifier.height(22.dp))
            Text(
                text = "최근 7일 스마트폰 사용 패턴 분석 중...",
                color = FocusColors.PureWhite,
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = "일평균 사용 시간과 SNS·숏폼 비중을 계산하고 있어요",
                color = FocusColors.TextSecondary,
                fontSize = 13.sp,
            )
        }
        return
    }

    val context = LocalContext.current
    val countAnim = remember(report) { Animatable(0f) }
    LaunchedEffect(report) {
        countAnim.animateTo(1f, tween(950, easing = FastOutSlowInEasing))
    }

    val shownDailyMins = (report.avgDailyMinutes * countAnim.value).roundToInt()
    val shownSnsMins = (report.snsDailyMinutes * countAnim.value).roundToInt()
    val maxAppMins = (report.topApps.maxOfOrNull { it.avgDailyMinutes } ?: 60).coerceAtLeast(1)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = "하루 평균 이만큼\n화면을 보고 있어요",
            color = FocusColors.PureWhite,
            fontSize = 26.sp,
            fontWeight = FontWeight.ExtraBold,
            lineHeight = 33.sp,
        )

        // 메인 일평균 사용 시간 카드
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(24.dp))
                .background(
                    Brush.verticalGradient(
                        listOf(Color(0xFF231812), FocusColors.CardSurface),
                    ),
                )
                .border(1.dp, FocusColors.AccentBlue.copy(alpha = 0.35f), RoundedCornerShape(24.dp))
                .padding(20.dp),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "하루 평균 스마트폰 사용 시간",
                    color = FocusColors.TextSecondary,
                    fontSize = 13.sp,
                )
                Text(
                    text = formatMinutesKorean(shownDailyMins),
                    color = FocusColors.PureWhite,
                    fontSize = 38.sp,
                    fontWeight = FontWeight.ExtraBold,
                )
                if (report.snsDailyMinutes > 0) {
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(12.dp))
                            .background(FocusColors.DangerSubtle.copy(alpha = 0.16f))
                            .padding(horizontal = 12.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(
                            text = "SNS · 숏폼 사용량",
                            color = Color(0xFFFF8A90),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Text(
                            text = "하루 ${formatMinutesKorean(shownSnsMins)}",
                            color = FocusColors.PureWhite,
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
            }
        }

        // 가장 많이 쓴 앱 TOP 5 (앱 아이콘 포함)
        if (report.topApps.isNotEmpty()) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(22.dp))
                    .background(FocusColors.CardSurface)
                    .border(1.dp, FocusColors.Divider, RoundedCornerShape(22.dp))
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    text = "가장 많은 시간을 쓴 앱 TOP ${report.topApps.size}",
                    color = FocusColors.PureWhite,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                )
                report.topApps.forEachIndexed { idx, app ->
                    val ratio = ((app.avgDailyMinutes.toFloat() / maxAppMins.toFloat()) * countAnim.value).coerceIn(0.06f, 1f)
                    val appIconBitmap = remember(app.packageName) {
                        runCatching {
                            context.packageManager
                                .getApplicationIcon(app.packageName)
                                .toBitmap(72, 72)
                                .asImageBitmap()
                        }.getOrNull()
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        if (appIconBitmap != null) {
                            Image(
                                bitmap = appIconBitmap,
                                contentDescription = app.label,
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(RoundedCornerShape(9.dp)),
                            )
                        } else {
                            Box(
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(RoundedCornerShape(9.dp))
                                    .background(FocusColors.SurfaceElevated),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = app.label.take(1).uppercase(),
                                    color = FocusColors.PureWhite,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Bold,
                                )
                            }
                        }
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(5.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    modifier = Modifier.weight(1f),
                                ) {
                                    Text(
                                        text = "${idx + 1}. ${app.label}",
                                        color = FocusColors.PureWhite,
                                        fontSize = 13.5.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    if (app.isSns) {
                                        Box(
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(6.dp))
                                                .background(FocusColors.DangerSubtle.copy(alpha = 0.22f))
                                                .padding(horizontal = 6.dp, vertical = 2.dp),
                                        ) {
                                            Text("SNS", color = Color(0xFFFF8A90), fontSize = 10.sp, fontWeight = FontWeight.Bold)
                                        }
                                    }
                                }
                                Text(
                                    text = formatMinutesKorean(app.avgDailyMinutes) + "/일",
                                    color = FocusColors.TextSecondary,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(7.dp)
                                    .clip(RoundedCornerShape(999.dp))
                                    .background(FocusColors.SurfaceElevated),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth(ratio)
                                        .fillMaxHeight()
                                        .clip(RoundedCornerShape(999.dp))
                                        .background(
                                            if (app.isSns) {
                                                Brush.horizontalGradient(listOf(FocusColors.DangerSubtle, FocusColors.AccentBlue))
                                            } else {
                                                Brush.horizontalGradient(listOf(FocusColors.AccentSoft, FocusColors.AccentBlue))
                                            },
                                        ),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun OnboardingCumulativeShockStep(projection: OnboardingProjection) {
    val anim = remember(projection) { Animatable(0f) }
    LaunchedEffect(projection) {
        anim.animateTo(1f, tween(1100, easing = FastOutSlowInEasing))
    }

    val yearDaysShown = (projection.yearDays * anim.value).roundToInt()
    val yearHoursShown = (projection.yearHours * anim.value).roundToInt()
    val tenYearDaysShown = (projection.tenYearDays * anim.value).roundToInt()
    val tenYearHoursShown = (projection.tenYearHours * anim.value).roundToInt()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = "이대로라면 앞으로 10년 중\n${formatDaysAsYearsMonths(projection.tenYearDays)}을 화면만 보게 돼요",
            color = FocusColors.PureWhite,
            fontSize = 24.sp,
            fontWeight = FontWeight.ExtraBold,
            lineHeight = 32.sp,
        )

        // 1년 / 10년 요약 카드 2열
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            CumulativeStatCard(
                modifier = Modifier.weight(1f),
                title = "1년 누적",
                bigDays = "약 ${yearDaysShown}일",
                subHours = "${"%,d".format(yearHoursShown)}시간",
                accent = FocusColors.AccentSoft,
            )
            CumulativeStatCard(
                modifier = Modifier.weight(1f),
                title = "10년 누적",
                bigDays = "약 ${tenYearDaysShown}일",
                subHours = "${"%,d".format(tenYearHoursShown)}시간",
                accent = FocusColors.DangerSubtle,
            )
        }

        // 1개월 -> 1년 -> 5년 -> 10년 누적 성장 그래프
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(22.dp))
                .background(FocusColors.CardSurface)
                .border(1.dp, FocusColors.Divider, RoundedCornerShape(22.dp))
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = "시간이 지날수록 쌓이는 스마트폰 시간 (일 환산)",
                color = FocusColors.TextSecondary,
                fontSize = 12.5.sp,
                fontWeight = FontWeight.SemiBold,
            )

            val monthDays = (projection.yearDays / 12.0).roundToInt().coerceAtLeast(1)
            val fiveYearDays = projection.yearDays * 5
            val points = listOf(
                "1개월" to monthDays,
                "1년" to projection.yearDays,
                "5년" to fiveYearDays,
                "10년" to projection.tenYearDays,
            )
            val maxDays = projection.tenYearDays.coerceAtLeast(1).toFloat()

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(175.dp),
            ) {
                Canvas(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(top = 18.dp, bottom = 26.dp, start = 8.dp, end = 8.dp),
                ) {
                    val chartW = size.width
                    val chartH = size.height
                    val slotW = chartW / points.size
                    val barW = (slotW * 0.44f).coerceAtMost(42.dp.toPx())

                    // 가로 가이드라인 3개
                    listOf(0.25f, 0.5f, 0.75f, 1f).forEach { frac ->
                        val y = chartH * (1f - frac)
                        drawLine(
                            color = Color.White.copy(alpha = 0.06f),
                            start = Offset(0f, y),
                            end = Offset(chartW, y),
                            strokeWidth = 1.dp.toPx(),
                        )
                    }

                    val curvePoints = mutableListOf<Offset>()
                    points.forEachIndexed { idx, (_, days) ->
                        val frac = (days / maxDays).coerceIn(0.05f, 1f) * anim.value
                        val barH = chartH * frac
                        val cx = slotW * idx + slotW / 2f
                        val topY = chartH - barH

                        drawRoundRect(
                            brush = Brush.verticalGradient(
                                colors = if (idx == points.lastIndex) {
                                    listOf(FocusColors.DangerSubtle, FocusColors.AccentBlue.copy(alpha = 0.75f))
                                } else {
                                    listOf(FocusColors.AccentSoft, FocusColors.AccentBlue.copy(alpha = 0.45f))
                                },
                                startY = topY,
                                endY = chartH,
                            ),
                            topLeft = Offset(cx - barW / 2f, topY),
                            size = Size(barW, barH),
                            cornerRadius = CornerRadius(10.dp.toPx(), 10.dp.toPx()),
                        )
                        curvePoints.add(Offset(cx, topY))
                    }

                    // 상단 추세선
                    if (curvePoints.size >= 2) {
                        val path = Path().apply {
                            moveTo(curvePoints.first().x, curvePoints.first().y)
                            for (i in 1 until curvePoints.size) {
                                val prev = curvePoints[i - 1]
                                val curr = curvePoints[i]
                                val midX = (prev.x + curr.x) / 2f
                                cubicTo(midX, prev.y, midX, curr.y, curr.x, curr.y)
                            }
                        }
                        drawPath(
                            path = path,
                            color = FocusColors.PureWhite.copy(alpha = 0.78f),
                            style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round),
                        )
                        curvePoints.forEach { pt ->
                            drawCircle(color = FocusColors.PureWhite, radius = 3.5.dp.toPx(), center = pt)
                        }
                    }
                }

                // 하단 라벨 + 상단 일수 표시
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.BottomCenter),
                ) {
                    points.forEach { (label, days) ->
                        Column(
                            modifier = Modifier.weight(1f),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Text(
                                text = "${(days * anim.value).roundToInt()}일",
                                color = FocusColors.PureWhite,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                            )
                            Text(
                                text = label,
                                color = FocusColors.TextMuted,
                                fontSize = 11.sp,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CumulativeStatCard(
    modifier: Modifier,
    title: String,
    bigDays: String,
    subHours: String,
    accent: Color,
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(20.dp))
            .background(FocusColors.CardSurface)
            .border(1.dp, accent.copy(alpha = 0.35f), RoundedCornerShape(20.dp))
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(title, color = FocusColors.TextSecondary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
        Text(bigDays, color = accent, fontSize = 23.sp, fontWeight = FontWeight.ExtraBold)
        Text(subHours, color = FocusColors.TextMuted, fontSize = 12.sp)
    }
}

@Composable
private fun OnboardingSavingsStep(projection: OnboardingProjection) {
    val anim = remember(projection) { Animatable(0f) }
    LaunchedEffect(projection) {
        anim.animateTo(1f, tween(1150, easing = FastOutSlowInEasing))
    }

    val savedYearDaysShown = (projection.savedYearDays * anim.value).roundToInt()
    val savedTenYearDaysShown = (projection.savedTenYearDays * anim.value).roundToInt()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = "SNS와 불필요한 시간 절감으로\n10년간 ${formatDaysAsYearsMonths(projection.savedTenYearDays)}을 되찾아요",
            color = FocusColors.PureWhite,
            fontSize = 23.sp,
            fontWeight = FontWeight.ExtraBold,
            lineHeight = 31.sp,
        )

        // 절감 내역 칩 2개
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(18.dp))
                    .background(FocusColors.CardSurface)
                    .border(1.dp, FocusColors.AccentBlue.copy(alpha = 0.35f), RoundedCornerShape(18.dp))
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text("1년마다 회복", color = FocusColors.TextSecondary, fontSize = 12.sp)
                Text("+${savedYearDaysShown}일", color = FocusColors.AccentBlue, fontSize = 24.sp, fontWeight = FontWeight.ExtraBold)
                Text("${"%,d".format(projection.savedYearHours)}시간 절약", color = FocusColors.TextMuted, fontSize = 11.5.sp)
            }
            Column(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(18.dp))
                    .background(
                        Brush.verticalGradient(listOf(Color(0xFF281A0E), FocusColors.CardSurface)),
                    )
                    .border(1.dp, FocusColors.AccentBlue.copy(alpha = 0.55f), RoundedCornerShape(18.dp))
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text("10년 누적 회복", color = FocusColors.AccentSoft, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                Text("+${savedTenYearDaysShown}일", color = FocusColors.PureWhite, fontSize = 24.sp, fontWeight = FontWeight.ExtraBold)
                Text(formatDaysAsYearsMonths(projection.savedTenYearDays), color = FocusColors.AccentSoft, fontSize = 11.5.sp)
            }
        }

        // Before vs After 비교 그래프 (10년 누적 곡선 + 절감 영역 음영)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(22.dp))
                .background(FocusColors.CardSurface)
                .border(1.dp, FocusColors.Divider, RoundedCornerShape(22.dp))
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "사용 시간 변화 비교",
                    color = FocusColors.PureWhite,
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.Bold,
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    LegendLine("현재 유지", FocusColors.DangerSubtle)
                    LegendLine("절감 후", FocusColors.AccentBlue)
                }
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(155.dp),
            ) {
                Canvas(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(top = 12.dp, bottom = 24.dp, start = 6.dp, end = 6.dp),
                ) {
                    val w = size.width
                    val h = size.height
                    val progress = anim.value
                    val maxVal = projection.tenYearDays.coerceAtLeast(1).toFloat()

                    val xFracs = listOf(0f, 0.25f, 0.62f, 1f)
                    val beforeVals = listOf(0f, projection.yearDays.toFloat(), projection.yearDays * 5f, projection.tenYearDays.toFloat())
                    val afterVals = listOf(0f, projection.afterYearDays.toFloat(), projection.afterYearDays * 5f, projection.afterTenYearDays.toFloat())

                    val beforePts = xFracs.indices.map { i ->
                        Offset(w * xFracs[i] * progress, h - (beforeVals[i] / maxVal) * h * 0.92f)
                    }
                    val afterPts = xFracs.indices.map { i ->
                        Offset(w * xFracs[i] * progress, h - (afterVals[i] / maxVal) * h * 0.92f)
                    }

                    // 두 곡선 사이 "되찾은 시간" 음영 채우기
                    val fillPath = Path().apply {
                        moveTo(beforePts.first().x, beforePts.first().y)
                        for (i in 1 until beforePts.size) lineTo(beforePts[i].x, beforePts[i].y)
                        for (i in afterPts.lastIndex downTo 0) lineTo(afterPts[i].x, afterPts[i].y)
                        close()
                    }
                    drawPath(
                        path = fillPath,
                        brush = Brush.verticalGradient(
                            colors = listOf(
                                FocusColors.AccentBlue.copy(alpha = 0.28f),
                                FocusColors.AccentBlue.copy(alpha = 0.04f),
                            ),
                        ),
                    )

                    // Before 곡선 (빨강)
                    val beforePath = Path().apply {
                        moveTo(beforePts.first().x, beforePts.first().y)
                        for (i in 1 until beforePts.size) lineTo(beforePts[i].x, beforePts[i].y)
                    }
                    drawPath(
                        path = beforePath,
                        color = FocusColors.DangerSubtle,
                        style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round),
                    )

                    // After 곡선 (오렌지)
                    val afterPath = Path().apply {
                        moveTo(afterPts.first().x, afterPts.first().y)
                        for (i in 1 until afterPts.size) lineTo(afterPts[i].x, afterPts[i].y)
                    }
                    drawPath(
                        path = afterPath,
                        color = FocusColors.AccentBlue,
                        style = Stroke(width = 3.5.dp.toPx(), cap = StrokeCap.Round),
                    )
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.BottomCenter),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text("시작", color = FocusColors.TextMuted, fontSize = 11.sp)
                    Text("1년", color = FocusColors.TextMuted, fontSize = 11.sp)
                    Text("5년", color = FocusColors.TextMuted, fontSize = 11.sp)
                    Text("10년", color = FocusColors.TextMuted, fontSize = 11.sp)
                }
            }

            // 일일 절감 요약
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(FocusColors.SurfaceElevated)
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column {
                    Text("하루 사용 시간 변화", color = FocusColors.TextSecondary, fontSize = 11.5.sp)
                    Text(
                        text = "${formatMinutesKorean(projection.currentDailyMinutes)}  →  ${formatMinutesKorean(projection.afterDailyMinutes)}",
                        color = FocusColors.PureWhite,
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.Bold,
                    )
                }
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .background(FocusColors.AccentBlue)
                        .padding(horizontal = 10.dp, vertical = 5.dp),
                ) {
                    Text(
                        text = "-${projection.reductionPercent}%",
                        color = FocusColors.PureWhite,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.ExtraBold,
                    )
                }
            }
        }
    }
}

@Composable
private fun LegendLine(label: String, color: Color) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
        Box(
            modifier = Modifier
                .width(12.dp)
                .height(3.dp)
                .clip(RoundedCornerShape(999.dp))
                .background(color),
        )
        Text(
            text = label,
            color = FocusColors.TextSecondary,
            fontSize = 11.5.sp,
            maxLines = 1,
            softWrap = false,
        )
    }
}

@Composable
private fun OnboardingTermsAndStartStep(
    termsChecked: Boolean,
    onToggleTerms: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = "마지막 단계",
            color = FocusColors.AccentSoft,
            fontSize = 13.sp,
            fontWeight = FontWeight.Bold,
        )
        Text(
            text = "DeepOff와 함께\n집중할 준비가 되셨나요?",
            color = FocusColors.PureWhite,
            fontSize = 25.sp,
            fontWeight = FontWeight.ExtraBold,
            lineHeight = 33.sp,
        )

        // 핵심 무기 3가지 요약
        OnboardingFeatureTile(
            icon = Icons.Default.PlayDisabled,
            title = "쇼츠 · 릴스 · 틱톡 자동 차단",
            subtitle = "무의식적으로 빨려 들어가는 숏폼 피드를 즉시 차단합니다",
        )
        OnboardingFeatureTile(
            icon = Icons.Default.Shield,
            title = "철벽 폰 잠금 & 바보폰 모드",
            subtitle = "잠금 중 우회·강제 종료 없이 온전히 공부와 작업에 몰입하세요",
        )
        OnboardingFeatureTile(
            icon = Icons.Default.AutoAwesome,
            title = "자동 예약 잠금 & 전담 AI 코치",
            subtitle = "수업·자습 스케줄에 맞춰 자동 실행되고 AI가 습관을 관리합니다",
        )

        // Shizuku 초기 설정 안내 팁 카드
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(18.dp))
                .background(FocusColors.AccentBlue.copy(alpha = 0.12f))
                .border(1.dp, FocusColors.AccentBlue.copy(alpha = 0.38f), RoundedCornerShape(18.dp))
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Image(
                painter = androidx.compose.ui.res.painterResource(id = pony.tothemoon.focusguard.R.drawable.ic_shizuku),
                contentDescription = "Shizuku",
                modifier = Modifier
                    .size(28.dp)
                    .clip(RoundedCornerShape(7.dp)),
            )
            Text(
                text = "Shizuku를 연결하면 복잡한 초기 권한 설정과 앱 업데이트를 한 번에 끝낼 수 있어요!",
                color = FocusColors.PureWhite,
                fontSize = 12.sp,
                lineHeight = 17.sp,
                fontWeight = FontWeight.Medium,
            )
        }

        // 베타 이용 약관 카드 (공개 웹 배포: 데이터가 어디에 있는지와 문의처만 알려요)
        val uriHandler = LocalUriHandler.current
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(20.dp))
                .background(FocusColors.CardSurface)
                .border(1.dp, FocusColors.AccentBlue.copy(alpha = 0.4f), RoundedCornerShape(20.dp))
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = OnboardingTerms.TITLE,
                color = FocusColors.PureWhite,
                fontSize = 14.5.sp,
                fontWeight = FontWeight.Bold,
            )
            Text(
                text = OnboardingTerms.SUBTITLE,
                color = FocusColors.AccentBlue,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
            )
            OnboardingTerms.POINTS.forEach { point ->
                Text(
                    text = "· $point",
                    color = FocusColors.TextSecondary,
                    fontSize = 12.5.sp,
                    lineHeight = 18.5.sp,
                )
            }
            Text(
                text = OnboardingTerms.CONTACT.removePrefix("https://"),
                color = FocusColors.AccentBlue,
                fontSize = 12.5.sp,
                fontWeight = FontWeight.SemiBold,
                textDecoration = TextDecoration.Underline,
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .clickable { runCatching { uriHandler.openUri(OnboardingTerms.CONTACT) } }
                    .padding(vertical = 4.dp),
            )

            // 동의 체크박스 영역
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(
                        if (termsChecked) FocusColors.AccentBlue.copy(alpha = 0.16f) else FocusColors.SurfaceElevated,
                    )
                    .border(
                        width = 1.dp,
                        color = if (termsChecked) FocusColors.AccentBlue else FocusColors.Divider,
                        shape = RoundedCornerShape(14.dp),
                    )
                    .clickable { onToggleTerms() }
                    .padding(horizontal = 12.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(22.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(if (termsChecked) FocusColors.AccentBlue else Color.Transparent)
                        .border(
                            width = 1.5.dp,
                            color = if (termsChecked) FocusColors.AccentBlue else FocusColors.TextMuted,
                            shape = RoundedCornerShape(6.dp),
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    if (termsChecked) {
                        Icon(
                            imageVector = Icons.Default.Check,
                            contentDescription = "동의함",
                            tint = FocusColors.PureWhite,
                            modifier = Modifier.size(15.dp),
                        )
                    }
                }
                Text(
                    text = OnboardingTerms.CONSENT,
                    color = FocusColors.PureWhite,
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        }
    }
}

@Composable
private fun OnboardingFeatureTile(
    icon: ImageVector,
    title: String,
    subtitle: String,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(FocusColors.CardSurface)
            .border(1.dp, FocusColors.Divider, RoundedCornerShape(18.dp))
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(
            modifier = Modifier
                .size(38.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(FocusColors.AccentBlue.copy(alpha = 0.15f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = FocusColors.AccentBlue,
                modifier = Modifier.size(20.dp),
            )
        }
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, color = FocusColors.PureWhite, fontSize = 13.5.sp, fontWeight = FontWeight.Bold)
            Text(subtitle, color = FocusColors.TextSecondary, fontSize = 11.5.sp, lineHeight = 16.sp)
        }
    }
}
