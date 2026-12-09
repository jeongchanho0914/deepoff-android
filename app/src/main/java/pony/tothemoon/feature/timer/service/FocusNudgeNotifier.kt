package pony.tothemoon.feature.timer.service

import android.Manifest
import android.app.KeyguardManager
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import pony.tothemoon.focusguard.MainActivity
import pony.tothemoon.focusguard.R
import pony.tothemoon.focusguard.initializer.NUDGE_NOTIFICATION_CHANNEL_ID
import java.time.LocalDate
import java.time.LocalTime

/**
 * 폰 화면이 켜져 있고 잠금 해제된 상태에서만 동작하는 DeepOff 공부 자극 알리미:
 * - 설정에서 ON/OFF (기본 ON) 및 말투 선택(SOFT = 부드럽게 / HARD = 자극적으로)
 * - 제한 앱 사용 시: 하루 한도의 25% / 50% / 75% / 100% 도달 시 알림
 * - 딴짓/연속 사용 & 폰 사용 중: 15분 단위로 시간대별 자연스러운 알림
 * - 숏폼 감지·차단 시: 즉시 절제 알림 (3분 쿨다운)
 */
object FocusNudgeNotifier {

    private const val PREFS_NAME = "deepoff_nudge_prefs"
    private var lastShortFormNudgeAt = 0L
    private var lastMindlessNudgeAt = 0L

    // ===== 부드럽게 (SOFT) =====
    private val SOFT_MORNING_NUDGES = listOf(
        "오늘 하루, 가볍게 시작해볼까요?" to "아침에 폰부터 길게 보면 하루가 금방 피곤해져요. 잠깐 내려놓고 할 일부터 챙겨보세요.",
        "지금 딱 집중하기 좋은 시간이에요" to "25분만 폰을 덮어두면 오전 흐름이 훨씬 깔끔하게 잡힐 거예요.",
        "잠깐, 습관적으로 켠 건 아니죠?" to "딱 볼 것만 확인하고 바로 화면 꺼두면 기분이 훨씬 개운해요.",
    )
    private val SOFT_AFTERNOON_NUDGES = listOf(
        "벌써 15분째 화면 보고 있어요" to "잠깐 고개 들고 눈도 쉬어줄 겸, 지금 하려던 일로 돌아가볼까요?",
        "딱 30분만 집중하고 다시 봐도 늦지 않아요" to "지금 멈추는 게 제일 쉽습니다. 잠깐만 폰 내려놓아 보세요.",
        "혹시 무의식적으로 스크롤 중인가요?" to "목적 없이 보고 있었다면 지금 바로 끄는 게 제일 잘하는 선택이에요.",
        "잠깐 쉬어가는 타이밍" to "짧은 영상 대신 물 한 잔 마시고 다시 집중 흐름 잡아보세요.",
    )
    private val SOFT_EVENING_NUDGES = listOf(
        "오늘 마무리 잘하고 있나요?" to "저녁 시간은 폰 보다가 순식간에 지나가요. 남은 할 일부터 가볍게 끝내볼까요?",
        "지금 20분만 집중해도 충분해요" to "길게 하려고 부담 갖지 말고, 딱 한 번만 짧게 잠그고 시작해 보세요.",
        "오늘 하루 고생 많았어요" to "그래도 폰만 보다 하루가 끝나면 아쉽잖아요. 잠깐 내려놓고 쉬어가요.",
    )
    private val SOFT_NIGHT_NUDGES = listOf(
        "이제 슬슬 폰 내려놓을 시간이에요" to "밤늦게 화면을 계속 보면 내일 아침이 훨씬 무거워져요. 오늘은 여기까지 해요.",
        "늦은 밤 스크롤은 끝이 없어요" to "딱 지금 끄고 눈 감으면 내일 컨디션이 완전히 달라질 거예요.",
        "오늘도 수고했어요, 이제 쉬어요" to "마지막 하나만 더 보려다 1시간 지나기 전에 지금 덮어두는 게 좋아요.",
    )
    private val SOFT_SHORTFORM_MESSAGES = listOf(
        "잠깐만 본다는 게 30분 금방 지나가요. 대신 끊어드렸으니 하던 일로 돌아가요.",
        "무한 스크롤 시작되기 전에 바로 막아두었어요. 지금 멈춘 거 잘했어요.",
        "쇼츠·릴스 잠깐 닫아두었어요. 눈 잠깐 쉬고 원래 하려던 걸 이어가 보세요.",
    )

