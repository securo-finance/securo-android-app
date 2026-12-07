package com.usesecuro.feature.dashboard.ui.navigation

import androidx.navigation3.runtime.EntryProviderScope
import androidx.navigation3.runtime.NavKey
import com.usesecuro.feature.accounts.navigation.AccountDetailKey
import com.usesecuro.feature.accounts.navigation.AccountsKey
import com.usesecuro.feature.connections.navigation.ConnectionsKey
import com.usesecuro.feature.dashboard.navigation.DashboardChartKey
import com.usesecuro.feature.dashboard.navigation.DashboardKey
import com.usesecuro.feature.dashboard.ui.DashboardRoute
import com.usesecuro.feature.dashboard.ui.HomeShortcutActions
import com.usesecuro.feature.dashboard.ui.chart.DashboardChartRoute
import com.usesecuro.feature.transactions.navigation.FlaggedTransactionsKey
import com.usesecuro.feature.transactions.navigation.TransactionEditorKey
import com.usesecuro.feature.transactions.navigation.TransactionSearchKey
import com.usesecuro.feature.transactions.navigation.TransactionsFilterKey
import com.usesecuro.feature.transactions.navigation.UncategorizedTransactionsKey
import com.usesecuro.feature.recurring.navigation.RecurringKey
import kotlinx.datetime.LocalDate

/**
 * Registers the dashboard and its full-screen charts; it asks the app to [navigate] to the
 * transaction form or a chart, and to go [back] from a chart.
 */
internal fun EntryProviderScope<NavKey>.dashboardEntry(
    navigate: (NavKey) -> Unit,
    back: () -> Unit
) {
    entry<DashboardKey> {
        DashboardRoute(
            onAddTransaction = { navigate(TransactionEditorKey()) },
            onOpenTransaction = { id -> navigate(TransactionEditorKey(transactionId = id)) },
            onOpenChart = { month, slice -> navigate(DashboardChartKey(month.toString(), slice)) },
            // The row under the summary: the form already in that kind, or the search.
            shortcuts = HomeShortcutActions(
                onNewTransaction = { kind -> navigate(TransactionEditorKey(kind = kind)) },
                onSearch = { navigate(TransactionSearchKey) },
                onOpenTransaction = { id -> navigate(TransactionEditorKey(transactionId = id)) },
                onViewAllTransactions = { month -> navigate(TransactionsFilterKey(month.toString())) },
                onViewAllUpcoming = { navigate(RecurringKey) },
                onOpenFlagged = { navigate(FlaggedTransactionsKey) },
                onOpenUncategorized = { navigate(UncategorizedTransactionsKey) },
                onOpenConnections = { navigate(ConnectionsKey) },
                onOpenAccount = { id -> navigate(AccountDetailKey(id)) },
                onViewAllAccounts = { navigate(AccountsKey) },
            ),
        )
    }
    entry<DashboardChartKey> { key ->
        DashboardChartRoute(
            month = LocalDate.parse(key.month),
            slice = key.slice,
            onBack = back,
            onOpenTransaction = { id -> navigate(TransactionEditorKey(transactionId = id)) },
        )
    }
}
