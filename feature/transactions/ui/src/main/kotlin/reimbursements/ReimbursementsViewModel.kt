package com.usesecuro.feature.transactions.ui.reimbursements

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.usesecuro.core.common.money.parseAmount
import com.usesecuro.core.ui.calculator.toFieldText
import com.usesecuro.feature.accounts.repositoryapi.AccountsRepository
import com.usesecuro.feature.transactions.repositoryapi.LinkedTransaction
import com.usesecuro.feature.transactions.repositoryapi.ReimbursementDraft
import com.usesecuro.feature.transactions.repositoryapi.ReimbursementSide
import com.usesecuro.feature.transactions.repositoryapi.Transaction
import com.usesecuro.feature.transactions.repositoryapi.TransactionReimbursements
import com.usesecuro.feature.transactions.repositoryapi.TransactionsError
import com.usesecuro.feature.transactions.repositoryapi.TransactionsRepository
import com.usesecuro.feature.transactions.repositoryapi.TransactionsResult
import dagger.assisted.Assisted
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.math.BigDecimal

/** A row paying the anchor back, and the part of it typed. */
@Immutable
internal data class LinkRow(
    val row: LinkedTransaction,
    val amount: String,
    /** How much of the row this anchor may take: what is left of it, plus what this anchor already takes. */
    val available: BigDecimal,
) {
    val isValid: Boolean get() = parseAmount(amount)?.let { it.signum() > 0 && it <= available + CENT } == true
}

/** What a counterpart is about to pay back, and how much of it. */
@Immutable
internal data class PickedAnchor(val row: LinkedTransaction, val amount: String)

internal sealed interface ReimbursementMessage {
    data object Saved : ReimbursementMessage

    /**
     * This row no longer pays back [description]: saved at once from an X at the card's edge, where a
     * thumb misses most, so the snackbar offers to link it again for the same [amount].
     */
    data class Unlinked(val anchorId: String, val amount: BigDecimal, val description: String) : ReimbursementMessage

    /** Securo's [detail] says why, when it does (a transfer can't be linked…). */
    data class Failed(val error: TransactionsError, val detail: String?) : ReimbursementMessage
}

@Immutable
internal data class ReimbursementsUiState(
    /** `true`: this row pays others back (it picks anchors); `false`: others pay it back (it lists counterparts). */
    val asReimbursement: Boolean,
    val transaction: Transaction? = null,
    val accountNames: Map<String, String> = emptyMap(),
    val isLoading: Boolean = true,
    val loadError: TransactionsError? = null,
    val links: TransactionReimbursements? = null,
    /** The counterparts as edited; `null` until something changes. */
    val draft: List<LinkRow>? = null,
    val query: String = "",
    val candidates: List<LinkedTransaction> = emptyList(),
    val candidatesLoading: Boolean = false,
    val picked: PickedAnchor? = null,
    val isWorking: Boolean = false,
    val message: ReimbursementMessage? = null,
) {
    private val savedRows: List<LinkRow>
        get() = links?.counterparts.orEmpty().map { LinkRow(it.transaction, it.amount.toFieldText(), it.transaction.unallocated + it.amount) }

    val rows: List<LinkRow> get() = draft ?: savedRows

    /** Counterparts changed and not saved: leaving asks first. */
    val hasChanges: Boolean get() = draft != null && draft != savedRows

    val canSave: Boolean get() = links != null && hasChanges && rows.all { it.isValid } && !isWorking

    /** What the anchor would count as, in its currency; `null` while a counterpart is in another one. */
    val netPreview: BigDecimal?
        get() {
            val transaction = transaction ?: return null
            if (rows.any { it.row.amount.currency != transaction.amount.currency }) return null
            return transaction.amount.amount - rows.sumOf { parseAmount(it.amount) ?: BigDecimal.ZERO }
        }

    /** What this counterpart still has to give. */
    val unallocated: BigDecimal get() = links?.unallocated ?: transaction?.amount?.amount ?: BigDecimal.ZERO

    val pickedIsValid: Boolean
        get() = picked?.let { pick -> parseAmount(pick.amount)?.let { it.signum() > 0 && it <= unallocated + CENT } } == true

    /** Suggestions and results not linked already. */
    val shownCandidates: List<LinkedTransaction>
        get() {
            val linked = if (asReimbursement) links?.anchors.orEmpty().map { it.anchorId } else rows.map { it.row.id }
            return candidates.filter { it.id !in linked && it.id != transaction?.id }
        }
}

/**
 * Securo 0.24's reimbursement links of one row, online like the web's dialog: an anchor edits the
 * rows paying it back and saves them together; a counterpart links itself to what it pays back one
 * at a time (the link lives on the anchor: its other counterparts are read and sent back with it).
 */
