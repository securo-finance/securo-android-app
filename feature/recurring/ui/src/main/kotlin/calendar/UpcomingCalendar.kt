package com.usesecuro.feature.recurring.ui.calendar

import androidx.compose.runtime.Immutable
import com.usesecuro.core.model.CurrencyCode
import com.usesecuro.core.model.Money
import com.usesecuro.core.ui.calendar.DayMarks
import com.usesecuro.feature.recurring.repositoryapi.RecurringTransaction
import com.usesecuro.feature.recurring.repositoryapi.RecurringType
import kotlinx.datetime.DatePeriod
import kotlinx.datetime.LocalDate
import kotlinx.datetime.plus
import java.math.BigDecimal

/** One transaction a rule will create, on the date it will carry. */
@Immutable
internal data class Occurrence(val rule: RecurringTransaction, val date: LocalDate)

/** A month of upcoming recurring transactions, as the calendar view shows it. */
@Immutable
internal data class UpcomingPresentation(
    /** The month's first day. */
    val month: LocalDate,
    /** Day of the month to its underlines: red for bills, green for income. */
    val marks: Map<Int, DayMarks>,
    /** The list under the calendar: the month's occurrences, or the tapped day's; soonest first. */
    val items: List<Occurrence>,
    /** The whole month's bills and income in the primary currency. */
    val bills: Money,
    val income: Money,
    /** Occurrences in another currency with no known rate, left out of [bills] and [income]. */
    val unconverted: Int,
)

/**
 * The month's occurrences of every rule that still runs, as Securo's calendar projects them:
 * active rules only, and none on closed accounts ([closedAccountIds]).
 */
internal fun buildUpcoming(
    month: LocalDate,
    rules: List<RecurringTransaction>,
    closedAccountIds: Set<String>,
    primary: CurrencyCode,
    day: LocalDate?,
): UpcomingPresentation {
    val first = LocalDate(month.year, month.month, 1)
    val next = first.plus(DatePeriod(months = 1))
    val occurrences = rules
        .filter { it.accountId == null || it.accountId !in closedAccountIds }
        .flatMap { rule -> rule.occurrencesBetween(first, next).map { Occurrence(rule, it) } }
        .sortedWith(compareBy<Occurrence> { it.date }.thenBy { it.rule.description.lowercase() })
    var bills = BigDecimal.ZERO
    var income = BigDecimal.ZERO
    var unconverted = 0
    for (occurrence in occurrences) {
        val rule = occurrence.rule
        val amount = rule.amountInPrimaryCurrency?.amount ?: rule.amount.takeIf { it.currency == primary }?.amount
        when {
            amount == null -> unconverted++
            rule.type == RecurringType.INCOME -> income += amount
            else -> bills += amount
        }
    }
    val marks = occurrences.groupBy { it.date.day }.mapValues { (_, rows) ->
        DayMarks(expense = rows.any { it.rule.type == RecurringType.EXPENSE }, income = rows.any { it.rule.type == RecurringType.INCOME })
    }
    return UpcomingPresentation(
        month = first,
        marks = marks,
        items = if (day == null) occurrences else occurrences.filter { it.date == day },
        bills = Money(bills.setScale(Money.SCALE), primary),
        income = Money(income.setScale(Money.SCALE), primary),
        unconverted = unconverted,
    )
}
