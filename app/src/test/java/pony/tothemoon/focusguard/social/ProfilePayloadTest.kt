package pony.tothemoon.focusguard.social

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ProfilePayloadTest {
    @Test
    fun `프로필 동기화 payload에는 앱 이름이 없다`() {
        val payload = buildProfilePayload(
            uid = "user-1",
            nickname = "민지",
            friendCode = "ABCDEFGH",
            todayDate = "2026-12-09",
            todayFocusMinutes = 120,
            todayUsageMinutes = 240,
            weekKey = "2026-W50",
            weekFocusMinutes = 600,
            streakDays = 4,
            isFocusingNow = false,
            focusStartEpochMs = 0L,
            dailyUsageMinutes = listOf(220, 240),
            dailyFocusMinutes = listOf(100, 120),
            activityStatus = ActivityStatus.IDLE,
            platform = "android",
            updatedAt = "test timestamp",
        )

        assertFalse(payload.containsKey("currentAppName"))
        assertFalse(payload.containsKey("topApps"))
        assertTrue(payload.containsKey("activityStatus"))
        assertTrue(payload.containsKey("dailyUsageMinutes"))
    }

    @Test
    fun `친구 순위 동기화는 앱 이름을 보내지 않고 예전 값을 지운다`() {
        val deleteMarker = Any()
        val payload = buildFocusSyncPayload(
            uid = "user-1",
            nickname = "민지",
            friendCode = "ABCDEFGH",
            todayDate = "2026-12-09",
            weekKey = "2026-W50",
            todayFocusMinutes = 9_999,
            todayUsageMinutes = -5,
            weekFocusMinutes = 99_999,
            streakDays = 100_000,
            isFocusingNow = false,
            focusStartEpochMs = 123L,
            dailyUsageMinutes = List(10) { 5_000 },
            dailyFocusMinutes = listOf(10, 20),
            activityStatus = "NOT_A_CATEGORY",
            updatedAt = "server timestamp",
            deleteMarker = deleteMarker,
        )

        // The only values for app-name fields are delete markers, so old documents are cleaned up.
        assertEquals(setOf("currentAppName", "topApps"), LEGACY_APP_NAME_FIELDS.toSet())
        LEGACY_APP_NAME_FIELDS.forEach { field -> assertSame(field, deleteMarker, payload[field]) }
        // Nothing else carries a delete marker or an app-like field.
        assertEquals(LEGACY_APP_NAME_FIELDS.toSet(), payload.filterValues { it === deleteMarker }.keys)
        // Only the category is sent, and numbers are clamped before upload.
        assertEquals(ActivityStatus.IDLE, payload["activityStatus"])
        assertEquals(1440, payload["todayFocusMinutes"])
        assertEquals(0, payload["todayUsageMinutes"])
        assertEquals(10080, payload["weekFocusMinutes"])
        assertEquals(3650, payload["streakDays"])
        assertEquals(0L, payload["focusStartEpochMs"])
        assertEquals(7, (payload["dailyUsageMinutes"] as List<*>).size)
    }

    private fun assertSame(field: String, expected: Any, actual: Any?) {
        org.junit.Assert.assertSame("$field must be a delete marker", expected, actual)
    }
}