@HiltViewModel(assistedFactory = ReimbursementsViewModel.Factory::class)
internal class ReimbursementsViewModel @AssistedInject constructor(
    @Assisted private val transactionId: String,
    @Assisted private val asReimbursement: Boolean,
    private val repository: TransactionsRepository,
    private val accountsRepository: AccountsRepository,
) : ViewModel() {

    @AssistedFactory
    interface Factory {
        fun create(transactionId: String, asReimbursement: Boolean): ReimbursementsViewModel
    }

    private val _uiState = MutableStateFlow(ReimbursementsUiState(asReimbursement))
    val uiState: StateFlow<ReimbursementsUiState> = _uiState.asStateFlow()
    private var search: Job? = null

    init {
        viewModelScope.launch {
            val transaction = repository.observeTransaction(transactionId).first()
            val names = accountsRepository.observeAccounts().first().associate { it.id to it.name }
            _uiState.update { it.copy(transaction = transaction, accountNames = names) }
        }
        load()
    }

    fun load() {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, loadError = null) }
            when (val result = repository.reimbursements(transactionId)) {
                is TransactionsResult.Success -> _uiState.update { it.copy(isLoading = false, links = result.value, draft = null) }
                is TransactionsResult.Failure -> _uiState.update { it.copy(isLoading = false, loadError = result.error) }
            }
            findCandidates(delayMillis = 0)
        }
    }

    fun onQueryChange(query: String) {
        _uiState.update { it.copy(query = query) }
        findCandidates(SEARCH_DELAY_MILLIS)
    }

    private fun findCandidates(delayMillis: Long) {
        search?.cancel()
        search = viewModelScope.launch {
            delay(delayMillis)
            _uiState.update { it.copy(candidatesLoading = true) }
            val side = if (asReimbursement) ReimbursementSide.ANCHORS else ReimbursementSide.COUNTERPARTS
            val result = repository.reimbursementCandidates(transactionId, side, _uiState.value.query)
            _uiState.update {
                it.copy(candidatesLoading = false, candidates = (result as? TransactionsResult.Success)?.value.orEmpty())
            }
        }
    }

    /** Adds a row paying this one back, with what is still to cover (or all of it, in another currency). */
    fun add(row: LinkedTransaction) = _uiState.update { state ->
        val focus = state.transaction?.amount
        val remaining = if (focus != null && row.amount.currency == focus.currency) {
            focus.amount - state.rows.sumOf { parseAmount(it.amount) ?: BigDecimal.ZERO }
        } else {
            row.unallocated
        }
        val amount = if (remaining > CENT) remaining.min(row.unallocated) else row.unallocated
        state.copy(draft = state.rows + LinkRow(row, amount.toFieldText(), row.unallocated))
    }

    fun onAmountChange(rowId: String, text: String) = _uiState.update { state ->
        state.copy(draft = state.rows.map { if (it.row.id == rowId) it.copy(amount = text) else it })
    }

    fun remove(rowId: String) = _uiState.update { state -> state.copy(draft = state.rows.filter { it.row.id != rowId }) }

    fun save() {
        val state = _uiState.value
        if (!state.canSave) return
        val allocations = state.rows.map { ReimbursementDraft(it.row.id, parseAmount(it.amount) ?: BigDecimal.ZERO) }
        work { repository.saveReimbursements(transactionId, allocations) }
    }

    /** Picks what this row pays back, offering what it still has to give (at most that row's amount). */
    fun pick(row: LinkedTransaction) = _uiState.update { state ->
        state.copy(picked = PickedAnchor(row, state.unallocated.min(row.amount.amount).max(BigDecimal.ZERO).toFieldText()))
    }

    fun onPickedAmountChange(text: String) = _uiState.update { state -> state.copy(picked = state.picked?.copy(amount = text)) }

    fun cancelPick() = _uiState.update { it.copy(picked = null) }

    fun linkPicked() {
        val state = _uiState.value
        val picked = state.picked ?: return
        if (!state.pickedIsValid) return
        saveOnAnchor(picked.row.id, parseAmount(picked.amount))
    }

    fun unlinkAnchor(anchorId: String) {
        val anchor = _uiState.value.links?.anchors.orEmpty().firstOrNull { it.anchorId == anchorId }
        val done = anchor?.let { ReimbursementMessage.Unlinked(anchorId, it.amount, it.transaction.description) }
        saveOnAnchor(anchorId, amount = null, done = done ?: ReimbursementMessage.Saved)
    }

    /** Links this row again to what it stopped paying back, for the part it paid before. */
    fun undoUnlink(unlinked: ReimbursementMessage.Unlinked) = saveOnAnchor(unlinked.anchorId, unlinked.amount)

    fun dismissMessage() = _uiState.update { it.copy(message = null) }

    /** The link lives on the anchor: its other counterparts go back with this row's new part (or without it). */
    private fun saveOnAnchor(
        anchorId: String,
        amount: BigDecimal?,
        done: ReimbursementMessage = ReimbursementMessage.Saved,
    ) = work(done) {
        when (val current = repository.reimbursements(anchorId)) {
            is TransactionsResult.Failure -> current
            is TransactionsResult.Success -> {
                val others = current.value.counterparts
                    .filter { it.counterpartId != transactionId }
                    .map { ReimbursementDraft(it.counterpartId, it.amount) }
                repository.saveReimbursements(anchorId, others + listOfNotNull(amount?.let { ReimbursementDraft(transactionId, it) }))
            }
        }
    }

    private fun work(done: ReimbursementMessage = ReimbursementMessage.Saved, call: suspend () -> TransactionsResult<*>) {
        if (_uiState.value.isWorking) return
        viewModelScope.launch {
            _uiState.update { it.copy(isWorking = true) }
            when (val result = call()) {
                is TransactionsResult.Success -> {
                    _uiState.update { it.copy(isWorking = false, picked = null, message = done) }
                    // This row's links, and what is left of the candidates, changed.
                    load()
                }
                is TransactionsResult.Failure ->
                    _uiState.update { it.copy(isWorking = false, message = ReimbursementMessage.Failed(result.error, result.message)) }
            }
        }
    }
}

/** Half a cent: amounts are compared to the cent, as Securo stores them. */
private val CENT = BigDecimal("0.005")

/** Typing pauses this long before a search goes out. */
private const val SEARCH_DELAY_MILLIS = 300L
