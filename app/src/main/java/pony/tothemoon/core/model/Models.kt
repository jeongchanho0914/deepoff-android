package pony.tothemoon.core.model

import android.os.SystemClock
import kotlinx.serialization.Serializable
import pony.tothemoon.core.safety.EmergencyWait
import pony.tothemoon.focusguard.core.time.BootSession
import pony.tothemoon.focusguard.core.time.ElapsedCheckpoint

@Serializable
data class AppInfo(
    val name: String,
    val packageName: String,
)

@Serializable
enum class LockType {
    PHONE_LOCK,
    APP_LOCK,
}

@Serializable
enum class LockTrigger {
    IMMEDIATE,
    RESERVED,
    REACTIVATE,
    QUICK_TILE,
}

/**
 * 잠금 세션 정보.
 * 업그레이드: System.currentTimeMillis() 외에 단조 증가 시계(startElapsedRealtimeMs)를 병행해
 * 사용자가 기기 시간을 임의로 미래로 돌려 잠금을 우회하는 시도를 차단합니다.
 */
@Serializable
data class TimerInfo(
    val hours: Int = 0,
    val minutes: Int = 0,
    val seconds: Int = 0,
    val lockType: LockType = LockType.PHONE_LOCK,
    val lockTrigger: LockTrigger = LockTrigger.IMMEDIATE,
    val blockedApps: List<AppInfo> = emptyList(),
    val startWallTimeMs: Long = System.currentTimeMillis(),
    val startElapsedRealtimeMs: Long = SystemClock.elapsedRealtime(),
    val durationMs: Long = ((hours * 3600L) + (minutes * 60L) + seconds) * 1000L,
    val isPomodoro: Boolean = false,
    val pomoFocusMinutes: Int = 50,
    val pomoBreakMinutes: Int = 10,
    val pomoTotalRounds: Int = 1,
    val pomoCurrentRound: Int = 1,
    val pomoIsBreakPhase: Boolean = false,
    val startBootCount: Int = -1,
    /** Remaining time saved on the monotonic clock, so a reboot subtracts only real elapsed time. */
    val checkpoint: ElapsedCheckpoint? = null,
    /** A running emergency-unlock wait, saved with the lock so it survives a reboot. */
    val emergencyWait: EmergencyWait? = null,
) {
    /**
     * 같은 부팅 세션에서는 단조 시계(elapsedRealtime)로 시간 조작을 방어하고,
     * 재부팅 이후(bootCount 불일치)에는 벽시계로 안전하게 남은 시간을 계산합니다.
     */
    fun remainingMillis(
        nowWallMs: Long = System.currentTimeMillis(),
        nowElapsedMs: Long = SystemClock.elapsedRealtime(),
        currentBootCount: Int = BootSession.currentBootCount,
    ): Long {
        if (durationMs <= 0L) return 0L
        val endWallMs = if (startWallTimeMs > 0L) startWallTimeMs + durationMs else 0L
        return BootSession.computeRemainingMillis(
            nowWallMs = nowWallMs,
            nowElapsedMs = nowElapsedMs,
            currentBootCount = currentBootCount,
            startWallMs = startWallTimeMs,
            startElapsedMs = startElapsedRealtimeMs,
            startBootCount = startBootCount,
            endWallMs = endWallMs,
            durationMs = durationMs,
            checkpoint = checkpoint,
        )
    }

    fun isActive(
        nowWallMs: Long = System.currentTimeMillis(),
        nowElapsedMs: Long = SystemClock.elapsedRealtime(),
        currentBootCount: Int = BootSession.currentBootCount,
    ): Boolean = remainingMillis(nowWallMs, nowElapsedMs, currentBootCount) > 0L

    fun sessionId(): Long = startWallTimeMs
}

@Serializable
enum class ShortFormPlatform(
    val packages: Set<String>,
    val triggerViewIds: Set<String>,
    val displayName: String,
) {
    YOUTUBE(
        packages = setOf("com.google.android.youtube", "app.revanced.android.youtube"),
        triggerViewIds = setOf("reel_recycler", "reel_watch_fragment_root"),
        displayName = "유튜브 쇼츠",
    ),
    INSTAGRAM(
        packages = setOf("com.instagram.android", "com.instagram.lite"),
        triggerViewIds = setOf("clips_viewer_view_pager"),
        displayName = "인스타그램 릴스",
    ),
    TIKTOK(
        packages = setOf("com.zhiliaoapp.musically", "com.ss.android.ugc.trill", "com.zhiliaoapp.musically.go"),
        triggerViewIds = setOf("viewpager", "feed_view_pager"),
        displayName = "틱톡",
    ),
}

/**
 * 1회 유료 설치 앱 정책에 따라 인앱 결제 '벌금 해제'를 제거하고
 * 행동 기반 심리적 마찰 미션(연타 누적 / 수학 문제 / 다짐 문장 타이핑)으로 업그레이드.
 */
@Serializable
enum class EmergencyDismissMission(val label: String) {
    NONE("긴급 해제 불가 (완전 잠금)"),
    TOUCH("터치 연타 해제 (일일 +400회 누적)"),
    MATH("수학 문제 5연속 풀기"),
    TYPING("집중 다짐 문장 직접 입력"),
}

@Serializable
enum class PromiseMode {
    COUNT,
    DURATION,
}