    // ===== 자극적으로 (HARD) =====
    private val HARD_MORNING_NUDGES = listOf(
        "아침부터 폰에 시간 버릴 건가요?" to "남들 벌써 책상 앞에 앉아 있을 때 화면만 넘기고 있으면 오늘도 똑같이 끝납니다.",
        "지금 폰 내려놓지 않으면 오전 통째로 날아가요" to "딱 5분만 보려던 게 매번 1시간 됐잖아요. 지금 바로 끄세요.",
        "오늘도 미루기 시작인가요?" to "계획만 세우고 폰 붙잡고 있으면 아무것도 안 바뀝니다. 지금 바로 잠그세요.",
    )
    private val HARD_AFTERNOON_NUDGES = listOf(
        "방금 15분, 아무것도 안 남았죠?" to "지금 스크롤 내리는 동안 목표는 계속 멀어지고 있습니다. 당장 폰 덮으세요.",
        "경쟁자는 지금 공부하고 있습니다" to "짧은 영상 몇 개 보는 사이에 격차는 계속 벌어져요. 정신 차리고 책상 보세요.",
        "또 습관적으로 폰 켰네요" to "이러다 저녁 돼서 '오늘 뭐 했지' 후회할 거 뻔하잖아요. 지금 끊으세요.",
        "시간은 기다려 주지 않습니다" to "지금 버린 30분은 절대 안 돌아옵니다. 바로 DeepOff 켜고 집중하세요.",
    )
    private val HARD_EVENING_NUDGES = listOf(
        "오늘 목표, 아직도 안 끝냈죠?" to "저녁까지 폰만 보다 하루 버리면 내일 아침에도 똑같이 후회합니다. 지금 끝내세요.",
        "변명은 이제 그만, 바로 시작하세요" to "피곤하다는 핑계로 폰만 2시간 보는 게 더 지칩니다. 딱 30분만 잠그고 끝내요.",
        "하루가 다 가고 있습니다" to "남은 시간이라도 제대로 쓰지 않으면 오늘 하루 통째로 공치는 겁니다.",
    )
    private val HARD_NIGHT_NUDGES = listOf(
        "이 시간에 폰 보면 내일도 망합니다" to "지금 하나만 더 보고 자려다 새벽 넘기고 내일 하루 종일 졸릴 겁니다. 당장 끄세요.",
        "밤늦게까지 폰 붙잡고 뭐 하는 건가요?" to "지금 보는 영상, 내일 아침이면 하나도 기억 안 납니다. 바로 덮고 자세요.",
        "내일 아침 후회 예약 중" to "지금 바로 화면 끄지 않으면 내일 컨디션도, 공부도 둘 다 놓칩니다.",
    )
    private val HARD_SHORTFORM_MESSAGES = listOf(
        "또 쇼츠에 뇌 녹이려 했죠? 바로 끊어놨으니 정신 차리고 할 일 하세요.",
        "숏폼 1분만 본다는 거짓말, 스스로도 안 믿잖아요. 지금 당장 책상 보세요.",
        "남들 인생 구경할 시간에 본인 인생부터 챙기세요. 숏폼 강제 종료했습니다.",
    )

    private fun isStudyNudgeEnabled(context: Context): Boolean =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getBoolean("study_nudge_enabled", true)

    private fun isHardTone(context: Context): Boolean =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString("study_nudge_tone", "SOFT") == "HARD"

    @Volatile
    var isDumbPhoneOrPhoneLockActive: Boolean = false

    private fun isScreenOnAndUnlocked(context: Context): Boolean {
        if (isDumbPhoneOrPhoneLockActive ||
            LockScreenService.isLockOverlayActive ||
            LockScreenService.isOverlayCurrentlyVisible
        ) {
            return false
        }
        val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager ?: return false
        val km = context.getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager
        return pm.isInteractive && (km == null || !km.isKeyguardLocked)
    }

