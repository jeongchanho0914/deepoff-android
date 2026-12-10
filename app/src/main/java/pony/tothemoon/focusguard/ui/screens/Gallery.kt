package pony.tothemoon.focusguard.ui.screens

import android.content.Intent
import pony.tothemoon.core.database.ReservedLockEntity
import pony.tothemoon.core.friendalarm.AlarmContent
import pony.tothemoon.core.friendalarm.AlarmPreset
import pony.tothemoon.core.friendalarm.FriendAlarm
import pony.tothemoon.core.friendalarm.FriendAlarmStatus
import pony.tothemoon.core.friendalarm.StoredAlarm
import pony.tothemoon.core.usage.AppOverage
import pony.tothemoon.core.usage.DayFocus
import pony.tothemoon.core.usage.EmotionStage
import pony.tothemoon.core.usage.EmotionState
import pony.tothemoon.core.usage.UsageSnapshot
import pony.tothemoon.focusguard.social.FriendLeaderboardEntry
import pony.tothemoon.focusguard.social.FriendRequestItem
import pony.tothemoon.focusguard.ui.screens.model.BlockedItem
import pony.tothemoon.focusguard.ui.screens.model.BlockedKind
import pony.tothemoon.focusguard.ui.screens.model.HomeCard
import pony.tothemoon.focusguard.ui.theme.HomeCardShape
import pony.tothemoon.focusguard.ui.theme.PaletteId
import pony.tothemoon.focusguard.ui.theme.ThemeMode
import java.time.LocalDate

/**
 * Debug-only launch options so a checker can screenshot every screen in every theme with one
 * `adb shell am start` each (see docs/DESIGN_SYSTEM.md "Screen gallery"). Release builds ignore them.
 *
 *   --es screen home|week|schedule|blocks|blocks-apps|friends|settings|profile|goals|alarms|alarm-send|
 *               confirm|confirm-off|lock|lock-off|lock-wait|lock-ready|alarm-ring
 *   --es card use|rec|char|lock   --ei stage 0..4   --ez sample true
 *   --es palette vermillion|purple|blue   --es mode dark|light|system   --ei shape 1|2|3
 */
data class DebugLaunch(
    val screen: String? = null,
    val card: HomeCard? = null,
    val stage: Int? = null,
    val sample: Boolean = false,
    val palette: PaletteId? = null,
    val mode: ThemeMode? = null,
    val shape: HomeCardShape? = null,
) {
    companion object {
        const val EXTRA_SCREEN = "gallery_screen"

        /**
         * The mood stage 0..4 from `--ei stage 3` or `--es stage 3` (the other extras are strings, so the
         * string form is the easy one to type; reading it as an int gave 0, 평온, whatever was asked).
         */
        fun stageOf(raw: Any?): Int? = when (raw) {
            is Int -> raw
            is String -> raw.trim().toIntOrNull()
            else -> null
        }?.coerceIn(0, 4)

        fun from(intent: Intent?): DebugLaunch? {
            val i = intent ?: return null
            if (!i.hasExtra("screen") && !i.hasExtra("palette") && !i.hasExtra("mode") && !i.hasExtra("sample")) return null
            return DebugLaunch(
                screen = i.getStringExtra("screen"),
                card = pony.tothemoon.focusguard.ui.screens.model.HomeCards.fromKey(i.getStringExtra("card")),
                stage = stageOf(@Suppress("DEPRECATION") i.extras?.get("stage")),
                sample = i.getBooleanExtra("sample", false),
                palette = PaletteId.fromKey(i.getStringExtra("palette")),
                mode = ThemeMode.fromKey(i.getStringExtra("mode")),
                shape = if (i.hasExtra("shape")) HomeCardShape.fromNumber(i.getIntExtra("shape", 1)) else null,
            )
        }
    }
}

/** Believable data for the gallery, matching the mockup, so screenshots don't depend on an account. */
object GallerySample {
    val me = MyProfile(nickname = "하늘", code = "K7Q2M9", characterId = "kkamangi")

