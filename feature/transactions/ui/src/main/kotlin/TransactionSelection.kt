package com.usesecuro.feature.transactions.ui

import androidx.compose.runtime.Immutable
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import com.usesecuro.core.files.DocumentFiles
import com.usesecuro.core.files.FileProblem
import com.usesecuro.core.files.FileResult
import com.usesecuro.feature.accounts.repositoryapi.AccountsRepository
import com.usesecuro.feature.transactions.ui.export.transactionsCsv
import com.usesecuro.core.ui.category.CategoryOption
import com.usesecuro.feature.categories.repositoryapi.CategoriesRepository
import com.usesecuro.feature.transactions.repositoryapi.BulkResult
import com.usesecuro.feature.transactions.repositoryapi.NoteTags
import com.usesecuro.feature.transactions.repositoryapi.Transaction
import com.usesecuro.feature.transactions.repositoryapi.TransactionSplit
import com.usesecuro.feature.transactions.repositoryapi.TransactionsError
import com.usesecuro.feature.transactions.repositoryapi.TransactionsRepository
import com.usesecuro.feature.transactions.repositoryapi.TransactionsResult

/** The bulk actions of the selection bar (the web's: category, tags, group, transfer link and delete). */
internal enum class BulkAction { CATEGORY, ADD_TAGS, REMOVE_TAGS, POSTED, DELETE, ADD_TO_GROUP, LINK_TRANSFER, EXPORT }

/**
 * What the last bulk action did, for the snackbar; [error] (and Securo's [detail]) when it failed,
 * [fileProblem] when the export couldn't be written.
 */
@Immutable
internal data class BulkOutcome(
    val action: BulkAction,
    val result: BulkResult,
    val error: TransactionsError? = null,
    val detail: String? = null,
    val fileProblem: FileProblem? = null,
)

@Immutable
internal data class SelectionState(
    val selected: Set<String> = emptySet(),
    /** The selected rows as they were picked, for the actions that depend on them. */
    val rows: Map<String, Transaction> = emptyMap(),
    /** A bulk action is running; the bar's actions wait. */
    val isWorking: Boolean = false,
    val outcome: BulkOutcome? = null,
    /** One row selected for "Link as transfer": the rows and manual accounts its other side can be. */
    val counterparts: CounterpartChoices? = null,
) {
    val isSelecting: Boolean get() = selected.isNotEmpty()

    /** The selected rows as they were picked. */
    val selectedRows: List<Transaction> get() = selected.mapNotNull(rows::get)

    /** "Link as transfer": ready with two fitting rows, else why not. */
    val transferLink: TransferLink get() = transferLinkFor(selectedRows)

    /** "Create rule" starts from one selected row, like the web; not from a fee (the form's rule). */
    val ruleSource: Transaction?
        get() = selectedRows.singleOrNull()
            ?.takeIf { selected.size == 1 && it.feeOfId == null && !it.isShared }
}

/**
 * Multi-select on a list of transactions and the bulk actions on it, for a ViewModel to hold.
 * Shared rows can't be selected (like the web); the repository skips the rows an action doesn't
 * fit and says how many. A finished action clears the selection.
 */
