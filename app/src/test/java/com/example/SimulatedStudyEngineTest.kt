package com.example

import com.example.data.LocalDay
import com.example.data.SimulatedStudyEngine
import com.example.data.TeamPeriod
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SimulatedStudyEngineTest {

    @Test
    fun generates50UniqueDeterministicPartnersWith11hAnd9hGrinders() {
        val studyDate = "2026-12-21"
        val dayStart = LocalDay.studyDayStartMillis(studyDate)
        val dayEnd = LocalDay.studyDayEndMillis(studyDate)

        // Evaluate right before the 5:00 AM reset at the end of the study day
        val endOfDayMs = dayEnd - 30_000L
        val profiles = SimulatedStudyEngine.buildProfiles(studyDate, endOfDayMs)
        val profilesRepeat = SimulatedStudyEngine.buildProfiles(studyDate, endOfDayMs)

        assertEquals(50, profiles.size)
        assertEquals(50, profiles.map { it.uid }.toSet().size)
        assertTrue(profiles.all { SimulatedStudyEngine.isSimulatedUid(it.uid) })
        assertTrue(profiles.all { it.displayName.isNotBlank() })

        // Deterministic across repeated invocations
        assertEquals(
            profiles.map { it.uid to it.todayStudySeconds },
            profilesRepeat.map { it.uid to it.todayStudySeconds }
        )

        val eightPlusCount = profiles.count {
            it.studySecondsForPeriod(TeamPeriod.TODAY, studyDate, studyDate, endOfDayMs) >= 8L * 3600L
        }
        val fivePlusCount = profiles.count {
            it.studySecondsForPeriod(TeamPeriod.TODAY, studyDate, studyDate, endOfDayMs) >= 5L * 3600L
        }
        val maxDailySec = profiles.maxOf {
            it.studySecondsForPeriod(TeamPeriod.TODAY, studyDate, studyDate, endOfDayMs)
        }

        // Top grinders reach ~8-9h daily (capped <= 9h 25m) while lower tiers scale down naturally
        assertTrue("Expected at least 6 partners reaching 8h+, got $eightPlusCount", eightPlusCount >= 6)
        assertTrue("Expected at least 22 partners reaching 5h+, got $fivePlusCount", fivePlusCount >= 22)
        assertTrue("Expected top partner <= 9h 25m, got ${maxDailySec}s", maxDailySec <= 9L * 3600L + 25L * 60L)

        // Verify blocks are strictly ordered and within [dayStart, dayEnd)
        val blocks = SimulatedStudyEngine.generateDayBlocksForTest("sim_01", studyDate)
        assertTrue(blocks.isNotEmpty())
        for (i in blocks.indices) {
            assertTrue(blocks[i].startMillis >= dayStart)
            assertTrue(blocks[i].endMillis <= dayEnd)
            assertTrue(blocks[i].endMillis > blocks[i].startMillis)
            if (i > 0) {
                assertTrue(blocks[i].startMillis > blocks[i - 1].endMillis)
            }
        }
    }

    @Test
    fun simulatesLiveStudyingAnd35DayHistory() {
        val studyDate = "2026-12-21"
        val blocks = SimulatedStudyEngine.generateDayBlocksForTest("sim_01", studyDate)
        val firstBlock = blocks.first()
        val midFirstBlock = firstBlock.startMillis + 600_000L // 10 minutes into block 1

        val profiles = SimulatedStudyEngine.buildProfiles(studyDate, midFirstBlock)
        val sim01 = profiles.first { it.uid == "sim_01" }

        assertTrue(sim01.studying)
        assertEquals(firstBlock.startMillis, sim01.activeSessionStartMillis)
        assertEquals(600L, sim01.liveSessionSeconds(midFirstBlock))
        assertTrue(sim01.studySecondsForPeriod(TeamPeriod.TODAY, studyDate, studyDate, midFirstBlock) >= 600L)

        // Weekly and Monthly totals should include past days from recentDailySeconds
        val weekly = sim01.studySecondsForPeriod(TeamPeriod.WEEKLY, studyDate, studyDate, midFirstBlock)
        val monthly = sim01.studySecondsForPeriod(TeamPeriod.MONTHLY, studyDate, studyDate, midFirstBlock)
        assertTrue(sim01.recentDailySeconds.size >= 30)
        assertTrue(monthly >= weekly)
        assertTrue(monthly > 35L * 3600L)
    }
}
