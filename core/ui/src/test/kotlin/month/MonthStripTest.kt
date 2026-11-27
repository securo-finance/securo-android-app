package com.usesecuro.core.ui.month

import kotlinx.datetime.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Test
import java.util.Locale

class MonthStripTest {

    @Test
    fun monthsEndAtTheLatestOldestFirst() {
        val months = monthsUpTo(LocalDate(2026, 2, 1), 3)

        assertEquals(listOf(LocalDate(2025, 12, 1), LocalDate(2026, 1, 1), LocalDate(2026, 2, 1)), months)
    }

    @Test
    fun labelsUseTheLanguagesMonthName() {
        assertEquals("September 2026", formatMonthYear(LocalDate(2026, 9, 1), Locale.US))
        assertEquals("Septiembre 2026", formatMonthYear(LocalDate(2026, 9, 1), Locale.forLanguageTag("es")))
    }

    @Test
    fun stripStretchesToIncludeTheSelection() {
        val latest = LocalDate(2026, 9, 1)

        assertEquals(LocalDate(2026, 6, 1), monthsForStrip(latest, back = 3, selected = LocalDate(2026, 8, 1)).first())
        assertEquals(LocalDate(2026, 9, 1), monthsForStrip(latest, back = 3, selected = LocalDate(2026, 8, 1)).last())
        // A month ahead, e.g. opened from elsewhere, still shows.
        assertEquals(LocalDate(2026, 11, 1), monthsForStrip(latest, back = 3, selected = LocalDate(2026, 11, 15)).last())
        // An older one too.
        assertEquals(LocalDate(2020, 1, 1), monthsForStrip(latest, back = 3, selected = LocalDate(2020, 1, 1)).first())
    }
}
