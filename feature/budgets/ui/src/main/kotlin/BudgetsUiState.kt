package com.usesecuro.feature.budgets.ui

import androidx.compose.runtime.Immutable
import com.usesecuro.core.model.Money
import com.usesecuro.feature.budgets.repositoryapi.BudgetLine
import com.usesecuro.feature.budgets.repositoryapi.BudgetMonth
import com.usesecuro.feature.budgets.repositoryapi.BudgetStatus
import com.usesecuro.feature.budgets.repositoryapi.BudgetsError
import com.usesecuro.feature.budgets.repositoryapi.summary
import kotlinx.datetime.LocalDate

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
)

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
    val totalProjected: Money,
    val remaining: Money,
    val usedFraction: Double?,
    val projectedFraction: Double?,
    val overCount: Int,
    val warningCount: Int,
    val spendingFetchedAtEpochMillis: Long?,
)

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
        unbudgeted = without.sortedByDescending { it.spent.amount.max(it.projected.amount) },
        totalBudget = summary.totalBudget,
        totalSpent = summary.totalSpent,
        totalProjected = summary.totalProjected,
        remaining = summary.remaining,
        usedFraction = summary.usedFraction,
        projectedFraction = summary.projectedFraction,
        overCount = summary.overCount,
        warningCount = summary.warningCount,
        spendingFetchedAtEpochMillis = spendingFetchedAtEpochMillis,
    )
}

/** Over first, then warning, on track, and last a zero limit (no status: it has no fraction). */
private val StatusOrder =
    listOf(BudgetStatus.OVER, BudgetStatus.WARNING, BudgetStatus.ON_TRACK, null)

private fun statusRank(status: BudgetStatus?) = StatusOrder.indexOf(status)
