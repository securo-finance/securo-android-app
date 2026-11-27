package com.usesecuro.core.common.cache

import kotlinx.datetime.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CacheRetentionTest {

    @Test
    fun theCutoffIsThatManyMonthsBeforeTheCurrentOne() {
        assertEquals(LocalDate(2026, 4, 1), retentionCutoff(LocalDate(2026, 10, 1), 6))
        assertEquals(LocalDate(2024, 10, 1), retentionCutoff(LocalDate(2026, 10, 1), 24))
        // Across a year, and from any day of the month.
        assertEquals(LocalDate(2025, 11, 1), retentionCutoff(LocalDate(2026, 5, 17), 6))
    }

    @Test
    fun foreverHasNoCutoff() {
        assertNull(retentionCutoff(LocalDate(2026, 10, 1), null))
        assertNull(retentionCutoff(LocalDate(2026, 10, 1), 0))
    }
}
