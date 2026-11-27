package com.usesecuro.feature.recurring.ui.calendar

import com.usesecuro.core.model.CurrencyCode
import com.usesecuro.core.model.SyncState
import com.usesecuro.core.ui.calendar.DayMarks
import com.usesecuro.feature.recurring.repositoryapi.RecurringFrequency
import com.usesecuro.feature.recurring.repositoryapi.RecurringTransaction
import com.usesecuro.feature.recurring.repositoryapi.RecurringType
import com.usesecuro.feature.recurring.repositoryapi.WeekendAdjustment
import com.usesecuro.feature.recurring.testing.FakeRecurringRepository.Companion.rule
import java.math.BigDecimal
import kotlinx.datetime.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Test

class RecurringScheduleTest {

    private fun month(year: Int, month: Int) = LocalDate(year, month, 1)

    private fun RecurringTransaction.inMonth(year: Int, month: Int): List<LocalDate> {
        val first = month(year, month)
        val next = if (month == 12) month(year + 1, 1) else month(year, month + 1)
        return occurrencesBetween(first, next)
    }

    private fun monthly(start: LocalDate, next: LocalDate = start, frequency: RecurringFrequency = RecurringFrequency.MONTHLY) =
        rule(frequency = frequency, next = next).copy(startDate = start)

    @Test
    fun monthlyOnThe31stClampsInShortMonthsAndComesBack() {
        val rule = monthly(LocalDate(2026, 1, 31))

        assertEquals(listOf(LocalDate(2026, 1, 31)), rule.inMonth(2026, 1))
        assertEquals(listOf(LocalDate(2026, 2, 28)), rule.inMonth(2026, 2))
        assertEquals(listOf(LocalDate(2026, 3, 31)), rule.inMonth(2026, 3))
        assertEquals(listOf(LocalDate(2026, 4, 30)), rule.inMonth(2026, 4))
    }

    @Test
    fun aPinnedDayWinsOverTheStartDate() {
        val rule = monthly(LocalDate(2026, 1, 10)).copy(dayOfMonth = 30)

        // The first is the start date itself, then the pinned day.
        assertEquals(listOf(LocalDate(2026, 2, 28)), rule.inMonth(2026, 2))
        assertEquals(listOf(LocalDate(2026, 3, 30)), rule.inMonth(2026, 3))
    }

    @Test
    fun weeklyAndBiweeklyCountWeeks() {
        val weekly = monthly(LocalDate(2026, 9, 24), frequency = RecurringFrequency.WEEKLY)
        val biweekly = monthly(LocalDate(2026, 9, 17), frequency = RecurringFrequency.BIWEEKLY)

        assertEquals(listOf(1, 8, 15, 22, 29), weekly.inMonth(2026, 10).map { it.day })
        assertEquals(listOf(1, 15, 29), biweekly.inMonth(2026, 10).map { it.day })
    }

    @Test
    fun quarterlySemiannualAndYearlySkipMonths() {
        val quarterly = monthly(LocalDate(2026, 1, 15), frequency = RecurringFrequency.QUARTERLY)
        val semiannual = monthly(LocalDate(2026, 1, 15), frequency = RecurringFrequency.SEMIANNUAL)
        val leapDay = monthly(LocalDate(2024, 2, 29), frequency = RecurringFrequency.YEARLY)

        assertEquals(listOf(LocalDate(2026, 4, 15)), quarterly.inMonth(2026, 4))
        assertEquals(emptyList<LocalDate>(), quarterly.inMonth(2026, 5))
        assertEquals(emptyList<LocalDate>(), semiannual.inMonth(2026, 4))
        assertEquals(listOf(LocalDate(2026, 7, 15)), semiannual.inMonth(2026, 7))
        assertEquals(listOf(LocalDate(2025, 2, 28)), leapDay.inMonth(2025, 2))
        assertEquals(listOf(LocalDate(2028, 2, 29)), leapDay.inMonth(2028, 2))
    }

    @Test
    fun theEndDateIsInclusive() {
        val rule = monthly(LocalDate(2026, 10, 1), frequency = RecurringFrequency.WEEKLY).copy(endDate = LocalDate(2026, 10, 15))

        assertEquals(listOf(1, 8, 15), rule.inMonth(2026, 10).map { it.day })
        assertEquals(emptyList<LocalDate>(), rule.inMonth(2026, 11))
    }

