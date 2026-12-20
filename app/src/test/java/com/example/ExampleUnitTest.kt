package com.example

import com.example.data.LocalDay
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar

class ExampleUnitTest {
    @Test
    fun overdueDetection_marksYesterdayAndEarlierAsOverdue() {
        val today = "2026-12-20"
        val yesterday = "2026-12-19"
        val threeDaysAgo = "2026-12-17"

        assertFalse(LocalDay.isOverdue(today, today))
        assertTrue(LocalDay.isOverdue(yesterday, today))
        assertTrue(LocalDay.isOverdue(threeDaysAgo, today))
        assertTrue(LocalDay.isUpcoming("2026-12-21", today))
        assertEquals(1, LocalDay.daysBetween(yesterday, today))
        assertEquals(3, LocalDay.daysBetween(threeDaysAgo, today))
        assertEquals("Yesterday", LocalDay.formatOverdueLabel(yesterday, today))
        assertEquals("3 days overdue", LocalDay.formatOverdueLabel(threeDaysAgo, today))
    }

    @Test
    fun fiveAmReset_attributesEarlyMorningToPreviousStudyDay() {
        val beforeReset = localMillis(2026, 12, 20, 4, 59, 59)
        val atReset = localMillis(2026, 12, 20, 5, 0, 0)
        val midnight = localMillis(2026, 12, 20, 0, 30, 0)

        assertEquals("2026-12-19", LocalDay.studyDateForMillis(beforeReset))
        assertEquals("2026-12-19", LocalDay.studyDateForMillis(midnight))
        assertEquals("2026-12-20", LocalDay.studyDateForMillis(atReset))
    }

    @Test
    fun percentOfDayLeft_computesAccurateWindowFromFiveAm() {
        val fiveAm = localMillis(2026, 12, 20, 5, 0, 0)
        val fivePm = localMillis(2026, 12, 20, 17, 0, 0)

        assertEquals(100.0, LocalDay.percentOfDayLeft(fiveAm), 0.1)
        assertEquals(50.0, LocalDay.percentOfDayLeft(fivePm), 0.1)
    }

    @Test
    fun splitSessionAcrossReset_splitsCleanlyAtFiveAmBoundary() {
        val start = localMillis(2026, 12, 20, 4, 30, 0)
        val end = localMillis(2026, 12, 20, 5, 30, 0)
        val boundary = localMillis(2026, 12, 20, 5, 0, 0)

        val segments = LocalDay.splitSessionAcrossReset(start, end)
        assertEquals(2, segments.size)
        assertEquals("2026-12-19", segments[0].first)
        assertEquals(start, segments[0].second)
        assertEquals(boundary, segments[0].third)
        assertEquals("2026-12-20", segments[1].first)
        assertEquals(boundary, segments[1].second)
        assertEquals(end, segments[1].third)
    }

    @Test
    fun buildMonthGrid_returnsMondayFirstGridForDecember2026() {
        val cells = LocalDay.buildMonthGrid(2026, 12)
        assertTrue(cells.size == 35 || cells.size == 42)
        // Dec 1, 2026 is Tuesday -> index 0 is Nov 30, index 1 is Dec 1
        assertEquals("2026-11-30", cells[0].isoDate)
        assertFalse(cells[0].inCurrentMonth)
        assertEquals("2026-12-01", cells[1].isoDate)
        assertTrue(cells[1].inCurrentMonth)
    }

    @Test
    fun formatters_renderConsistentDurations() {
        assertEquals("00:00:00", LocalDay.formatDurationHms(0L))
        assertEquals("09:11:30", LocalDay.formatDurationHms(9 * 3600L + 11 * 60L + 30L))
        assertEquals("9:11:30", LocalDay.formatStatHms(9 * 3600L + 11 * 60L + 30L))
        assertEquals("3:05", LocalDay.formatCompactHm(3 * 3600L + 5 * 60L))
        assertEquals("2h 39m", LocalDay.formatTimelineDuration(2 * 3600L + 39 * 60L))
        assertEquals("79h 53m", LocalDay.formatMonthlyTotal(79 * 3600L + 53 * 60L))
    }

    @Test
    fun ddayBadge_formatsFutureTodayAndPastDates() {
        val today = "2026-12-20"
        assertEquals("D-Day", LocalDay.formatDdayBadge("2026-12-20", today))
        assertEquals("D-14", LocalDay.formatDdayBadge("2027-01-03", today))
        assertEquals("D+3", LocalDay.formatDdayBadge("2026-12-17", today))
    }

    @Test
    fun nextTriggerMillis_alwaysInFuture() {
        val now = System.currentTimeMillis()
        val trigger = LocalDay.nextTriggerMillis(hour = 20, minute = 0, nowMillis = now)
        assertTrue("Expected trigger timestamp to be strictly in the future", trigger > now)
    }

    @Test
    fun plusDays_advancesAcrossMonthAndYearBoundary() {
        assertEquals("2027-01-01", LocalDay.plusDays("2026-12-31", 1))
        assertEquals("2026-12-19", LocalDay.plusDays("2026-12-20", -1))
    }

    private fun localMillis(year: Int, month: Int, day: Int, hour: Int, minute: Int, second: Int): Long {
        return Calendar.getInstance().apply {
            set(Calendar.YEAR, year)
            set(Calendar.MONTH, month - 1)
            set(Calendar.DAY_OF_MONTH, day)
            set(Calendar.HOUR_OF_DAY, hour)
            set(Calendar.MINUTE, minute)
            set(Calendar.SECOND, second)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
    }
}
