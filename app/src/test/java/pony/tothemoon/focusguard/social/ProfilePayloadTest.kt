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
            weekKey = "2026-W50",
            weekFocusMinutes = 600,
            streakDays = 4,
            isFocusingNow = false,
            focusStartEpochMs = 0L,
            dailyFocusMinutes = listOf(100, 120),
            platform = "android",
            updatedAt = "test timestamp",
        )

        assertFalse(payload.containsKey("currentAppName"))
        assertFalse(payload.containsKey("topApps"))
        assertFalse(payload.containsKey("activityStatus"))
        assertFalse(payload.containsKey("dailyUsageMinutes"))
        assertFalse(payload.containsKey("todayUsageMinutes"))
        // A profile write that has no lock end keeps whatever is stored.
        assertFalse(payload.containsKey("focusEndsAtEpochMs"))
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
            weekFocusMinutes = 99_999,
            streakDays = 100_000,
            isFocusingNow = false,
            focusStartEpochMs = 123L,
            focusEndsAtEpochMs = 456L,
            dailyFocusMinutes = List(10) { 5_000 },
            updatedAt = "server timestamp",
            deleteMarker = deleteMarker,
        )

        // The only values for app-name and usage fields are delete markers, so old documents are cleaned up.
        assertEquals(setOf("currentAppName", "topApps"), LEGACY_APP_NAME_FIELDS.toSet())
        LEGACY_APP_NAME_FIELDS.forEach { field -> assertSame(field, deleteMarker, payload[field]) }
        // Nothing else carries a delete marker or an app-like field.
        assertEquals((LEGACY_APP_NAME_FIELDS + LEGACY_USAGE_FIELDS).toSet(), payload.filterValues { it === deleteMarker }.keys)
        // Numbers are clamped before upload.
        assertEquals(1440, payload["todayFocusMinutes"])
        assertEquals(10080, payload["weekFocusMinutes"])
        assertEquals(3650, payload["streakDays"])
        assertEquals(0L, payload["focusStartEpochMs"])
        assertEquals(0L, payload["focusEndsAtEpochMs"])
        assertEquals(List(7) { 1440 }, payload["dailyFocusMinutes"])
    }

    private fun assertSame(field: String, expected: Any, actual: Any?) {
        org.junit.Assert.assertSame("$field must be a delete marker", expected, actual)
    }
}
