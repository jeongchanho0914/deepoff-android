package pony.tothemoon.core.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TimerInfoTest {

    @Test
    fun remainingMillis_defendsAgainstForwardWallClockTampering() {
        val startWall = 1_700_000_000_000L
        val startMono = 100_000L
        val duration = 60 * 60 * 1000L // 1 hour

        val timer = TimerInfo(
            hours = 1,
            startWallTimeMs = startWall,
            startElapsedRealtimeMs = startMono,
            durationMs = duration,
        )

        // 사용자가 기기 시계를 2시간 미래로 조작했지만 실제 경과 시간(단조 시계)은 10초뿐인 상황
        val tamperedWall = startWall + 2 * 60 * 60 * 1000L
        val realMono = startMono + 10_000L

        val remaining = timer.remainingMillis(nowWallMs = tamperedWall, nowElapsedMs = realMono)
        assertEquals(duration - 10_000L, remaining)
        assertTrue(timer.isActive(nowWallMs = tamperedWall, nowElapsedMs = realMono))
    }

    @Test
    fun remainingMillis_fallsBackToWallClockAfterReboot() {
        val startWall = 1_700_000_000_000L
        val startMono = 500_000L
        val duration = 60 * 60 * 1000L

        val timer = TimerInfo(
            hours = 1,
            startWallTimeMs = startWall,
            startElapsedRealtimeMs = startMono,
            durationMs = duration,
        )

        // 재부팅 후 elapsedRealtime이 10_000으로 초기화된 상황 (wall clock 20분 경과)
        val afterRebootWall = startWall + 20 * 60 * 1000L
        val afterRebootMono = 10_000L

        val remaining = timer.remainingMillis(nowWallMs = afterRebootWall, nowElapsedMs = afterRebootMono)
        assertEquals(40 * 60 * 1000L, remaining)
    }
}
