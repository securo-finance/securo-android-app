package com.usesecuro.feature.invoices.ui.recurring

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.usesecuro.feature.invoices.repositoryapi.Invoice
import com.usesecuro.feature.invoices.repositoryapi.InvoiceSchedulesRepository
import com.usesecuro.feature.invoices.repositoryapi.InvoicesError
import com.usesecuro.feature.invoices.repositoryapi.InvoicesRepository
import com.usesecuro.feature.invoices.repositoryapi.InvoicesResult
import com.usesecuro.feature.invoices.ui.InvoiceEvents
import com.usesecuro.feature.invoices.ui.editor.SaveFailure
import dagger.assisted.Assisted
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Why "Make recurring" can't be sent: the agreement's own rules, or a start after the invoice. */
internal sealed interface MakeRecurringError {
    data class Agreement(val error: ScheduleFormError) : MakeRecurringError

    data object StartAfterInvoice : MakeRecurringError
}

@Immutable
internal data class MakeRecurringUiState(
    val name: String = "",
    val form: AgreementForm = AgreementForm(),
    val invoice: Invoice? = null,
    val isLoading: Boolean = true,
    val isSaving: Boolean = false,
    val showErrors: Boolean = false,
    val failure: SaveFailure? = null,
    val loadError: InvoicesError? = null,
    /** The agreement made: the screen closes. */
    val createdId: String? = null,
) {
    val error: MakeRecurringError?
        get() {
            val invoice = invoice ?: return null
            val start = form.startDate ?: invoice.issueDate
            return when {
                start > invoice.issueDate -> MakeRecurringError.StartAfterInvoice
                else -> form.firstError(start)?.let { MakeRecurringError.Agreement(it) }
            }
        }
}

/**
 * "Make recurring": an issued invoice of ours becomes a period of a new agreement that bills the
 * same lines again; the name, start, payment terms and end are optional (Securo takes them from
 * the invoice).
 */
@HiltViewModel(assistedFactory = MakeRecurringViewModel.Factory::class)
internal class MakeRecurringViewModel @AssistedInject constructor(
    @Assisted private val invoiceId: String,
    private val repository: InvoiceSchedulesRepository,
    private val events: InvoiceEvents,
    invoices: InvoicesRepository,
) : ViewModel() {

    @AssistedFactory
    interface Factory {
        fun create(invoiceId: String): MakeRecurringViewModel
    }

    private val _uiState = MutableStateFlow(MakeRecurringUiState())
    val uiState: StateFlow<MakeRecurringUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            when (val result = invoices.invoice(invoiceId)) {
                is InvoicesResult.Success -> _uiState.update { it.copy(invoice = result.value, isLoading = false) }
                is InvoicesResult.Failure -> _uiState.update { it.copy(loadError = result.error, isLoading = false) }
            }
        }
    }

    fun updateName(name: String) = _uiState.update { it.copy(name = name.take(MAX_SCHEDULE_NAME), failure = null) }

    fun updateForm(form: AgreementForm) = _uiState.update { it.copy(form = form, failure = null) }

    fun save() {
        val state = _uiState.value
        if (state.invoice == null || state.isSaving || state.createdId != null) return
        if (state.error != null) return _uiState.update { it.copy(showErrors = true) }
        _uiState.update { it.copy(isSaving = true, showErrors = true, failure = null) }
        viewModelScope.launch {
            when (val result = repository.makeRecurring(invoiceId, state.form.toMakeRecurring(state.name))) {
                is InvoicesResult.Success -> {
                    events.notifyScheduleChanged(result.value.id)
                    events.notifyChanged(invoiceId)
                    _uiState.update { it.copy(isSaving = false, createdId = result.value.id) }
                }
                is InvoicesResult.Failure -> _uiState.update { it.copy(isSaving = false, failure = SaveFailure(result.error, result.code, result.message)) }
            }
        }
    }
}
