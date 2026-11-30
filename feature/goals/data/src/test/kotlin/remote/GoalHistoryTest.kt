package com.usesecuro.feature.goals.data.remote

import kotlinx.datetime.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Test

class GoalHistoryTest {
    private val today = LocalDate(2026, 11, 30)

    @Test
    fun isoWeeksBecomeTheirMonday() {
        assertEquals(LocalDate(2026, 9, 28), "2026-W40".weekToDate(today))
        // The first ISO week of 2026 starts on 29 December 2025.
        assertEquals(LocalDate(2025, 12, 29), "2026-W01".weekToDate(today))
    }

    @Test
    fun theWeekUnderWayIsToday() {
        assertEquals(today, "2026-W49".weekToDate(today))
    }

    @Test
    fun datesStayDates() {
        assertEquals(LocalDate(2026, 3, 4), "2026-03-04".weekToDate(today))
    }
}