    @Test
    fun pausedRulesHaveNone() {
        assertEquals(emptyList<LocalDate>(), monthly(LocalDate(2026, 10, 5)).copy(isActive = false).inMonth(2026, 10))
    }

    @Test
    fun theScheduleContinuesFromTheNextOccurrence() {
        // Started in January; September's was already created, so the next is October's.
        val rule = monthly(LocalDate(2026, 1, 5), next = LocalDate(2026, 10, 5))

        assertEquals(emptyList<LocalDate>(), rule.inMonth(2026, 9))
        assertEquals(listOf(LocalDate(2026, 10, 5)), rule.inMonth(2026, 10))
        assertEquals(listOf(LocalDate(2027, 3, 5)), rule.inMonth(2027, 3))
    }

    @Test
    fun aWeekendDateMovesAcrossMonths() {
        // 31 October 2026 is a Saturday, 1 November a Sunday.
        val toMonday = monthly(LocalDate(2026, 10, 31)).copy(weekendAdjustment = WeekendAdjustment.NEXT_MONDAY)
        val toFriday = monthly(LocalDate(2026, 11, 1)).copy(weekendAdjustment = WeekendAdjustment.PREVIOUS_FRIDAY)

        assertEquals(emptyList<LocalDate>(), toMonday.inMonth(2026, 10))
        // October's moved to 2 November, and November's own (the 30th) is a Monday.
        assertEquals(listOf(LocalDate(2026, 11, 2), LocalDate(2026, 11, 30)), toMonday.inMonth(2026, 11))
        assertEquals(listOf(LocalDate(2026, 10, 30)), toFriday.inMonth(2026, 10))
        // November's moved to October, and December's 1st is a Tuesday: none in November.
        assertEquals(emptyList<LocalDate>(), toFriday.inMonth(2026, 11))
    }

    @Test
    fun aLocalScheduleChangeStartsWhereSecuroWillPutIt() {
        // The day moved from the 10th to the 20th on the device; the stored next occurrence is stale.
        val rule = monthly(LocalDate(2026, 1, 10), next = LocalDate(2026, 10, 10))
            .copy(dayOfMonth = 20, syncState = SyncState.PENDING_UPDATE)

        assertEquals(listOf(LocalDate(2026, 10, 20)), rule.inMonth(2026, 10))
    }

    @Test
    fun theMonthAddsUpInThePrimaryCurrencyAndNarrowsToADay() {
        val brl = CurrencyCode("BRL")
        val rules = listOf(
            monthly(LocalDate(2026, 10, 5)).copy(id = "rent"),
            monthly(LocalDate(2026, 10, 5), frequency = RecurringFrequency.WEEKLY).copy(id = "salary", type = RecurringType.INCOME, amount = rule(amount = "100").amount),
            rule("usd", currency = "USD", amount = "10", primary = "55", next = LocalDate(2026, 10, 20)),
            rule("eur", currency = "EUR", amount = "10", next = LocalDate(2026, 10, 20)),
            rule("closed", accountId = "old", next = LocalDate(2026, 10, 20)),
        )

        val month = buildUpcoming(LocalDate(2026, 10, 1), rules, closedAccountIds = setOf("old"), primary = brl, day = null)

        // Rent 1000 + 55 converted; the euro one has no rate.
        assertEquals(BigDecimal("1055.00"), month.bills.amount)
        // Salary on the 5th, 12th, 19th and 26th.
        assertEquals(BigDecimal("400.00"), month.income.amount)
        assertEquals(1, month.unconverted)
        assertEquals(DayMarks(expense = true, income = true), month.marks[5])
        assertEquals(DayMarks(expense = false, income = true), month.marks[12])
        assertEquals(listOf("rent", "salary"), month.items.take(2).map { it.rule.id }.sorted())
        assertEquals(false, month.items.any { it.rule.id == "closed" })

        val day = buildUpcoming(LocalDate(2026, 10, 1), rules, emptySet(), brl, day = LocalDate(2026, 10, 20))
        assertEquals(listOf("closed", "eur", "usd"), day.items.map { it.rule.id }.sorted())
        // Totals stay the whole month's.
        assertEquals(BigDecimal("1055.00") + BigDecimal("1000.00"), day.bills.amount)
    }
}
