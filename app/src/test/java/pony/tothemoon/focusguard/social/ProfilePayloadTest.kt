package pony.tothemoon.focusguard.social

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
}
