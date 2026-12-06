package com.usesecuro.feature.invoices.ui.recurring

import com.usesecuro.feature.invoices.repositoryapi.ScheduleSummary
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ScheduleSummaryTest {

    @Test
    fun `a workspace with no agreement in any state has none yet`() {
        assertTrue(ScheduleSummary(0, 0, 0, emptyList()).isEmpty)
    }

    @Test
    fun `an ended or paused agreement still counts`() {
        assertFalse(ScheduleSummary(0, 0, 1, emptyList()).isEmpty)
        assertFalse(ScheduleSummary(0, 1, 0, emptyList()).isEmpty)
        assertFalse(ScheduleSummary(1, 0, 0, emptyList()).isEmpty)
    }
}
