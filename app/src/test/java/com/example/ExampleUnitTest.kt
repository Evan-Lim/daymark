package com.example

import com.example.data.LocalDay
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ExampleUnitTest {
    @Test
    fun overdueDetection_marksYesterdayAndEarlierAsOverdue() {
        val today = "2026-12-20"
        val yesterday = "2026-12-19"
        val threeDaysAgo = "2026-12-17"

        assertFalse(LocalDay.isOverdue(today, today))
        assertTrue(LocalDay.isOverdue(yesterday, today))
        assertTrue(LocalDay.isOverdue(threeDaysAgo, today))
        assertEquals(1, LocalDay.daysBetween(yesterday, today))
        assertEquals(3, LocalDay.daysBetween(threeDaysAgo, today))
        assertEquals("Yesterday", LocalDay.formatOverdueLabel(yesterday, today))
        assertEquals("3 days overdue", LocalDay.formatOverdueLabel(threeDaysAgo, today))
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
}
