package pony.tothemoon.focusguard.social

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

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
}