    fun usage(nowMs: Long = System.currentTimeMillis()): UsageSnapshot {
        val min = 60_000L
        val perApp = linkedMapOf(
            "com.google.android.youtube" to 59 * min,
            "com.instagram.android" to 41 * min,
            "com.kakao.talk" to 38 * min,
            "com.nhn.android.search" to 21 * min,
        )
        val hourly = List(24) { h -> listOf(0, 0, 0, 0, 0, 0, 4, 9, 12, 6, 8, 10, 14, 9, 7, 11, 13, 10, 16, 21, 18, 0, 0, 0)[h] }
        return UsageSnapshot(
            dayKey = LocalDate.now(), accessGranted = true, computedAtMs = nowMs,
            totalMs = 191 * min, hourlyMinutes = hourly, yesterdaySameTimeMs = 218 * min,
            perAppMs = perApp, perCategoryMs = emptyMap(),
            appLabels = mapOf(
                "com.google.android.youtube" to "유튜브", "com.instagram.android" to "인스타그램",
                "com.kakao.talk" to "카카오톡", "com.nhn.android.search" to "네이버",
            ),
            yesterdayTotalMs = 245 * min, yesterdayPerAppMs = emptyMap(),
        )
    }

    fun emotion(stage: Int?): EmotionState {
        val s = EmotionStage.of(stage ?: 2)
        return EmotionState(s, s, s, AppOverage("com.google.android.youtube", 57 * 60_000L, 40), "유튜브 목표 40분을 17분 넘었어요", false)
    }

    fun focusDays(today: LocalDate = LocalDate.now()): List<DayFocus> = (0 until 105).map { d ->
        val date = today.minusDays(d.toLong())
        val m = when {
            d < 12 -> listOf(95, 140, 60, 170, 35, 120, 80, 155, 45, 110, 130, 70)[d]
            (d * 7 + 3) % 5 == 0 -> 0
            else -> (d * 37) % 190
        }
        DayFocus(date, m)
    }

    fun blocked(nowMs: Long = System.currentTimeMillis()): List<BlockedItem> = listOf(
        BlockedItem(nowMs - 4 * 60_000L, "com.google.android.youtube", BlockedKind.SHORTS),
        BlockedItem(nowMs - 33 * 60_000L, "com.instagram.android", BlockedKind.REELS),
        BlockedItem(nowMs - 71 * 60_000L, "com.zhiliaoapp.musically", BlockedKind.APP),
    )

    val reservations: List<ReservationRow> = listOf(
        ReservationRow(ReservedLockEntity(id = 1, startHour = 23, startMinute = 0, endHour = 7, endMinute = 0, daysOfWeek = "1,2,3,4,5,6,7", repeatType = "DAILY", label = "잠들기 전"), 86),
        ReservationRow(ReservedLockEntity(id = 2, startHour = 9, startMinute = 0, endHour = 12, endMinute = 0, daysOfWeek = "1,2,3,4,5", label = "오전 공부"), 75),
        ReservationRow(ReservedLockEntity(id = 3, startHour = 14, startMinute = 0, endHour = 17, endMinute = 0, daysOfWeek = "6,7", label = "주말 작업", isEnabled = false), null),
    )

    val friends: List<FriendLeaderboardEntry> = listOf(
        entry("me", "하늘", 142, "kkamangi", isMe = true),
        entry("u1", "지호", 186, "juhongi", focusing = true),
        entry("u2", "서연", 95, "boksunga"),
        entry("u3", "민준", 64, "bulkkot"),
        entry("u4", "하은", 21, "saessak"),
    )

    private fun entry(uid: String, name: String, today: Int, ch: String, isMe: Boolean = false, focusing: Boolean = false) = FriendLeaderboardEntry(
        uid = uid, nickname = name, friendCode = "", todayFocusMinutes = today, weekFocusMinutes = today * 5,
        streakDays = 3, isFocusingNow = focusing, focusStartEpochMs = 0L, isMe = isMe, characterId = ch,
    )

    val requests = listOf(FriendRequestItem("u9", "dain", "다인", "P3X8L2", 1L))

    fun received(nowMs: Long = System.currentTimeMillis()) = listOf(
        StoredAlarm(FriendAlarm("a1", "u1", "me", AlarmContent.preset(AlarmPreset.WAKE), nowMs - 60_000L, nowMs - 3_600_000L, FriendAlarmStatus.DELIVERED), "지호", "juhongi"),
        StoredAlarm(FriendAlarm("a2", "u2", "me", AlarmContent.preset(AlarmPreset.WATER), nowMs - 7_200_000L, nowMs - 9_000_000L, FriendAlarmStatus.DISMISSED), "서연", "boksunga"),
    )

    fun sent(nowMs: Long = System.currentTimeMillis()) = listOf(
        FriendAlarm("s1", "me", "u3", AlarmContent.preset(AlarmPreset.FOCUS), nowMs + 1_800_000L, nowMs - 60_000L, FriendAlarmStatus.PENDING),
        FriendAlarm("s2", "me", "u1", AlarmContent.preset(AlarmPreset.SLEEP), nowMs - 86_400_000L, nowMs - 90_000_000L, FriendAlarmStatus.DISMISSED),
    )
}
