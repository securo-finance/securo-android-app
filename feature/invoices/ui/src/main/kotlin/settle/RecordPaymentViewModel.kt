package com.usesecuro.feature.invoices.ui.settle

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.usesecuro.feature.invoices.repositoryapi.Invoice
import com.usesecuro.feature.invoices.repositoryapi.InvoicesError
import com.usesecuro.feature.invoices.repositoryapi.InvoicesRepository
import com.usesecuro.feature.invoices.repositoryapi.InvoicesResult
import com.usesecuro.feature.invoices.repositoryapi.PaymentCandidate
import com.usesecuro.feature.invoices.ui.InvoiceEvents
import com.usesecuro.feature.invoices.ui.InvoiceNotice
import dagger.assisted.Assisted
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Why Securo refused (or couldn't be reached). */
@Immutable
internal data class SettleFailure(val error: InvoicesError, val code: String? = null, val detail: String? = null)

@Immutable
internal data class RecordPaymentUiState(
    val invoice: Invoice? = null,
    /** Only those that can pay this invoice ([eligibleCandidates]), newest first. */
    val candidates: List<PaymentCandidate> = emptyList(),
    val form: PaymentForm = PaymentForm(),
    val isLoading: Boolean = true,
    val loadError: InvoicesError? = null,
    val isSaving: Boolean = false,
    /** A save was tried: the form's problems show from now on. */
    val showErrors: Boolean = false,
    val failure: SettleFailure? = null,
    /** Recorded: the screen closes. */
    val isDone: Boolean = false,
) {
    val selected: PaymentCandidate? get() = candidates.firstOrNull { it.transactionId == form.transactionId }
}

/**
 * Records a payment against an open invoice, like the web's "Record payment": pick one of the
 * server's latest transactions moving money the invoice's way, in its currency; the amount starts
 * at what it can cover; a short payment may record the difference as a deduction, sent after the
 * payment with its transaction. Once the payment is in, the screen closes even if the difference
 * fails (trying again would link the same payment twice), and the detail says why.
 */
@HiltViewModel(assistedFactory = RecordPaymentViewModel.Factory::class)
internal class RecordPaymentViewModel @AssistedInject constructor(
    @Assisted private val invoiceId: String,
    private val repository: InvoicesRepository,
    private val events: InvoiceEvents,
) : ViewModel() {

    @AssistedFactory
    interface Factory {
        fun create(invoiceId: String): RecordPaymentViewModel
    }

    private val _uiState = MutableStateFlow(RecordPaymentUiState())
    val uiState: StateFlow<RecordPaymentUiState> = _uiState.asStateFlow()

    init {
        load()
    }

    fun load() {
        _uiState.update { it.copy(isLoading = true, loadError = null) }
        viewModelScope.launch {
            val invoice = when (val result = repository.invoice(invoiceId)) {
                is InvoicesResult.Success -> result.value
                is InvoicesResult.Failure -> return@launch _uiState.update { it.copy(isLoading = false, loadError = result.error) }
            }
            val candidates = repository.paymentCandidates(invoice.direction)
            _uiState.update { state ->
                when (candidates) {
                    is InvoicesResult.Success -> state.copy(invoice = invoice, candidates = eligibleCandidates(candidates.value, invoice), isLoading = false)
                    is InvoicesResult.Failure -> state.copy(invoice = invoice, isLoading = false, loadError = candidates.error)
                }
            }
        }
    }

    /** Picks a transaction; the amount becomes what it can cover. */
    fun select(transactionId: String) = _uiState.update { state ->
        val invoice = state.invoice ?: return@update state
        val candidate = state.candidates.firstOrNull { it.transactionId == transactionId } ?: return@update state
        state.copy(form = state.form.copy(transactionId = transactionId, amount = defaultPaymentAmount(candidate, invoice).toPlainString()), failure = null)
    }

    fun updateForm(form: PaymentForm) = _uiState.update { it.copy(form = form, failure = null) }

    fun save() {
        val state = _uiState.value
        val invoice = state.invoice ?: return
        if (state.isSaving || state.isDone) return
        if (state.form.firstError(invoice, state.candidates) != null) return _uiState.update { it.copy(showErrors = true) }
        val transactionId = state.form.transactionId ?: return
        val amount = state.form.parsedAmount?.cents() ?: return
        val difference = state.form.differenceDeduction(invoice)
        _uiState.update { it.copy(isSaving = true, failure = null, showErrors = true) }
        viewModelScope.launch {
            when (val linked = repository.allocate(invoiceId, transactionId, amount)) {
                is InvoicesResult.Failure -> return@launch _uiState.update {
                    it.copy(isSaving = false, failure = SettleFailure(linked.error, linked.code, linked.message))
                }
                is InvoicesResult.Success -> Unit
            }
            val notice = when (val deducted = difference?.let { repository.deduct(invoiceId, it) }) {
                null -> InvoiceNotice.PaymentRecorded(withDeduction = false)
                is InvoicesResult.Success -> InvoiceNotice.PaymentRecorded(withDeduction = true)
                is InvoicesResult.Failure -> InvoiceNotice.DifferenceFailed(deducted.error, deducted.code, deducted.message)
            }
            events.notifyChanged(invoiceId)
            events.notify(invoiceId, notice)
            _uiState.update { it.copy(isSaving = false, isDone = true) }
        }
    }
}
