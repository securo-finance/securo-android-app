package com.usesecuro.feature.budgets.ui.navigation

import com.usesecuro.feature.transactions.navigation.TransactionsFilterKey
import com.usesecuro.feature.budgets.ui.outlook.BudgetOutlookRoute
import com.usesecuro.feature.budgets.ui.suggestions.BudgetSuggestionsRoute
import com.usesecuro.feature.budgets.navigation.BudgetOutlookKey
import com.usesecuro.feature.budgets.navigation.BudgetSuggestionsKey
import androidx.navigation3.runtime.EntryProviderScope
import androidx.navigation3.runtime.NavKey
import com.usesecuro.feature.budgets.navigation.BudgetEditorKey
import com.usesecuro.feature.budgets.navigation.BudgetsKey
import com.usesecuro.feature.budgets.ui.BudgetsRoute
import com.usesecuro.feature.budgets.ui.editor.BudgetEditorRoute
import kotlinx.datetime.LocalDate

/**
 * Registers the budgets screens. The app owns the back stack, so this feature asks it to
 * [navigate] to a key or go [back].
 */
internal fun EntryProviderScope<NavKey>.budgetsEntry(
    navigate: (NavKey) -> Unit,
    back: () -> Unit,
) {
    entry<BudgetsKey> {
        // Opened from the Plan section's first screen: back returns there.
        BudgetsRoute(onOpenEditor = navigate, onNavigate = navigate, onBack = back)
    }
    entry<BudgetSuggestionsKey> { key ->
        BudgetSuggestionsRoute(
            month = LocalDate.parse(key.month),
            onDone = back
        )
    }
    entry<BudgetOutlookKey> { key ->
        BudgetOutlookRoute(
            month = LocalDate.parse(key.month),
            onBack = back
        )
    }
    entry<BudgetEditorKey> { key ->
        BudgetEditorRoute(
            month = LocalDate.parse(key.month),
            budgetId = key.budgetId,
            categoryId = key.categoryId,
            onDone = back,
            onBack = back,
            onViewTransactions = { categoryId ->
                navigate(
                    TransactionsFilterKey(
                        month = key.month,
                        categoryId = categoryId
                    )
                )
            },
        )
    }
}
