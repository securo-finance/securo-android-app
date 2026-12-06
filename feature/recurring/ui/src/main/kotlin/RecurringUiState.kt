package com.usesecuro.feature.recurring.ui

import androidx.compose.runtime.Immutable
import com.usesecuro.core.model.CurrencyCode
import com.usesecuro.core.model.Money
import com.usesecuro.core.model.SyncState
import com.usesecuro.feature.recurring.repositoryapi.PriceChange
import com.usesecuro.feature.recurring.repositoryapi.RecentPriceChange
import com.usesecuro.feature.recurring.repositoryapi.RecurringError
import com.usesecuro.feature.recurring.repositoryapi.RecurringMonthSummary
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
    /** Securo's latest price change of each charge in the last 30 days, as last downloaded. */
    val recentPriceChanges: List<RecentPriceChange> = emptyList(),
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
    /** What active bills cost per month, in the primary currency ([totalsBasis] says how). */
    val monthlyExpenses: Money,
    val monthlyIncome: Money,
    val totalsBasis: TotalsBasis = TotalsBasis.AVERAGE,
    /** Amounts the totals leave out for lack of an exchange rate. */
    val unconvertedCount: Int = 0,
    /** Charges whose price changed in the last 30 days, newest first. */
    val priceChanges: List<PriceChangeItem> = emptyList(),
)

/** A recent price change with the charge it belongs to. */
@Immutable
internal data class PriceChangeItem(val rule: RecurringTransaction, val change: PriceChange)

/** How the summary card's totals were worked out. */
internal enum class TotalsBasis {
    /** Securo's summary of this month: each occurrence in it, converted at the month's rate. */
    THIS_MONTH,

    /** The app's estimate: weekly and yearly rules averaged to a month, at their stored rates. */
    AVERAGE,
}

/**
 * The rules, and the card's totals: Securo's [summary] of this month when it has every rule as the
 * device does, else the app's own estimate (offline before a first download, an older server,
 * local changes not synced yet, or a summary from before the primary currency changed).
 */
internal fun List<RecurringTransaction>.toPresentation(
    primary: CurrencyCode,
    summary: RecurringMonthSummary? = null,
    recentPriceChanges: List<RecentPriceChange> = emptyList(),
): RecurringPresentation {
    val (active, inactive) = partition { it.isActive }
    val byId = associateBy { it.id }
    val base = RecurringPresentation(
        // A change of a charge no longer on the device (deleted) has nothing to name it by.
        priceChanges = recentPriceChanges.mapNotNull { recent ->
            byId[recent.recurringId]?.let { PriceChangeItem(it, recent.change) }
        },
        active = active.sortedWith(compareBy(nullsLast()) { it.nextOccurrence }),
        inactive = inactive.sortedBy { it.description.lowercase() },
        monthlyExpenses = Money(BigDecimal.ZERO.setScale(Money.SCALE), primary),
        monthlyIncome = Money(BigDecimal.ZERO.setScale(Money.SCALE), primary),
    )
    // A summary in another currency is from before the primary currency changed: the next refresh replaces it.
    if (summary != null && summary.income.currency == primary && all { it.syncState == SyncState.SYNCED }) {
        return base.copy(
            monthlyExpenses = summary.expenses,
            monthlyIncome = summary.income,
            totalsBasis = TotalsBasis.THIS_MONTH,
            unconvertedCount = summary.unconvertedCount,
        )
    }
    var expenses = BigDecimal.ZERO
    var income = BigDecimal.ZERO
    var unconverted = 0
    for (rule in active) {
        // Foreign amounts count through their converted value; without a rate they are left out.
        val converted = rule.amountInPrimaryCurrency ?: rule.amount.takeIf { it.currency == primary }
        val monthly = rule.monthlyEquivalent(converted)?.amount
        when {
            monthly == null -> unconverted++
            rule.type == RecurringType.INCOME -> income += monthly
            else -> expenses += monthly
        }
    }
    return base.copy(
        monthlyExpenses = Money(expenses.setScale(Money.SCALE), primary),
        monthlyIncome = Money(income.setScale(Money.SCALE), primary),
        unconvertedCount = unconverted,
    )
}