    fun notifyShortFormBlocked(context: Context, platformName: String) {
        if (!isStudyNudgeEnabled(context) || !isScreenOnAndUnlocked(context)) return
        val now = System.currentTimeMillis()
        if (now - lastShortFormNudgeAt < 3 * 60_000L) return
        lastShortFormNudgeAt = now
        val hard = isHardTone(context)
        val title = if (hard) "$platformName 숏폼 강제 차단됨" else "$platformName 숏폼을 잠시 닫았어요"
        val body = (if (hard) HARD_SHORTFORM_MESSAGES else SOFT_SHORTFORM_MESSAGES).random()
        sendNotification(context = context, id = 4101, title = title, body = body)
    }

    /**
     * 제한 앱 사용량이 하루 한도의 25% / 50% / 75% / 100%에 도달했을 때 알림 발송.
     */
    fun notifyLimitedAppThreshold(
        context: Context,
        contractId: Int,
        appName: String,
        usedMinutes: Int,
        limitMinutes: Int,
    ) {
        if (!isStudyNudgeEnabled(context) || !isScreenOnAndUnlocked(context)) return
        if (limitMinutes <= 0) return
        val pct = (usedMinutes * 100) / limitMinutes
        val tier = when {
            pct >= 100 -> 100
            pct in 75..99 -> 75
            pct in 50..74 -> 50
            pct in 25..49 -> 25
            else -> return
        }
        val today = LocalDate.now().toString()
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val key = "limit_${today}_${contractId}_$tier"
        if (prefs.getBoolean(key, false)) return
        prefs.edit().putBoolean(key, true).apply()

        val hard = isHardTone(context)
        val remain = (limitMinutes - usedMinutes).coerceAtLeast(1)
        val (title, body) = if (hard) {
            when (tier) {
                100 -> "$appName 오늘 시간 끝났습니다 (100%)" to "정해둔 ${limitMinutes}분을 전부 써서 차단했습니다. 더 미련 두지 말고 지금 할 일 하세요."
                75 -> "$appName 이제 ${remain}분밖에 안 남았어요" to "${limitMinutes}분 중 ${usedMinutes}분이나 썼습니다. 여기서 못 끊으면 오늘도 실패예요."
                50 -> "$appName 벌써 절반 날렸네요 (50%)" to "${limitMinutes}분 중 ${usedMinutes}분 경과. 남은 ${remain}분까지 다 태우기 전에 그만 보세요."
                else -> "$appName 벌써 ${usedMinutes}분째 쓰고 있어요" to "오늘 한도(${limitMinutes}분)의 25%가 벌써 지나갔습니다. 진짜 꼭 봐야 하는 거 맞나요?"
            }
        } else {
            when (tier) {
                100 -> "$appName 오늘 사용 시간을 다 썼어요 (100%)" to "오늘 정해둔 ${limitMinutes}분을 모두 사용해서 잠시 닫아두었어요. 이제 할 일에 집중해 볼까요?"
                75 -> "$appName, 이제 ${remain}분 남았어요" to "오늘 정해둔 ${limitMinutes}분 중 ${usedMinutes}분을 썼어요. 지금 마무리하면 딱 깔끔해요."
                50 -> "$appName 벌써 절반 썼어요" to "하루 ${limitMinutes}분 중 ${usedMinutes}분째예요. 남은 ${remain}분은 꼭 필요할 때 아껴 써보세요."
                else -> "$appName ${usedMinutes}분째 사용 중이에요" to "오늘 한도(${limitMinutes}분)의 4분의 1을 썼어요. 볼 일 끝났으면 잠깐 내려놓아 보세요."
            }
        }
        sendNotification(context, id = 4200 + (contractId % 100), title = title, body = body)
    }

