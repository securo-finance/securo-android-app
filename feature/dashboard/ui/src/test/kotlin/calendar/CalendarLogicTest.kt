package com.usesecuro.feature.dashboard.ui.calendar

import com.usesecuro.core.ui.calendar.DayMarks
import com.usesecuro.core.ui.calendar.calendarWeeks

import com.usesecuro.feature.transactions.repositoryapi.TransactionType
import com.usesecuro.feature.transactions.repositoryapi.TransferInfo
import com.usesecuro.feature.transactions.testing.FakeTransactionsRepository.Companion.transaction
import kotlinx.datetime.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CalendarLogicTest {

    private val september = LocalDate(2026, 9, 1)
    private val rows = listOf(
        transaction("lunch", amount = "20", date = LocalDate(2026, 9, 3), categoryId = "food"),
        transaction("salary", amount = "1000", type = TransactionType.CREDIT, date = LocalDate(2026, 9, 5), accountId = "bank", categoryId = null),
        transaction("gift", amount = "50", type = TransactionType.CREDIT, date = LocalDate(2026, 9, 5), accountId = "wallet", categoryId = null),
        transaction("fuel", amount = "40", date = LocalDate(2026, 9, 5), categoryId = "car"),
        transaction("move", amount = "300", date = LocalDate(2026, 9, 9), transfer = TransferInfo("p", "bank", "Bank")),
        transaction("august", amount = "10", date = LocalDate(2026, 8, 30)),
    )

    @Test
    fun marksDaysYouSpentAndEarned() {
        val calendar = buildCalendar(september, rows, CalendarFilters())

        assertEquals(DayMarks(expense = true, income = false), calendar.marks[3])
        assertEquals(DayMarks(expense = true, income = true), calendar.marks[5])
        // Transfers and other months count as neither.
        assertFalse(9 in calendar.marks)
        assertEquals(listOf("salary", "gift", "fuel", "lunch"), calendar.items.map { it.id })
    }

    @Test
    fun aCategoryShowsOnlyItsSpending() {
        val calendar = buildCalendar(september, rows, CalendarFilters(categoryId = "food"))

        assertEquals(setOf(3), calendar.marks.keys)
        assertEquals(listOf("lunch"), calendar.items.map { it.id })
    }

    @Test
    fun aTappedDayNarrowsTheList() {
        val calendar = buildCalendar(september, rows, CalendarFilters(day = LocalDate(2026, 9, 5)))

        assertEquals(listOf("salary", "gift", "fuel"), calendar.items.map { it.id })
        // The marks still show the whole month.
        assertTrue(3 in calendar.marks)
    }

    @Test
    fun weeksStartOnTheLocalesFirstDay() {
        // 1 September 2026 is a Tuesday.
        val mondayFirst = calendarWeeks(september, firstDayOfWeek = 1)
        assertEquals(listOf(null, 1, 2, 3, 4, 5, 6), mondayFirst.first())
        val sundayFirst = calendarWeeks(september, firstDayOfWeek = 7)
        assertEquals(listOf(null, null, 1, 2, 3, 4, 5), sundayFirst.first())
        assertEquals(30, mondayFirst.flatten().filterNotNull().size)
        assertTrue(mondayFirst.all { it.size == 7 })
    }

    @Test
    fun incomeOrExpensesShowOnlyThatMoney() {
        val income = buildCalendar(september, rows, CalendarFilters(flow = CalendarFlow.INCOME))
        assertTrue(income.items.all { it.type == TransactionType.CREDIT })
        assertTrue(income.items.isNotEmpty())
        val expenses = buildCalendar(september, rows, CalendarFilters(flow = CalendarFlow.EXPENSES))
        assertTrue(expenses.items.all { it.type == TransactionType.DEBIT })
        assertTrue(expenses.marks.values.none { it.income })
    }
}
