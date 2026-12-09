package com.usesecuro.feature.transactions.ui.navigation

import com.usesecuro.feature.groups.navigation.GroupEditorKey
import com.usesecuro.feature.rules.navigation.RuleEditorKey
import com.usesecuro.feature.rules.navigation.RuleFromTransaction
import androidx.compose.runtime.Composable
import com.usesecuro.core.ui.transition.ContainerTransform
import androidx.compose.ui.Modifier
import androidx.navigation3.runtime.EntryProviderScope
import androidx.navigation3.runtime.NavKey
import com.usesecuro.feature.transactions.navigation.TransactionEditorKey
import com.usesecuro.feature.transactions.navigation.LoanPaymentKey
import com.usesecuro.feature.transactions.navigation.ReimbursementsKey
import com.usesecuro.feature.transactions.navigation.FlaggedTransactionsKey
import com.usesecuro.feature.transactions.navigation.TransactionSearchKey
import com.usesecuro.feature.transactions.ui.loan.LoanPaymentRoute
import com.usesecuro.feature.transactions.ui.reimbursements.ReimbursementsRoute
import com.usesecuro.feature.transactions.navigation.TransactionsFilterKey
import com.usesecuro.feature.transactions.navigation.TransactionsKey
import com.usesecuro.feature.transactions.navigation.UncategorizedTransactionsKey
import com.usesecuro.feature.transactions.ui.TransactionFilters
import com.usesecuro.feature.transactions.ui.TransactionsRoute
import com.usesecuro.feature.transactions.ui.editor.TransactionEditorRoute
import com.usesecuro.feature.transactions.ui.search.SearchOnly
import com.usesecuro.feature.transactions.ui.search.TransactionSearchRoute
import kotlinx.datetime.LocalDate

/**
 * Registers the transactions screens. The app owns the back stack, so this feature asks it to
 * [navigate] to a key or go [back].
 */
internal fun EntryProviderScope<NavKey>.transactionsEntry(
    navigate: (NavKey) -> Unit,
    back: () -> Unit,
) {
    // "Create rule" from one selected row opens the rule editor filled from it.
    val createRule: (RuleFromTransaction) -> Unit =
        { navigate(RuleEditorKey(fromTransaction = it)) }
    entry<TransactionsKey> {
        TransactionsRoute(onOpenEditor = navigate, onCreateRule = createRule)
    }
    entry<TransactionsFilterKey> { key ->
        TransactionsRoute(
            onOpenEditor = navigate,
            initialMonth = LocalDate.parse(key.month),
            initialFilters = TransactionFilters(
                // Reports call transactions without a category "uncategorized".
                categoryId = if (key.categoryId == "uncategorized") TransactionFilters.UNCATEGORIZED else key.categoryId,
                accountId = key.accountId,
                flaggedOnly = key.flaggedOnly,
            ),
            onBack = back,
            onCreateRule = createRule,
        )
    }
    entry<TransactionSearchKey> {
        TransactionSearchRoute(onOpenTransaction = { id ->
            navigate(
                TransactionEditorKey(
                    transactionId = id
                )
            )
        }, onBack = back, onCreateRule = createRule)
    }
    entry<FlaggedTransactionsKey> {
        TransactionSearchRoute(
            onOpenTransaction = { id -> navigate(TransactionEditorKey(transactionId = id)) },
            onBack = back,
            onCreateRule = createRule,
            openOnly = SearchOnly.FLAGGED,
        )
    }
    entry<UncategorizedTransactionsKey> {
        TransactionSearchRoute(
            onOpenTransaction = { id -> navigate(TransactionEditorKey(transactionId = id)) },
            onBack = back,
            onCreateRule = createRule,
            openOnly = SearchOnly.UNCATEGORIZED,
        )
    }
    // A new transaction's form grows out of the "add" button that opened it, and a saved
    // transaction's form out of its row in the list.
    entry<TransactionEditorKey>(
        metadata = { key ->
            val id = key.transactionId
            when {
                key.duplicateOf != null -> emptyMap()
                id == null -> ContainerTransform.target(ContainerTransform.NEW_TRANSACTION)
                else -> ContainerTransform.target(ContainerTransform.transaction(id))
            }
        },
    ) { key ->
        TransactionEditorRoute(
            transactionId = key.transactionId,
            date = key.date,
            accountId = key.accountId,
            kind = key.kind,
            onDone = back,
            onBack = back,
            onAddGroup = { navigate(GroupEditorKey()) },
            duplicateOf = key.duplicateOf,
            onDuplicate = { id -> navigate(TransactionEditorKey(duplicateOf = id)) },
            // The other side of a transfer opens on top; Back returns to this side.
            onOpenTransaction = { id -> navigate(TransactionEditorKey(transactionId = id)) },
            // A new rule from this transaction, or an existing one that also takes its description.
            onOpenRuleEditor = { ruleId, source ->
                navigate(
                    RuleEditorKey(
                        ruleId = ruleId,
                        fromTransaction = source
                    )
                )
            },
            onOpenLoanPayment = { id -> navigate(LoanPaymentKey(id)) },
            onOpenReimbursements = { id, asReimbursement -> navigate(ReimbursementsKey(id, asReimbursement)) },
        )
    }
    entry<LoanPaymentKey> { key -> LoanPaymentRoute(transactionId = key.transactionId, onBack = back) }
    entry<ReimbursementsKey> { key ->
        ReimbursementsRoute(transactionId = key.transactionId, asReimbursement = key.asReimbursement, onBack = back)
    }
}

/**
 * The transactions list without its title bar, for a host that shows it next to other screens
 * (the app's Accounts section).
 */
@Composable
fun TransactionsPane(
    navigate: (NavKey) -> Unit,
    modifier: Modifier = Modifier,
    parentPagerMoving: Boolean = false,
    onSelectingChange: (Boolean) -> Unit = {},
    onSelectionBar: ((@Composable () -> Unit)?) -> Unit = {},
    onImport: (() -> Unit)? = null,
) {
    TransactionsRoute(
        onOpenEditor = navigate,
        showTopBar = false,
        parentPagerMoving = parentPagerMoving,
        onSelectingChange = onSelectingChange,
        // The host shows the selection bar in place of its own title bar.
        onSelectionBar = onSelectionBar,
        hostShowsSelectionBar = true,
        modifier = modifier,
        onCreateRule = { navigate(RuleEditorKey(fromTransaction = it)) },
        onOpenSearch = { navigate(TransactionSearchKey) },
        onImport = onImport,
    )
}
