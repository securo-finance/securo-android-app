package com.usesecuro.feature.invoices.ui.recurring

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.usesecuro.core.model.SupportedCurrency
import com.usesecuro.feature.accounts.repositoryapi.AccountsRepository
import com.usesecuro.feature.auth.repositoryapi.AuthRepository
import com.usesecuro.feature.invoices.repositoryapi.InvoiceSchedule
import com.usesecuro.feature.invoices.repositoryapi.InvoiceSchedulesRepository
import com.usesecuro.feature.invoices.repositoryapi.InvoiceSettings
import com.usesecuro.feature.invoices.repositoryapi.InvoicesError
import com.usesecuro.feature.invoices.repositoryapi.InvoicesRepository
import com.usesecuro.feature.invoices.repositoryapi.InvoicesResult
import com.usesecuro.feature.invoices.repositoryapi.Product
import com.usesecuro.feature.invoices.repositoryapi.ProductsRepository
import com.usesecuro.feature.invoices.repositoryapi.ScheduleStatus
import com.usesecuro.feature.invoices.ui.InvoiceEvents
import com.usesecuro.feature.invoices.ui.Today
import com.usesecuro.feature.invoices.ui.editor.CatalogChoice
import com.usesecuro.feature.invoices.ui.editor.PayeeOption
import com.usesecuro.feature.invoices.ui.editor.SaveFailure
import com.usesecuro.feature.invoices.ui.editor.catalogChoices
import com.usesecuro.feature.payees.repositoryapi.PayeesRepository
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

@Immutable
internal data class ScheduleEditorUiState(
    val form: ScheduleForm,
    val isNew: Boolean,
    val isLoading: Boolean = true,
    /** The agreement being edited, once read. */
    val schedule: InvoiceSchedule? = null,
    val settings: InvoiceSettings = InvoiceSettings(),
    val payees: List<PayeeOption> = emptyList(),
    val currencies: List<SupportedCurrency> = SupportedCurrency.Defaults,
    val products: List<Product> = emptyList(),
    val isSaving: Boolean = false,
    val showErrors: Boolean = false,
    val failure: SaveFailure? = null,
    val loadError: InvoicesError? = null,
    val isDone: Boolean = false,
) {
    /** Securo fixes the cadence, start and currency once an invoice exists under the agreement. */
    val isLocked: Boolean get() = (schedule?.invoiceCount ?: 0) > 0

    /** An ended agreement can't change. */
    val isEnded: Boolean get() = schedule?.status == ScheduleStatus.ENDED

    val catalog: List<CatalogChoice> get() = catalogChoices(products, form.currency)
}

/**
 * The agreement form: a new agreement with its first price (lines from the catalog or typed), or
 * an existing one's own fields; its prices change as terms on the detail. Checked like Securo
 * before anything is sent.
 */
@HiltViewModel(assistedFactory = ScheduleEditorViewModel.Factory::class)
internal class ScheduleEditorViewModel @AssistedInject constructor(
    @Assisted private val scheduleId: String?,
    private val repository: InvoiceSchedulesRepository,
    private val events: InvoiceEvents,
    invoices: InvoicesRepository,
    products: ProductsRepository,
    payees: PayeesRepository,
    authRepository: AuthRepository,
    accountsRepository: AccountsRepository,
    today: Today,
) : ViewModel() {

    @AssistedFactory
    interface Factory {
        fun create(scheduleId: String?): ScheduleEditorViewModel
    }

    private val today = today.date()

    private val _uiState = MutableStateFlow(
        ScheduleEditorUiState(
            form = ScheduleForm(agreement = AgreementForm(startDate = this.today), term = TermForm(this.today)),
            isNew = scheduleId == null,
        ),
    )
    val uiState: StateFlow<ScheduleEditorUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            val currencies = async { authRepository.supportedCurrencies() }
            val settings = async { invoices.settings() }
            val catalog = async { products.list(active = true) }
            val schedule = scheduleId?.let { id -> async { repository.schedule(id) } }
            val primary = accountsRepository.primaryCurrency.first()?.value
            val clients = payees.observePayees().first()
                .map { PayeeOption(it.id, it.name, it.isFavorite) }
                .sortedWith(compareByDescending<PayeeOption> { it.isFavorite }.thenBy { it.name.lowercase() })
            val loaded = schedule?.await()
            _uiState.update { state ->
                var next = state.copy(isLoading = false, payees = clients, currencies = currencies.await().ifEmpty { SupportedCurrency.Defaults })
                (settings.await() as? InvoicesResult.Success)?.let { next = next.copy(settings = it.value) }
                (catalog.await() as? InvoicesResult.Success)?.let { next = next.copy(products = it.value) }
                when (loaded) {
                    null -> next.copy(form = next.form.copy(currency = primary ?: DEFAULT_CURRENCY))
                    is InvoicesResult.Success -> next.copy(schedule = loaded.value, form = loaded.value.toForm())
                    is InvoicesResult.Failure -> next.copy(loadError = loaded.error)
                }
            }
        }
    }

    fun updateForm(form: ScheduleForm) = _uiState.update { it.copy(form = form, failure = null) }

    fun save() {
        val state = _uiState.value
        if (state.isSaving || state.isLoading || state.isDone || state.isEnded) return
        if (state.form.firstError(state.settings.taxFields, state.isNew) != null) return _uiState.update { it.copy(showErrors = true) }
        _uiState.update { it.copy(isSaving = true, showErrors = true, failure = null) }
        viewModelScope.launch {
            val input = state.form.toInput(today)
            val result = when (val schedule = state.schedule) {
                null -> {
                    val term = state.form.term.toInput()
                    repository.create(input, term.lines, term.discount)
                }
                else -> repository.update(schedule.id, input)
            }
            when (result) {
                is InvoicesResult.Success -> {
                    events.notifyScheduleChanged(result.value.id)
                    _uiState.update { it.copy(isSaving = false, isDone = true) }
                }
                is InvoicesResult.Failure -> _uiState.update { it.copy(isSaving = false, failure = SaveFailure(result.error, result.code, result.message)) }
            }
        }
    }

    private companion object {
        /** Securo's own default, when the user has no primary currency yet. */
        const val DEFAULT_CURRENCY = "USD"
    }
}