@OptIn(ExperimentalCoroutinesApi::class)
internal class TransactionSelection(
    private val repository: TransactionsRepository,
    private val scope: CoroutineScope,
    private val documentFiles: DocumentFiles,
    accountsRepository: AccountsRepository,
) {
    private val _state = MutableStateFlow(SelectionState())

    /** The selection, with the counterpart choices while one row that can be a transfer side is selected. */
    val state: StateFlow<SelectionState> = _state
        .map { (it.transferLink as? TransferLink.Counterpart)?.anchor }
        .distinctUntilChanged()
        .flatMapLatest { anchor ->
            if (anchor == null) {
                flowOf(null)
            } else {
                combine(
                    repository.observeAll(),
                    accountsRepository.observeAccounts()
                ) { all, accounts -> counterpartChoices(anchor, all, accounts) }
            }
        }
        .combine(_state) { choices, state -> state.copy(counterparts = choices?.takeIf { it.anchor.id == state.selected.singleOrNull() }) }
        .stateIn(scope, SharingStarted.Eagerly, SelectionState())

    fun toggle(transaction: Transaction) {
        if (transaction.isShared || _state.value.isWorking) return
        _state.update { state ->
            val id = transaction.id
            if (id in state.selected) {
                state.copy(selected = state.selected - id, rows = state.rows - id)
            } else {
                state.copy(selected = state.selected + id, rows = state.rows + (id to transaction))
            }
        }
    }

    /** Selects every row of [transactions] that can be selected. */
    fun selectAll(transactions: List<Transaction>) {
        if (_state.value.isWorking) return
        val rows = transactions.filterNot { it.isShared }.associateBy { it.id }
        _state.update { it.copy(selected = rows.keys, rows = rows) }
    }

    fun clear() {
        if (_state.value.isWorking) return
        _state.update { it.copy(selected = emptySet(), rows = emptyMap()) }
    }

    /** `null` leaves them without a category. */
    fun setCategory(categoryId: String?) =
        run(BulkAction.CATEGORY) { repository.setCategory(it, categoryId) }

    /** [input] as typed: tags separated by spaces or commas, with or without `#`. */
    fun addTags(input: String) {
        val tags = NoteTags.parse(input)
        if (tags.isNotEmpty()) run(BulkAction.ADD_TAGS) { repository.addTags(it, tags) }
    }

    fun removeTags(input: String) {
        val tags = NoteTags.parse(input)
        if (tags.isNotEmpty()) run(BulkAction.REMOVE_TAGS) { repository.removeTags(it, tags) }
    }

    /** Pending rows become posted; bank-synced ones keep the bank's status. */
    fun markPosted() = run(BulkAction.POSTED) { repository.markPosted(it) }

    fun delete() = run(BulkAction.DELETE) { repository.deleteAll(it) }

    /** Splits the selected rows with a group's members; rows that can't take it are skipped. */
    fun addToGroup(split: TransactionSplit) =
        run(BulkAction.ADD_TO_GROUP) { repository.addToGroup(it, split) }

    /** Pairs the two selected rows as one transfer, online; a failure keeps the selection. */
    fun linkAsTransfer() {
        val link = _state.value.transferLink as? TransferLink.Ready ?: return
        online { repository.linkAsTransfer(link.debit.id, link.credit.id) }
    }

    /** One row selected: pairs it with [counterpart] (a candidate), like [linkAsTransfer]. */
    fun linkWith(counterpart: Transaction) {
        val anchor = (_state.value.transferLink as? TransferLink.Counterpart)?.anchor ?: return
        val link = transferLinkFor(listOf(anchor, counterpart)) as? TransferLink.Ready ?: return
        online { repository.linkAsTransfer(link.debit.id, link.credit.id) }
    }

    /** One row selected: Securo records its other side on the manual account [accountId] and pairs them. */
    fun createCounterpart(accountId: String) {
        val anchor = (_state.value.transferLink as? TransferLink.Counterpart)?.anchor ?: return
        online { repository.createTransferCounterpart(anchor.id, accountId) }
    }

    /**
     * Writes the selected rows as CSV ([transactionsCsv], Securo's export columns) to [uri], a
     * document the user just created. A failed write keeps the selection and says why.
     */
    fun export(uri: String) {
        val rows = _state.value.selectedRows
        if (rows.isEmpty() || _state.value.isWorking) return
        _state.update { it.copy(isWorking = true) }
        scope.launch {
            val written = documentFiles.writeStream(uri) { out ->
                out.write(
                    transactionsCsv(rows).toByteArray(Charsets.UTF_8)
                )
            }
            when (written) {
                is FileResult.Ok -> _state.value = SelectionState(
                    outcome = BulkOutcome(
                        BulkAction.EXPORT,
                        BulkResult(changed = rows.size)
                    )
                )

                is FileResult.Failed -> _state.update {
                    it.copy(
                        isWorking = false,
                        outcome = BulkOutcome(
                            BulkAction.EXPORT,
                            BulkResult(0),
                            fileProblem = written.problem
                        )
                    )
                }
            }
        }
    }

    /** A transfer link made on Securo: a success ends the selection, a failure keeps it with the reason. */
    private fun online(call: suspend () -> TransactionsResult<Unit>) {
        if (_state.value.isWorking) return
        _state.update { it.copy(isWorking = true) }
        scope.launch {
            when (val result = call()) {
                is TransactionsResult.Success -> _state.value = SelectionState(
                    outcome = BulkOutcome(
                        BulkAction.LINK_TRANSFER,
                        BulkResult(changed = 2)
                    )
                )

                is TransactionsResult.Failure -> _state.update {
                    it.copy(
                        isWorking = false,
                        outcome = BulkOutcome(
                            BulkAction.LINK_TRANSFER,
                            BulkResult(0),
                            result.error,
                            result.message
                        )
                    )
                }
            }
        }
    }

    fun dismissOutcome() = _state.update { it.copy(outcome = null) }

    /** Shows [outcome] in the snackbar (a transaction deleted from its form). */
    fun show(outcome: BulkOutcome) = _state.update { it.copy(outcome = outcome) }

    private fun run(action: BulkAction, block: suspend (Set<String>) -> BulkResult) {
        val ids = _state.value.selected
        if (ids.isEmpty() || _state.value.isWorking) return
        _state.update { it.copy(isWorking = true) }
        scope.launch {
            val result = block(ids)
            _state.value = SelectionState(outcome = BulkOutcome(action, result))
        }
    }
}

/** The visible categories for the bulk "Change category" list, with their groups' names (like the form's picker). */
internal fun CategoriesRepository.bulkCategoryOptions(): Flow<List<CategoryOption>> =
    combine(observeCategories(), observeGroups()) { categories, groups ->
        val groupNames = groups.associate { it.id to it.name }
        categories.filterNot { it.isHidden }.map {
            CategoryOption(
                it.id,
                it.name,
                it.color,
                it.groupId?.let(groupNames::get),
                it.icon
            )
        }
    }
