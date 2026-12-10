package pony.tothemoon.focusguard.social

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import pony.tothemoon.core.model.TimerInfo

/** docs/specs/privacy-perms.feature, section A: friends only, focus time and lock status only. */
class FriendSyncPolicyTest {
    private val allowedPayloadKeys = setOf(
        "uid", "nickname", "friendCode", "todayDate", "todayFocusMinutes", "weekKey", "weekFocusMinutes",
        "streakDays", "isFocusingNow", "focusStartEpochMs", "focusEndsAtEpochMs", "dailyFocusMinutes",
        "platform", "updatedAt",
    )

    private fun payload(focusing: Boolean, deleteMarker: Any = Any()) = buildFocusSyncPayload(
        uid = "user-1",
        nickname = "민지",
        friendCode = "ABCDEFGH",
        todayDate = "2026-12-10",
        weekKey = "2026-W50",
        todayFocusMinutes = 90,
        weekFocusMinutes = 400,
        streakDays = 3,
        isFocusingNow = focusing,
        focusStartEpochMs = 1_000L,
        dailyFocusMinutes = listOf(30, 90),
        updatedAt = "server timestamp",
        deleteMarker = deleteMarker,
        focusEndsAtEpochMs = 9_000L,
    )

    private fun entry(nick: String, today: Int, week: Int = 0, streak: Int = 0, focusing: Boolean = false) =
        FriendLeaderboardEntry(
            uid = nick, nickname = nick, friendCode = "", todayFocusMinutes = today, weekFocusMinutes = week,
            streakDays = streak, isFocusingNow = focusing, focusStartEpochMs = 0L,
        )

    @Test
    fun `친구가 없으면 동기화는 아무것도 올리지 않는다`() = runBlocking {
        var uploads = 0
        val result = syncOnlyWithFriends(friendCount = { 0 }, upload = { uploads++ })
        assertEquals(0, uploads)
        assertEquals(FriendSyncOutcome.SKIPPED_NO_FRIENDS, result.getOrThrow())
    }

    @Test
    fun `친구가 한 명이라도 있으면 동기화가 올린다`() = runBlocking {
        var uploads = 0
        val result = syncOnlyWithFriends(friendCount = { 1 }, upload = { uploads++ })
        assertEquals(1, uploads)
        assertEquals(FriendSyncOutcome.UPLOADED, result.getOrThrow())
    }

    @Test
    fun `친구 수를 알 수 없으면 아무것도 올리지 않는다`() = runBlocking {
        var uploads = 0
        val boom = IllegalStateException("offline")
        val result = syncOnlyWithFriends(friendCount = { throw boom }, upload = { uploads++ })
        assertEquals(0, uploads)
        assertSame(boom, result.exceptionOrNull())
    }

    @Test
    fun `동기화 payload에는 휴대폰 사용 시간과 앱 종류가 없다`() {
        val marker = Any()
        // Delete markers are not uploads: they only remove what older apps left.
        val uploaded = payload(focusing = false, deleteMarker = marker).filterValues { it !== marker }.keys
        for (field in listOf("todayUsageMinutes", "dailyUsageMinutes", "activityStatus", "isFocusing")) {
            assertFalse("$field must not be uploaded", field in uploaded)
        }
    }

    @Test
    fun `동기화 payload는 닉네임 캐릭터 집중 시간 잠금 상태만 담는다`() {
        val marker = Any()
        val p = payload(focusing = true, deleteMarker = marker)
        // Delete markers (old app-name fields) are the only extra keys; everything else is the allow-list.
        assertEquals(allowedPayloadKeys, p.filterValues { it !== marker }.keys)
        assertEquals(true, p["isFocusingNow"])
        assertEquals(1_000L, p["focusStartEpochMs"])
        assertEquals(9_000L, p["focusEndsAtEpochMs"])
        assertEquals(90, p["todayFocusMinutes"])
    }

    @Test
    fun `잠금 중이 아니면 끝나는 시각은 0이다`() {
        val p = payload(focusing = false)
        assertEquals(0L, p["focusStartEpochMs"])
        assertEquals(0L, p["focusEndsAtEpochMs"])
    }

