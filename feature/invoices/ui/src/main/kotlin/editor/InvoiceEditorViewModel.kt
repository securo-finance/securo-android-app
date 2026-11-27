package com.usesecuro.feature.invoices.ui.editor

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.usesecuro.core.model.SupportedCurrency
import com.usesecuro.core.ui.form.CreateFailure
import com.usesecuro.core.ui.form.CreateStatus
import com.usesecuro.feature.accounts.repositoryapi.AccountsRepository
import com.usesecuro.feature.auth.repositoryapi.AuthRepository
import com.usesecuro.feature.invoices.repositoryapi.Invoice
import com.usesecuro.feature.invoices.repositoryapi.InvoiceDirection
import com.usesecuro.feature.invoices.repositoryapi.InvoiceSettings
import com.usesecuro.feature.invoices.repositoryapi.InvoicesError
import com.usesecuro.feature.invoices.repositoryapi.InvoicesRepository
import com.usesecuro.feature.invoices.repositoryapi.InvoicesResult
import com.usesecuro.feature.invoices.repositoryapi.Product
import com.usesecuro.feature.invoices.repositoryapi.ProductsRepository
import com.usesecuro.feature.invoices.ui.InvoiceEvents
import com.usesecuro.feature.invoices.ui.Today
import com.usesecuro.feature.payees.repositoryapi.PayeeDraft
import com.usesecuro.feature.payees.repositoryapi.PayeesError
import com.usesecuro.feature.payees.repositoryapi.PayeesRepository
import com.usesecuro.feature.payees.repositoryapi.PayeesResult
import dagger.assisted.Assisted
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** A client or supplier to pick (Securo's payees). */
@Immutable
internal data class PayeeOption(val id: String, val name: String, val isFavorite: Boolean)

/** Why saving failed on the server. */
@Immutable
internal data class SaveFailure(val error: InvoicesError, val code: String? = null, val detail: String? = null)

@Immutable
internal data class InvoiceEditorUiState(
    val direction: InvoiceDirection,
    val form: InvoiceForm,
    val isNew: Boolean,
    val isLoading: Boolean = true,
    /** The invoice being edited, once read. */
    val invoice: Invoice? = null,
    val settings: InvoiceSettings = InvoiceSettings(),
    val payees: List<PayeeOption> = emptyList(),
    val currencies: List<SupportedCurrency> = SupportedCurrency.Defaults,
    /** The active catalog, for the lines' product pickers (empty offline or without products). */
    val products: List<Product> = emptyList(),
    val payeeCreate: CreateStatus = CreateStatus(),
    val isSaving: Boolean = false,
    /** A save was tried: the form's problems show from now on. */
    val showErrors: Boolean = false,
    val failure: SaveFailure? = null,
    /** It couldn't be read (editing). */
    val loadError: InvoicesError? = null,
    /** Saved: the screen closes. */
    val isDone: Boolean = false,
) {
    /** An issued invoice: Securo only lets its notes change. */
    val notesOnly: Boolean get() = invoice?.isDraft == false

    /** What the line pickers offer in the form's currency. */
    val catalog: List<CatalogChoice> get() = catalogChoices(products, form.currency)
}

/**
 * The invoice form: a new invoice (to collect or to pay), a draft's whole content, or an issued
 * invoice's notes. Checked on the device as Securo would ([firstError]) before anything is sent.
 */
@HiltViewModel(assistedFactory = InvoiceEditorViewModel.Factory::class)
internal class InvoiceEditorViewModel @AssistedInject constructor(
    @Assisted private val invoiceId: String?,
    @Assisted payable: Boolean,
    private val repository: InvoicesRepository,
    private val payeesRepository: PayeesRepository,
    productsRepository: ProductsRepository,
    private val events: InvoiceEvents,
    authRepository: AuthRepository,
    accountsRepository: AccountsRepository,
    today: Today,
) : ViewModel() {

    @AssistedFactory
    interface Factory {
        fun create(invoiceId: String?, payable: Boolean): InvoiceEditorViewModel
    }

    private val _uiState = MutableStateFlow(
        InvoiceEditorUiState(
            direction = if (payable) InvoiceDirection.PAYABLE else InvoiceDirection.RECEIVABLE,
            form = InvoiceForm(issueDate = today.date()),
            isNew = invoiceId == null,
        ),
    )
    val uiState: StateFlow<InvoiceEditorUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            val currencies = async { authRepository.supportedCurrencies() }
            val settings = async { repository.settings() }
            val invoice = invoiceId?.let { id -> async { repository.invoice(id) } }
            val products = async { productsRepository.list(active = true) }
            val primary = accountsRepository.primaryCurrency.first()?.value
            val payees = payeesRepository.observePayees().first()
                .map { PayeeOption(it.id, it.name, it.isFavorite) }
                .sortedWith(PayeeOrder)
            val loaded = invoice?.await()
            _uiState.update { state ->
                var next = state.copy(isLoading = false, payees = payees, currencies = currencies.await().ifEmpty { SupportedCurrency.Defaults })
                (settings.await() as? InvoicesResult.Success)?.let { next = next.copy(settings = it.value) }
                (products.await() as? InvoicesResult.Success)?.let { next = next.copy(products = it.value) }
                when (loaded) {
                    null -> next.copy(form = next.form.copy(currency = primary ?: DEFAULT_CURRENCY))
                    is InvoicesResult.Success -> next.copy(invoice = loaded.value, direction = loaded.value.direction, form = loaded.value.toForm())
                    is InvoicesResult.Failure -> next.copy(loadError = loaded.error)
                }
            }
        }
    }

    fun updateForm(form: InvoiceForm) = _uiState.update { it.copy(form = form, failure = null) }

    /**
     * Saves: an issued invoice's notes, a draft's content, or a new invoice, kept a draft when
     * [asDraft] (else as the workspace's settings say: issued right away, or a draft).
     */
    fun save(asDraft: Boolean = false) {
        val state = _uiState.value
        if (state.isSaving || state.isLoading || state.isDone) return
        val invoice = state.invoice
        val issuing = state.isNew && !asDraft && state.settings.issuesOnCreate
        if (!state.notesOnly && state.form.firstError(state.settings, issuing) != null) {
            _uiState.update { it.copy(showErrors = true) }
            return
        }
        _uiState.update { it.copy(isSaving = true, failure = null, showErrors = true) }
        viewModelScope.launch {
            val result = when {
                invoice == null -> repository.create(state.form.toDraft(state.direction), asDraft = asDraft || !state.settings.issuesOnCreate)
                state.notesOnly -> repository.updateNotes(invoice.id, state.form.notes, state.form.internalNotes)
                else -> repository.updateDraft(invoice.id, state.form.toDraft(state.direction))
            }
            when (result) {
                is InvoicesResult.Success -> {
                    events.notifyChanged(result.value.id)
                    _uiState.update { it.copy(isSaving = false, isDone = true) }
                }
                is InvoicesResult.Failure -> _uiState.update { it.copy(isSaving = false, failure = SaveFailure(result.error, result.code, result.message)) }
            }
        }
    }

    /** "Create “…”" in the client picker: Securo makes the payee (name only), and it's selected. */
    fun createPayee(name: String) {
        val trimmed = name.trim()
        if (trimmed.isEmpty() || _uiState.value.payeeCreate.isCreating) return
        _uiState.update { it.copy(payeeCreate = CreateStatus(isCreating = true)) }
        viewModelScope.launch {
            when (val result = payeesRepository.create(PayeeDraft(name = trimmed))) {
                is PayeesResult.Success -> _uiState.update { state ->
                    val option = PayeeOption(result.value, trimmed, isFavorite = false)
                    state.copy(
                        payees = (state.payees.filterNot { it.id == option.id } + option).sortedWith(PayeeOrder),
                        form = state.form.copy(payeeId = option.id),
                        payeeCreate = CreateStatus(),
                    )
                }
                is PayeesResult.Failure -> _uiState.update {
                    it.copy(
                        payeeCreate = when (result.error) {
                            PayeesError.OFFLINE -> CreateStatus(failure = CreateFailure.OFFLINE)
                            PayeesError.READ_ONLY -> CreateStatus(failure = CreateFailure.READ_ONLY)
                            else -> CreateStatus(failure = CreateFailure.FAILED, detail = result.message)
                        },
                    )
                }
            }
        }
    }

    fun clearCreateError() = _uiState.update { if (it.payeeCreate.isCreating) it else it.copy(payeeCreate = CreateStatus()) }

    private companion object {
        /** Securo's own default, when the user has no primary currency yet. */
        const val DEFAULT_CURRENCY = "USD"

        /** Favorites first, then by name, like the transaction form's payees. */
        val PayeeOrder: Comparator<PayeeOption> = compareByDescending<PayeeOption> { it.isFavorite }.thenBy { it.name.lowercase() }
    }
}
