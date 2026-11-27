package com.usesecuro.feature.dashboard.ui.selection

import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.SelectAll
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import com.usesecuro.core.ui.dialog.SecuroAlertDialog
import com.usesecuro.core.ui.topbar.SecuroSelectionTopAppBar
import com.usesecuro.feature.dashboard.ui.R
import com.usesecuro.feature.transactions.repositoryapi.BulkResult
import com.usesecuro.feature.transactions.repositoryapi.Transaction
import com.usesecuro.feature.transactions.repositoryapi.TransactionsRepository

/** Multi-select on a Dashboard list of transactions, to delete them; [deleted] is the last delete's result, for the snackbar. */
@Immutable
internal data class DeleteSelection(
    val selected: Set<String> = emptySet(),
    val isWorking: Boolean = false,
    val deleted: BulkResult? = null,
) {
    val isSelecting: Boolean get() = selected.isNotEmpty()
}

/** What the selection bar and the rows do with the selection. */
@Immutable
internal class DeleteSelectionActions(
    val onToggle: (Transaction) -> Unit = {},
    val onSelectAll: (List<Transaction>) -> Unit = {},
    val onClear: () -> Unit = {},
    val onDelete: () -> Unit = {},
    val onDismissOutcome: () -> Unit = {},
)

/**
 * The selection, for a ViewModel to hold. Shared rows can't be selected (like the Transactions
 * list); deleting goes through the repository's offline-first `deleteAll`, so a transfer's other
 * side and a tied fee go too, and only the selected installment of a series.
 */
internal class DeleteSelectionProcessor(
    private val repository: TransactionsRepository,
    private val scope: CoroutineScope,
) {
    private val _state = MutableStateFlow(DeleteSelection())
    val state: StateFlow<DeleteSelection> = _state.asStateFlow()

    fun toggle(transaction: Transaction) {
        if (transaction.isShared || _state.value.isWorking) return
        _state.update { state ->
            val id = transaction.id
            state.copy(selected = if (id in state.selected) state.selected - id else state.selected + id)
        }
    }

    fun selectAll(transactions: List<Transaction>) {
        if (_state.value.isWorking) return
        _state.update {
            it.copy(
                selected = transactions.filterNot(Transaction::isShared)
                    .mapTo(mutableSetOf(), Transaction::id)
            )
        }
    }

    fun clear() {
        if (_state.value.isWorking || !_state.value.isSelecting) return
        _state.update { it.copy(selected = emptySet()) }
    }

    fun delete() {
        val ids = _state.value.selected
        if (ids.isEmpty() || _state.value.isWorking) return
        _state.update { it.copy(isWorking = true) }
        scope.launch {
            val result = repository.deleteAll(ids)
            _state.value = DeleteSelection(deleted = result)
        }
    }

    fun dismissOutcome() = _state.update { it.copy(deleted = null) }
}

/** The bar shown instead of the screen's top bar while rows are selected: the count, Select all and Delete (confirmed). */
@Composable
internal fun DeleteSelectionBar(
    selection: DeleteSelection,
    actions: DeleteSelectionActions,
    /** The rows the list shows, for Select all. */
    shown: List<Transaction>,
    modifier: Modifier = Modifier,
    windowInsets: WindowInsets = TopAppBarDefaults.windowInsets,
) {
    var confirming by rememberSaveable { mutableStateOf(false) }
    val count = selection.selected.size
    SecuroSelectionTopAppBar(
        title = pluralStringResource(R.plurals.feature_dashboard_ui_selected, count, count),
        onClearSelection = actions.onClear,
        modifier = modifier,
        windowInsets = windowInsets,
    ) {
        IconButton(onClick = { actions.onSelectAll(shown) }, enabled = !selection.isWorking) {
            Icon(
                Icons.Rounded.SelectAll,
                contentDescription = stringResource(R.string.feature_dashboard_ui_select_all)
            )
        }
        IconButton(onClick = { confirming = true }, enabled = !selection.isWorking) {
            Icon(
                Icons.Rounded.Delete,
                contentDescription = stringResource(R.string.feature_dashboard_ui_delete)
            )
        }
    }
    if (confirming) {
        SecuroAlertDialog(
            title = pluralStringResource(R.plurals.feature_dashboard_ui_delete_title, count, count),
            text = stringResource(R.string.feature_dashboard_ui_delete_body),
            confirmText = stringResource(R.string.feature_dashboard_ui_delete),
            onConfirm = {
                confirming = false
                actions.onDelete()
            },
            onDismiss = { confirming = false },
            destructive = true,
        )
    }
}

/** The snackbar's text after a delete: "3 transactions deleted". */
@Composable
@ReadOnlyComposable
internal fun deletedMessage(result: BulkResult): String =
    pluralStringResource(R.plurals.feature_dashboard_ui_deleted, result.changed, result.changed)
