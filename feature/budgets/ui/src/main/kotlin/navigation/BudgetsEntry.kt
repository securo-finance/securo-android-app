package com.usesecuro.feature.budgets.ui.navigation

import com.usesecuro.feature.transactions.navigation.TransactionsFilterKey
import com.usesecuro.feature.budgets.ui.outlook.BudgetOutlookRoute
import com.usesecuro.feature.budgets.ui.suggestions.BudgetSuggestionsRoute
import com.usesecuro.feature.budgets.navigation.BudgetOutlookKey
import com.usesecuro.feature.budgets.navigation.BudgetSuggestionsKey
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.navigation3.runtime.EntryProviderScope
import androidx.navigation3.runtime.NavKey
import com.usesecuro.feature.budgets.navigation.BudgetEditorKey
import com.usesecuro.feature.budgets.navigation.BudgetsKey
import com.usesecuro.feature.budgets.ui.BudgetsRoute
import com.usesecuro.feature.budgets.ui.editor.BudgetEditorRoute
import com.usesecuro.core.ui.transition.ContainerTransform
import kotlinx.datetime.LocalDate

/** The month's budgets as a pane of the Plan section, under its bar and switch. */
@Composable
fun BudgetsPane(navigate: (NavKey) -> Unit, modifier: Modifier = Modifier) {
    BudgetsRoute(onOpenEditor = navigate, onNavigate = navigate, embedded = true, modifier = modifier)
}

/**
 * Registers the budgets screens. The app owns the back stack, so this feature asks it to
 * [navigate] to a key or go [back].
 */
internal fun EntryProviderScope<NavKey>.budgetsEntry(
    navigate: (NavKey) -> Unit,
    back: () -> Unit,
) {
    entry<BudgetsKey> {
        // Opened on its own (a budget alert, a Home card): back returns there.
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
    // A saved budget's editor grows out of its card in Plan, so the eye keeps the budget it
    // tapped; a new one (or one opened from elsewhere) slides in as usual.
    entry<BudgetEditorKey>(
        metadata = { key ->
            key.budgetId?.let { ContainerTransform.target(ContainerTransform.budget(it)) } ?: emptyMap()
        },
    ) { key ->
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
