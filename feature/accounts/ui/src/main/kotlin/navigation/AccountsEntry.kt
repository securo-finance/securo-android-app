package com.usesecuro.feature.accounts.ui.navigation

import com.usesecuro.feature.transactions.navigation.TransactionEditorKey
import com.usesecuro.feature.accounts.ui.loan.LoanBalanceRoute
import com.usesecuro.feature.accounts.navigation.LoanBalanceKey
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.navigation3.runtime.EntryProviderScope
import androidx.navigation3.runtime.NavKey
import com.usesecuro.feature.accounts.navigation.AccountDetailKey
import com.usesecuro.feature.accounts.navigation.AccountEditorKey
import com.usesecuro.feature.accounts.navigation.AccountsKey
import com.usesecuro.feature.accounts.ui.detail.AccountDetailRoute
import com.usesecuro.feature.accounts.ui.editor.AccountEditorRoute
import com.usesecuro.feature.accounts.ui.list.AccountsRoute
import com.usesecuro.feature.imports.navigation.StatementImportKey
import com.usesecuro.feature.connections.navigation.ConnectBankKey
import com.usesecuro.feature.connections.navigation.ConnectionsKey
import com.usesecuro.core.ui.transition.ContainerTransform

/**
 * Registers the accounts screens. The app owns the back stack, so this feature asks it to
 * [navigate] to a key or go [back].
 */
internal fun EntryProviderScope<NavKey>.accountsEntry(
    navigate: (NavKey) -> Unit,
    back: () -> Unit,
) {
    entry<AccountsKey> {
        AccountsRoute(
            onOpenAccount = { id -> navigate(AccountDetailKey(id)) },
            onAddAccount = { navigate(AccountEditorKey()) },
            onConnectBank = { navigate(ConnectBankKey()) },
            onOpenConnections = { navigate(ConnectionsKey) },
            onBack = back,
        )
    }
    // An account's detail grows out of its row or tile in the accounts list, so the eye keeps
    // the account it tapped; opened from anywhere else, it slides in as usual.
    entry<AccountDetailKey>(
        metadata = { key -> ContainerTransform.target(ContainerTransform.account(key.accountId)) },
    ) { key ->
        AccountDetailRoute(
            accountId = key.accountId,
            onEdit = { id -> navigate(AccountEditorKey(id)) },
            onBack = back,
            onImportStatement = { id -> navigate(StatementImportKey(accountId = id)) },
            onUpdateLoanBalance = { id -> navigate(LoanBalanceKey(id)) },
            onOpenTransaction = { id -> navigate(TransactionEditorKey(transactionId = id)) },
        )
    }
    entry<LoanBalanceKey> { key -> LoanBalanceRoute(accountId = key.accountId, onBack = back) }
    entry<AccountEditorKey> { key ->
        AccountEditorRoute(
            accountId = key.accountId,
            // After creating, show the new account; after editing, return to it.
            onSaved = { id ->
                back()
                if (key.accountId == null) navigate(AccountDetailKey(id))
            },
            onBack = back,
        )
    }
}

/**
 * The accounts list without its own top bar, for a host screen that has one (the Wealth section).
 * [header] shows under the net worth, before the accounts.
 */
@Composable
fun AccountsPane(
    navigate: (NavKey) -> Unit,
    modifier: Modifier = Modifier,
    header: (@Composable () -> Unit)? = null,
) {
    AccountsRoute(
        onOpenAccount = { id -> navigate(AccountDetailKey(id)) },
        onAddAccount = { navigate(AccountEditorKey()) },
        onConnectBank = { navigate(ConnectBankKey()) },
        onOpenConnections = { navigate(ConnectionsKey) },
        showTopBar = false,
        header = header,
        modifier = modifier,
    )
}
