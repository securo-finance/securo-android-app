package com.usesecuro.feature.dashboard.ui.calendar

import com.usesecuro.core.ui.calendar.DayMarks
import com.usesecuro.feature.transactions.repositoryapi.Transaction
import com.usesecuro.feature.transactions.repositoryapi.TransactionType
import kotlinx.datetime.LocalDate

/** The calendar's filters: a category's spending, pay days, and a tapped day. */
/** Only money in, or only money out. */
internal enum class CalendarFlow { INCOME, EXPENSES }

internal data class CalendarFilters(
    val categoryId: String? = null,
    /** `null` shows both. */
    val flow: CalendarFlow? = null,
    val day: LocalDate? = null,
)

internal data class CalendarPresentation(
    val month: LocalDate,
    /** Day of the month to its underlines. */
    val marks: Map<Int, DayMarks>,
    /** The list under the calendar: what the filters show, narrowed to the tapped day. */
    val items: List<Transaction>,
    /** Transfers in that list's days, left out (they're neither income nor spending): the list says so. */
    val hidesTransfers: Boolean = false,
)

/**
 * The month by the day things happened ([Transaction.date]), with the Dashboard's rules: transfers,
 * ignored rows and neutral categories count as neither. A category shows only its spending; a
 * flow only income or only expenses.
 */
internal fun buildCalendar(
    month: LocalDate,
    transactions: List<Transaction>,
    filters: CalendarFilters
): CalendarPresentation {
    val inMonth =
        transactions.filter { it.date.year == month.year && it.date.month == month.month && it.countsInTotals }
    val shown = inMonth
        .filter { filters.categoryId == null || (it.type == TransactionType.DEBIT && it.categoryId == filters.categoryId) }
        .filter {
            when (filters.flow) {
                null -> true
                CalendarFlow.INCOME -> it.type == TransactionType.CREDIT
                CalendarFlow.EXPENSES -> it.type == TransactionType.DEBIT
            }
        }
    val marks = shown.groupBy { it.date.day }.mapValues { (_, rows) ->
        DayMarks(
            expense = rows.any { it.type == TransactionType.DEBIT },
            income = rows.any { it.type == TransactionType.CREDIT })
    }
    // Newest day first; within a day the repository's order (newest created first) stays.
    val items = shown.filter { filters.day == null || it.date == filters.day }
        .sortedByDescending { it.date }
    val hidesTransfers = filters.categoryId == null && transactions.any {
        it.transfer != null && it.date.year == month.year && it.date.month == month.month &&
                (filters.day == null || it.date == filters.day)
    }
    return CalendarPresentation(
        month = month,
        marks = marks,
        items = items,
        hidesTransfers = hidesTransfers
    )
}
