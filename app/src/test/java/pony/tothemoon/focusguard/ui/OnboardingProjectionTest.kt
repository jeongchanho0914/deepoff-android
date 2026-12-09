package pony.tothemoon.focusguard.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime

class OnboardingProjectionTest {

    @Test
    fun formatsLockEndTimeAcrossDayMonthAndYearBoundaries() {
        val now = LocalDateTime.of(2026, 11, 29, 1, 39)

        // 같은 날: 시간만
        assertEquals("오전 3:39", formatLockEndTime(now, now.plusHours(2)))
        // 일이 바뀜 (같은 달): 일 + 요일 + 시간
        assertEquals("30일(월) 오전 1:39", formatLockEndTime(now, now.plusDays(1)))
        // 월이 바뀜 (같은 연도): 월 + 일 + 요일 + 시간
        assertEquals("12월 6일(일) 오전 1:39", formatLockEndTime(now, now.plusDays(7)))
        // 연이 바뀜: 연 + 월 + 일 + 요일 + 시간
        val yearEnd = LocalDateTime.of(2026, 12, 30, 14, 15)
        assertEquals("2027년 1월 3일(일) 오후 2:15", formatLockEndTime(yearEnd, yearEnd.plusDays(4)))
    }

    @Test
    fun calculatesYearlyAndTenYearDaysAnd55PercentSavings() {
        // 하루 5시간(300분), 그중 SNS 100분
        val p = OnboardingProjection.from(avgDailyMinutes = 300, snsDailyMinutes = 100)

        assertEquals(300, p.currentDailyMinutes)
        assertEquals(100, p.snsDailyMinutes)
        // 55% of 300 = 165m saved -> remaining 135m
        assertEquals(165, p.savedDailyMinutes)
        assertEquals(135, p.afterDailyMinutes)
        assertEquals(55, p.reductionPercent)

        // 1년 = 1825시간 ≈ 76일, 10년 = 18250시간 ≈ 760일
        assertEquals(1825, p.yearHours)
        assertEquals(76, p.yearDays)
        assertEquals(18250, p.tenYearHours)
        assertEquals(760, p.tenYearDays)

        // 절감량: 1년 ≈ 42일, 10년 ≈ 418일
        assertEquals(42, p.savedYearDays)
        assertEquals(418, p.savedTenYearDays)
    }

    @Test
    fun removesFullSnsEvenWhenSnsExceeds55Percent() {
        // 하루 300분 중 SNS가 210분(70%)인 경우 SNS 100% 제거 보장
        val p = OnboardingProjection.from(avgDailyMinutes = 300, snsDailyMinutes = 210)
        assertEquals(210, p.savedDailyMinutes)
        assertEquals(90, p.afterDailyMinutes)
        assertEquals(70, p.reductionPercent)
        assertTrue(p.savedTenYearDays > p.afterTenYearDays)
    }
}
