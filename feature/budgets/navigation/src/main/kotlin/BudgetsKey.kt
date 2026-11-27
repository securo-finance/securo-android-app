package com.usesecuro.feature.budgets.navigation

import androidx.navigation3.runtime.NavKey
import kotlinx.serialization.Serializable

/** Opens the budgets of the current month. Other features navigate here with this key. */
@Serializable
data object BudgetsKey : NavKey

/**
 * Opens the budget form for [month] (`YYYY-MM-01`): a new budget when [budgetId] is `null`,
 * optionally for [categoryId] (e.g. "Set budget" on unbudgeted spending).
 */
@Serializable
data class BudgetEditorKey(
    val month: String,
    val budgetId: String? = null,
    val categoryId: String? = null,
) : NavKey

/** Securo 0.19's suggested limits for [month] (`YYYY-MM-01`), from the months before it. */
@Serializable
data class BudgetSuggestionsKey(val month: String) : NavKey

/** Securo 0.17's end-of-month surplus for [month] (`YYYY-MM-01`) and the months ahead's forecast. */
@Serializable
data class BudgetOutlookKey(val month: String) : NavKey