    @Test
    fun `예전 사용 시간 필드는 모든 프로필 쓰기에서 지운다`() {
        val marker = Any()
        val usage = setOf("todayUsageMinutes", "dailyUsageMinutes", "activityStatus", "isFocusing")
        assertEquals(usage, LEGACY_USAGE_FIELDS.toSet())
        val written = withLegacyFieldDeletes(mapOf("uid" to "u"), marker)
        usage.forEach { assertSame(marker, written[it]) }
        assertEquals("u", written["uid"])
        // A one-field edit (photo, character) carries them too.
        val edit = profileEditPayload("characterId", "kkamangi", "ts", marker)
        usage.forEach { assertSame(marker, edit[it]) }
        assertEquals("kkamangi", edit["characterId"])
        assertEquals("ts", edit["updatedAt"])
        // The sync payload carries the same markers, so the next sync removes whatever an older app left behind.
        val synced = payload(focusing = false, deleteMarker = marker)
        usage.forEach { assertSame(marker, synced[it]) }
    }

    @Test
    fun `친구 순위 항목은 사용 시간 필드를 갖지 않는다`() {
        val names = FriendLeaderboardEntry::class.java.declaredFields.map { it.name }.toSet()
        for (field in listOf("todayUsageMinutes", "dailyUsageMinutes", "activityStatus")) {
            assertFalse("$field must not be read", field in names)
        }
        assertTrue("todayFocusMinutes" in names)
    }

    @Test
    fun `친구 순위는 집중 시간으로만 정렬한다`() {
        val ranked = rankFriends(
            listOf(
                entry("c", today = 10),
                entry("a", today = 60, week = 100, streak = 1),
                entry("b", today = 60, week = 100, streak = 5),
                entry("d", today = 60, week = 200),
            ),
        ).map { it.nickname }
        assertEquals(listOf("d", "b", "a", "c"), ranked)
    }

    @Test
    fun `잠금이 끝나는 시각은 지금에 남은 시간을 더한 값이다`() {
        val lock = TimerInfo(
            minutes = 60,
            startWallTimeMs = 1_000_000L,
            startElapsedRealtimeMs = 50_000L,
            startBootCount = 4,
        )
        // 10 minutes later on the same boot: 50 minutes are left, whatever the wall clock was moved to.
        val laterElapsed = 50_000L + 600_000L
        assertEquals(9_000_000L + 3_000_000L, lockEndsAtMs(lock, nowWallMs = 9_000_000L, nowElapsedMs = laterElapsed, bootCount = 4))
        // A finished lock and no lock have no end time.
        assertEquals(0L, lockEndsAtMs(lock, nowWallMs = 9_000_000L, nowElapsedMs = 50_000L + 3_600_000L, bootCount = 4))
        assertEquals(0L, lockEndsAtMs(null, nowWallMs = 9_000_000L, nowElapsedMs = 0L, bootCount = 4))
    }

    @Test
    fun `끝 시각이 지난 잠금은 친구에게 집중 중으로 보이지 않는다`() {
        val hour = 3_600_000L
        val start = 1_000_000_000L
        assertTrue(isStillFocusing(true, start, endsAtMs = start + hour, nowMs = start + hour - 1))
        assertFalse(isStillFocusing(true, start, endsAtMs = start + hour, nowMs = start + hour))
        // No end time (an older app), or one left over from an earlier lock: the 24 hour window decides.
        assertTrue(isStillFocusing(true, start, endsAtMs = 0L, nowMs = start + 2 * hour))
        assertTrue(isStillFocusing(true, start, endsAtMs = start - hour, nowMs = start + 2 * hour))
        assertFalse(isStillFocusing(true, start, endsAtMs = 0L, nowMs = start + 24 * hour + 1))
        assertFalse(isStillFocusing(false, start, endsAtMs = start + hour, nowMs = start))
    }

    @Test
    fun `친구 화면의 내 줄은 올리지 않아도 이 기기의 집중 시간을 보여 준다`() {
        val server = listOf(
            entry("friend", today = 50),
            entry("me", today = 0).copy(isMe = true),
        )
        val shown = withMyLocalFocus(server, todayMinutes = 90, weekMinutes = 300, streakDays = 4, isFocusing = true)
        // My row carries the local numbers and the order follows them; the friend's row is untouched.
        assertEquals(listOf("me", "friend"), shown.map { it.nickname })
        val me = shown.first()
        assertEquals(listOf(90, 300, 4), listOf(me.todayFocusMinutes, me.weekFocusMinutes, me.streakDays))
        assertTrue(me.isFocusingNow)
        assertEquals(server.first(), shown.last())
    }
}
