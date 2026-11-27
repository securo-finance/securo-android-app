package com.usesecuro.feature.recurring.ui

import androidx.compose.runtime.Immutable
import com.usesecuro.core.model.CurrencyCode
import com.usesecuro.core.model.Money
import com.usesecuro.feature.recurring.repositoryapi.RecurringError
import com.usesecuro.feature.recurring.repositoryapi.RecurringTransaction
import com.usesecuro.feature.recurring.repositoryapi.RecurringType
import com.usesecuro.feature.recurring.ui.calendar.UpcomingPresentation
import java.math.BigDecimal
import kotlinx.datetime.LocalDate

internal data class RecurringUiState(
    val presentation: RecurringPresentation? = null,
    val isRefreshing: Boolean = false,
    val isGenerating: Boolean = false,
    val error: RecurringError? = null,
    /** How many transactions the last "Generate now" created, to show once. */
    val generated: Int? = null,
    val view: RecurringView = RecurringView.LIST,
    /** The List view's Income / Expenses chip; `null` shows both. */
    val typeFilter: RecurringType? = null,
    /** The calendar's month (its first day), the first and last it can show, and the tapped day. */
    val month: LocalDate = LocalDate.fromEpochDays(0),
    val firstMonth: LocalDate = month,
    val lastMonth: LocalDate = month,
    /** The current month, where tapping the calendar's month name returns. */
    val thisMonth: LocalDate = month,
    val selectedDay: LocalDate? = null,
    /** The calendar view's month; `null` until the rules have loaded. */
    val upcoming: UpcomingPresentation? = null,
)

/** The Recurring screen's two views: the rules, and a month calendar of what they will create. */
internal enum class RecurringView(val label: Int) {
    LIST(R.string.feature_recurring_ui_view_list),
    CALENDAR(R.string.feature_recurring_ui_view_calendar),
}

@Immutable
internal data class RecurringPresentation(
    /** Soonest first, as the server orders them. */
    val active: List<RecurringTransaction>,
    /** Paused or past their end date. */
    val inactive: List<RecurringTransaction>,
    /** About how much active bills cost per month, in the primary currency. */
    val monthlyExpenses: Money,
    val monthlyIncome: Money,
)

internal fun List<RecurringTransaction>.toPresentation(primary: CurrencyCode): RecurringPresentation {
    val (active, inactive) = partition { it.isActive }
    var expenses = BigDecimal.ZERO
    var income = BigDecimal.ZERO
    for (rule in active) {
        // Foreign amounts count through their converted value; without a rate they are left out.
        val base = rule.amountInPrimaryCurrency ?: rule.amount.takeIf { it.currency == primary }
        ?: continue
        val monthly = rule.monthlyEquivalent(base)?.amount ?: continue
        if (rule.type == RecurringType.INCOME) income += monthly else expenses += monthly
    }
    return RecurringPresentation(
        active = active.sortedWith(compareBy(nullsLast()) { it.nextOccurrence }),
        inactive = inactive.sortedBy { it.description.lowercase() },
        monthlyExpenses = Money(expenses.setScale(2), primary),
        monthlyIncome = Money(income.setScale(2), primary),
    )
}