    /**
     * 제한 앱·비생산 앱을 15분 단위로 연속 사용 중일 때 알림 발송.
     */
    fun notifyMindlessContinuousUse(context: Context, appLabel: String, continuousMinutes: Int) {
        if (!isStudyNudgeEnabled(context) || !isScreenOnAndUnlocked(context)) return
        val now = System.currentTimeMillis()
        if (now - lastMindlessNudgeAt < 15 * 60_000L) return
        lastMindlessNudgeAt = now
        val rounded = ((continuousMinutes / 15).coerceAtLeast(1)) * 15
        val hard = isHardTone(context)
        val (title, body) = if (hard) {
            "$appLabel ${rounded}분째 붙잡고 있네요" to "이 시간이면 문제 몇 개는 더 풀었습니다. 지금 당장 끄고 원래 할 일 하세요."
        } else {
            "$appLabel 벌써 ${rounded}분째 보고 있어요" to "혹시 목적 없이 계속 보고 있었다면, 지금 잠깐 끄고 하던 일로 돌아가 볼까요?"
        }
        sendNotification(context, id = 4301, title = title, body = body)
    }

    /**
     * 폰 화면이 켜져 있고 잠금 해제된 상태라면 언제든지 15분 단위로 시간대별 알림 발송.
     * 중복 수신(앱 + 접근성 서비스) 시 같은 분에는 1회만 카운트한다.
     */
    fun maybeSendPeriodicNudge(context: Context) {
        if (!isStudyNudgeEnabled(context) || !isScreenOnAndUnlocked(context)) return
        if (LockScreenService.isPhoneCallActive) return

        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val currentMinuteBucket = System.currentTimeMillis() / 60_000L
        val lastBucket = prefs.getLong("last_tick_minute_bucket", -1L)
        if (currentMinuteBucket == lastBucket) return

        val activeMins = prefs.getInt("screen_on_minutes_counter", 0) + 1
        if (activeMins < 15) {
            prefs.edit()
                .putLong("last_tick_minute_bucket", currentMinuteBucket)
                .putInt("screen_on_minutes_counter", activeMins)
                .apply()
            return
        }

        val hard = isHardTone(context)
        val hour = LocalTime.now().hour
        val pool = if (hard) {
            when (hour) {
                in 6..11 -> HARD_MORNING_NUDGES
                in 12..17 -> HARD_AFTERNOON_NUDGES
                in 18..22 -> HARD_EVENING_NUDGES
                else -> HARD_NIGHT_NUDGES
            }
        } else {
            when (hour) {
                in 6..11 -> SOFT_MORNING_NUDGES
                in 12..17 -> SOFT_AFTERNOON_NUDGES
                in 18..22 -> SOFT_EVENING_NUDGES
                else -> SOFT_NIGHT_NUDGES
            }
        }
        val lastIdx = prefs.getInt("last_periodic_nudge_idx", -1)
        val candidates = pool.indices.filter { it != lastIdx }.ifEmpty { pool.indices.toList() }
        val chosenIdx = candidates.random()
        prefs.edit()
            .putLong("last_tick_minute_bucket", currentMinuteBucket)
            .putInt("screen_on_minutes_counter", 0)
            .putInt("last_periodic_nudge_idx", chosenIdx)
            .apply()

        // 35% 확률로 실존 인물·고전 명언 어록을 함께 섞어 자연스러운 공부 자극 제공
        val useQuote = kotlin.random.Random.nextInt(100) < 35
        val (title, body) = if (useQuote) {
            val authoredQuotes = DEEPOFF_QUOTES.filter { !it.author.isNullOrBlank() }
            val q = authoredQuotes.random()
            val t = if (hard) "잠깐 멈추고 읽어보세요 — ${q.author}" else "오늘의 한 줄 — ${q.author}"
            t to q.text
        } else {
            pool[chosenIdx]
        }
        sendNotification(context, id = 4401, title = title, body = body)
    }

    private fun sendNotification(context: Context, id: Int, title: String, body: String) {
        if (!isScreenOnAndUnlocked(context)) return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS,
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) return
        }
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        val openIntent = Intent(context, MainActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        }
        val pi = PendingIntent.getActivity(
            context,
            id,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val notification = NotificationCompat.Builder(context, NUDGE_NOTIFICATION_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_tile_lock)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(pi)
            .build()
        runCatching { manager.notify(id, notification) }
    }
}
