package com.example

import com.example.data.LocalDay
import com.example.data.PublicProfile
import com.example.data.TeamPeriod
import org.junit.Assert.assertEquals
import org.junit.Test

class PeriodStatsTest {

    @Test
    fun weekStartIso_computesMondayForSundayAndMidweek() {
        // 2026-12-20 is a Sunday -> Monday of that week is 2026-12-14
        assertEquals("2026-12-14", LocalDay.weekStartIso("2026-12-20"))
        // 2026-12-14 is Monday -> stays 2026-12-14
        assertEquals("2026-12-14", LocalDay.weekStartIso("2026-12-14"))
        // 2026-12-16 is Wednesday -> Monday is 2026-12-14
        assertEquals("2026-12-14", LocalDay.weekStartIso("2026-12-16"))
        assertEquals(
            listOf(
                "2026-12-14",
                "2026-12-15",
                "2026-12-16",
                "2026-12-17",
                "2026-12-18",
                "2026-12-19",
                "2026-12-20"
            ),
            LocalDay.weekDaysIso("2026-12-14")
        )
    }

    @Test
    fun formatLiveSessionPill_formatsUnderAndOverOneHour() {
        assertEquals("00:00", LocalDay.formatLiveSessionPill(0L))
        assertEquals("04:09", LocalDay.formatLiveSessionPill(249L))
        assertEquals("1:05:03", LocalDay.formatLiveSessionPill(3903L))
    }

    @Test
    fun publicProfile_computesTodayWeeklyMonthlyWithLiveCountup() {
        val todayIso = "2026-12-20" // Sunday
        val todayStart = LocalDay.studyDayStartMillis(todayIso)
        val activeStart = todayStart + 3_600_000L // 6:00 AM
        val nowMs = activeStart + 600_000L // 10 minutes live (600s)

        val profile = PublicProfile(
            uid = "u1",
            displayName = "Alex",
            studying = true,
            activeSessionStartMillis = activeStart,
            todayStudyDate = todayIso,
            todayStudySeconds = 1800L, // 30m logged today
            recentDailySeconds = mapOf(
                "2026-12-01" to 3600L, // same month, earlier week
                "2026-12-15" to 7200L, // same week (Tuesday)
                "2026-12-20" to 1800L, // today
                "2026-11-30" to 5000L  // previous month
            )
        )

        assertEquals(600L, profile.liveSessionSeconds(nowMs))
        assertEquals(2400L, profile.studySecondsForPeriod(TeamPeriod.TODAY, todayIso, todayIso, nowMs))
        assertEquals(9600L, profile.studySecondsForPeriod(TeamPeriod.WEEKLY, todayIso, todayIso, nowMs))
        assertEquals(13200L, profile.studySecondsForPeriod(TeamPeriod.MONTHLY, todayIso, todayIso, nowMs))
    }
}
