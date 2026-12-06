package com.usesecuro.feature.transactions.ui.editor

import kotlinx.datetime.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Today and Yesterday under a new transaction's date: what each sets and which one is checked. */
class DateShortcutTest {

    private val today = LocalDate(2026, 3, 1)

    @Test
    fun yesterdayCrossesTheMonth() {
        assertEquals(LocalDate(2026, 2, 28), DateShortcut.YESTERDAY.date(today))
        assertEquals(today, DateShortcut.TODAY.date(today))
    }

    @Test
    fun theFormsDateChecksItsShortcut() {
        assertEquals(DateShortcut.TODAY, DateShortcut.of(today, today))
        assertEquals(DateShortcut.YESTERDAY, DateShortcut.of(LocalDate(2026, 2, 28), today))
    }

    @Test
    fun anOlderDateChecksNone() {
        assertNull(DateShortcut.of(LocalDate(2026, 2, 27), today))
        assertNull(DateShortcut.of(null, today))
    }
}
