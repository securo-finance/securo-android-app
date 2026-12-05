package com.usesecuro.feature.budgets.ui

import androidx.compose.runtime.Immutable
import com.usesecuro.core.model.Money
import com.usesecuro.feature.budgets.repositoryapi.BudgetLine
import com.usesecuro.feature.budgets.repositoryapi.BudgetMonth
import com.usesecuro.feature.budgets.repositoryapi.BudgetStatus
import com.usesecuro.feature.budgets.repositoryapi.BudgetsError
import com.usesecuro.feature.budgets.repositoryapi.summary
import java.math.BigDecimal
import java.math.RoundingMode
import kotlinx.datetime.DatePeriod
import kotlinx.datetime.LocalDate
import kotlinx.datetime.daysUntil
import kotlinx.datetime.plus

internal data class BudgetsUiState(
    val month: LocalDate,
    val isCurrentMonth: Boolean = true,
    val currentMonth: LocalDate = month,
    /** The newest month that can be opened: budgets can be planned up to a year ahead. */
    val lastMonth: LocalDate = month,
    val presentation: BudgetsPresentation? = null,
    val isRefreshing: Boolean = false,
    val error: BudgetsError? = null,
    /** How many budgets the last "Copy to next month" copied. */
    val copied: Int? = null,
    /** Where today falls in the shown month; only for the current month. */
    val pace: MonthPace? = null,
)

/**
 * Today as a point in the month, for the spending-pace mark and the daily allowance (the web's
 * spending-pace widget): [day] counts today, so on the last day one day is left.
 */
@Immutable
internal data class MonthPace(val day: Int, val days: Int) {
    /** Where spending would be today if it went evenly through the month. */
    val fraction: Float get() = day.toFloat() / days

    val daysLeft: Int get() = days - day + 1

    /**
     * What can still be spent each day to end the month within [remaining]; null when nothing
     * is left. Rounded down, so following it never ends over budget.
     */
    fun perDay(remaining: Money): Money? = remaining.takeIf { it.amount.signum() > 0 }?.let {
        Money(it.amount.divide(BigDecimal(daysLeft), Money.SCALE, RoundingMode.DOWN), it.currency)
    }

    companion object {
        fun of(today: LocalDate): MonthPace {
            val first = LocalDate(today.year, today.month, 1)
            val days = first.daysUntil(first.plus(DatePeriod(months = 1)))
            return MonthPace(today.day, days)
        }
    }
}

/** The month, sorted and summed once per change (never per recomposition). */
@Immutable
internal data class BudgetsPresentation(
    /** Over budget first, then near the limit, then the most used (spec: "over-budget first"). */
    val budgeted: List<BudgetLine>,
    /** Spending without a budget, largest first. */
    val unbudgeted: List<BudgetLine>,
    val totalBudget: Money,
    /** Spent in budgeted categories only, so it compares with [totalBudget]. */
    val totalSpent: Money,
    val remaining: Money,
    val usedFraction: Double?,
    val overCount: Int,
    val warningCount: Int,
    val spendingFetchedAtEpochMillis: Long?,
) {
    /** With a single budget the month's summary would only repeat its row, so it needs two or more. */
    val showsSummary: Boolean get() = budgeted.size > 1
}

internal fun BudgetMonth.toPresentation(): BudgetsPresentation {
    val (withBudget, without) = lines.partition { it.budget != null }
    val budgeted = withBudget.sortedWith(
        compareBy<BudgetLine> { statusRank(it.status) }
            .thenByDescending { it.usedFraction ?: 0.0 }
            .thenBy(String.CASE_INSENSITIVE_ORDER) { it.categoryName },
    )
    val summary = summary()
    return BudgetsPresentation(
        budgeted = budgeted,
        unbudgeted = without.sortedByDescending { it.spent.amount },
        totalBudget = summary.totalBudget,
        totalSpent = summary.totalSpent,
        remaining = summary.remaining,
        usedFraction = summary.usedFraction,
        overCount = summary.overCount,
        warningCount = summary.warningCount,
        spendingFetchedAtEpochMillis = spendingFetchedAtEpochMillis,
    )
}

/** Over first, then warning, on track, and last a zero limit (no status: it has no fraction). */
private val StatusOrder =
    listOf(BudgetStatus.OVER, BudgetStatus.WARNING, BudgetStatus.ON_TRACK, null)

private fun statusRank(status: BudgetStatus?) = StatusOrder.indexOf(status)
