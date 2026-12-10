package pony.tothemoon.focusguard.ui.screens.model

import pony.tothemoon.core.safety.EmergencyUnlockSettings
import pony.tothemoon.focusguard.ui.components.formatDuration
import java.time.LocalTime
import java.time.ZoneId

enum class LockScope { WHOLE_PHONE, APPS_ONLY }

/** What the lock-confirm sheet shows (DESIGN.md §9). */
data class LockConfirmSheetModel(
    val title: String,
    /** "오후 9:40", or "내일 오후 1:58" past midnight (the sheet writes "<b>오후 9:40</b>까지 · 범위"). */
    val endTime: String,
    val scopeLabel: String,
    /** 잠겨요 row value. */
    val lockedValue: String,
    /** 일찍 풀려면 row value; null when emergency unlock is off. */
    val earlyUnlock: String?,
    val warningTitle: String?,
    val warningBody: String?,
    val holdMs: Long,
    /** "다음부터 묻지 않기", only while emergency unlock is on. */
    val showSkip: Boolean,
)

/**
 * The rules of the sheet shown before every manual lock. Emergency unlock on: a 1.2 s hold and an
 * optional "다음부터 묻지 않기". Off: always asked, a 2 s hold, a warning, no way to skip.
 */
object LockConfirmPolicy {
    const val HOLD_MS_EMERGENCY_ON = 1_200L
    const val HOLD_MS_EMERGENCY_OFF = 2_000L

    fun shouldAsk(emergencyEnabled: Boolean, confirmBeforeLock: Boolean): Boolean = !emergencyEnabled || confirmBeforeLock

    fun holdMs(emergencyEnabled: Boolean): Long = if (emergencyEnabled) HOLD_MS_EMERGENCY_ON else HOLD_MS_EMERGENCY_OFF

    /** The stored "잠그기 전에 확인" after a completed hold. */
    fun confirmBeforeLockAfterHold(emergencyEnabled: Boolean, skipChecked: Boolean, current: Boolean): Boolean =
        if (emergencyEnabled && skipChecked) false else current

    /** Turning emergency unlock off always brings the question back. */
    fun confirmBeforeLockAfterEmergencyChange(emergencyEnabled: Boolean, current: Boolean): Boolean =
        if (!emergencyEnabled) true else current

    fun scheduledTitle(name: String): String = "$name${KoreanText.objectParticle(name)} 지금 시작할까요?"

    /**
     * The sheet at the instant [nowMs]. The sheet re-reads the clock every minute ([nextTickDelayMs]) and once
     * more when the hold completes, and the lock starts at that same instant, so its end matches the sheet.
     */
    fun sheet(
        minutes: Int,
        scope: LockScope,
        appCount: Int,
        nowMs: Long,
        zone: ZoneId,
        emergency: EmergencyUnlockSettings,
        title: String? = null,
    ): LockConfirmSheetModel =
        build(minutes, scope, appCount, KoreanText.endAtMs(nowMs, nowMs + minutes * 60_000L, zone), emergency, title)

    /** Milliseconds until the wall clock's next minute (1..60 000), when the sheet's end time can change. */
    fun nextTickDelayMs(nowMs: Long): Long = MINUTE_MS - Math.floorMod(nowMs, MINUTE_MS)

    private const val MINUTE_MS = 60_000L

    fun sheet(
        minutes: Int,
        scope: LockScope,
        appCount: Int,
        now: LocalTime,
        emergency: EmergencyUnlockSettings,
        title: String? = null,
    ): LockConfirmSheetModel = build(minutes, scope, appCount, KoreanText.endAt(now, minutes), emergency, title)

    private fun build(
        minutes: Int,
        scope: LockScope,
        appCount: Int,
        end: String,
        emergency: EmergencyUnlockSettings,
        title: String?,
    ): LockConfirmSheetModel {
        val on = emergency.enabled
        return LockConfirmSheetModel(
            title = title ?: "${formatDuration(minutes)} 잠글까요?",
            endTime = end,
            scopeLabel = if (scope == LockScope.WHOLE_PHONE) "휴대폰 전체" else "고른 앱만",
            lockedValue = if (scope == LockScope.WHOLE_PHONE) "휴대폰 전체" else "고른 앱 ${appCount}개",
            earlyUnlock = if (on) "1.2초 꾹 누르고 ${formatDuration(emergency.waitMinutes)} 기다리기" else null,
            warningTitle = if (on) null else "긴급 해제가 꺼져 있어요",
            warningBody = if (on) null else "${end}까지 풀 수 없어요. 긴급전화·전화·알람만 쓸 수 있어요.",
            holdMs = holdMs(on),
            showSkip = on,
        )
    }
}
