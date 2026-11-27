package com.usesecuro.feature.invoices.ui.settle

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.usesecuro.feature.invoices.repositoryapi.Invoice
import com.usesecuro.feature.invoices.repositoryapi.InvoicesError
import com.usesecuro.feature.invoices.repositoryapi.InvoicesRepository
import com.usesecuro.feature.invoices.repositoryapi.InvoicesResult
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

@Immutable
internal data class RecordDeductionUiState(
    val invoice: Invoice? = null,
    val form: DeductionForm = DeductionForm(),
    val isLoading: Boolean = true,
    val loadError: InvoicesError? = null,
    val isSaving: Boolean = false,
    val showErrors: Boolean = false,
    val failure: SettleFailure? = null,
    val isDone: Boolean = false,
)

/**
 * Closes part of an open invoice without money (tax the client withheld, a gateway's fee, an
 * exchange difference): the amount starts at what's left and can't go past it.
 */
@HiltViewModel(assistedFactory = RecordDeductionViewModel.Factory::class)
internal class RecordDeductionViewModel @AssistedInject constructor(
    @Assisted private val invoiceId: String,
    private val repository: InvoicesRepository,
    private val events: InvoiceEvents,
) : ViewModel() {

    @AssistedFactory
    interface Factory {
        fun create(invoiceId: String): RecordDeductionViewModel
    }

    private val _uiState = MutableStateFlow(RecordDeductionUiState())
    val uiState: StateFlow<RecordDeductionUiState> = _uiState.asStateFlow()

    init {
        load()
    }

    fun load() {
        _uiState.update { it.copy(isLoading = true, loadError = null) }
        viewModelScope.launch {
            _uiState.update { state ->
                when (val result = repository.invoice(invoiceId)) {
                    is InvoicesResult.Success -> state.copy(
                        invoice = result.value,
                        isLoading = false,
                        form = state.form.copy(amount = state.form.amount.ifEmpty { result.value.balance.cents().toPlainString() }),
                    )
                    is InvoicesResult.Failure -> state.copy(isLoading = false, loadError = result.error)
                }
            }
        }
    }

    fun updateForm(form: DeductionForm) = _uiState.update { it.copy(form = form, failure = null) }

    fun save() {
        val state = _uiState.value
        val invoice = state.invoice ?: return
        if (state.isSaving || state.isDone) return
        val input = state.form.toInput()
        if (state.form.firstError(invoice.balance) != null || input == null) return _uiState.update { it.copy(showErrors = true) }
        _uiState.update { it.copy(isSaving = true, failure = null, showErrors = true) }
        viewModelScope.launch {
            when (val result = repository.deduct(invoiceId, input)) {
                is InvoicesResult.Success -> {
                    events.notifyChanged(invoiceId)
                    events.notify(invoiceId, InvoiceNotice.DeductionRecorded)
                    _uiState.update { it.copy(isSaving = false, isDone = true) }
                }
                is InvoicesResult.Failure -> _uiState.update { it.copy(isSaving = false, failure = SettleFailure(result.error, result.code, result.message)) }
            }
        }
    }
}
