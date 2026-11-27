package com.usesecuro.feature.invoices.ui.recurring

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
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
import com.usesecuro.feature.invoices.ui.editor.SaveFailure
import com.usesecuro.feature.invoices.ui.editor.catalogChoices
import dagger.assisted.Assisted
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

@Immutable
internal data class TermEditorUiState(
    val form: TermForm,
    val isNew: Boolean,
    val isLoading: Boolean = true,
    val schedule: InvoiceSchedule? = null,
    val settings: InvoiceSettings = InvoiceSettings(),
    val products: List<Product> = emptyList(),
    val isSaving: Boolean = false,
    val showErrors: Boolean = false,
    val failure: SaveFailure? = null,
    val loadError: InvoicesError? = null,
    val isDone: Boolean = false,
) {
    /** The price in force from the start: its date can't move and it can't be removed. */
    val isFirst: Boolean get() = !isNew && schedule?.terms?.firstOrNull()?.effectiveFrom == form.effectiveFrom

    val canEdit: Boolean get() = schedule != null && schedule.status != ScheduleStatus.ENDED

    val catalog: List<CatalogChoice> get() = catalogChoices(products, schedule?.currency.orEmpty())
}

/**
 * One price term of an agreement: a new one (a raise from a later date, starting from the price
 * the next invoice would bill), or an existing one's lines and date; deleting one that no
 * invoice used yet.
 */
@HiltViewModel(assistedFactory = TermEditorViewModel.Factory::class)
internal class TermEditorViewModel @AssistedInject constructor(
    @Assisted("schedule") private val scheduleId: String,
    @Assisted("term") private val termId: String?,
    private val repository: InvoiceSchedulesRepository,
    private val events: InvoiceEvents,
    invoices: InvoicesRepository,
    products: ProductsRepository,
    today: Today,
) : ViewModel() {

    @AssistedFactory
    interface Factory {
        fun create(@Assisted("schedule") scheduleId: String, @Assisted("term") termId: String?): TermEditorViewModel
    }

    private val _uiState = MutableStateFlow(TermEditorUiState(form = TermForm(today.date()), isNew = termId == null))
    val uiState: StateFlow<TermEditorUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            val settings = async { invoices.settings() }
            val catalog = async { products.list(active = true) }
            val loaded = repository.schedule(scheduleId)
            _uiState.update { state ->
                var next = state.copy(isLoading = false)
                (settings.await() as? InvoicesResult.Success)?.let { next = next.copy(settings = it.value) }
                (catalog.await() as? InvoicesResult.Success)?.let { next = next.copy(products = it.value) }
                when (loaded) {
                    is InvoicesResult.Failure -> next.copy(loadError = loaded.error)
                    is InvoicesResult.Success -> {
                        val schedule = loaded.value
                        val term = termId?.let { id -> schedule.terms.firstOrNull { it.id == id } }
                        when {
                            termId != null && term == null -> next.copy(loadError = InvoicesError.NOT_FOUND)
                            term != null -> next.copy(schedule = schedule, form = term.toForm())
                            // A raise starts from what the next invoice would bill, from the next period.
                            else -> next.copy(
                                schedule = schedule,
                                form = (schedule.nextTerm ?: schedule.currentTerm)?.toForm()?.copy(effectiveFrom = schedule.nextPeriodStart ?: state.form.effectiveFrom)
                                    ?: state.form.copy(effectiveFrom = schedule.nextPeriodStart ?: state.form.effectiveFrom),
                            )
                        }
                    }
                }
            }
        }
    }

    fun updateForm(form: TermForm) = _uiState.update { it.copy(form = form, failure = null) }

    fun save() {
        val state = _uiState.value
        val schedule = state.schedule ?: return
        if (state.isSaving || state.isDone || !state.canEdit) return
        val start = schedule.startDate.takeUnless { state.isFirst }
        if (state.form.firstError(state.settings.taxFields, start) != null) return _uiState.update { it.copy(showErrors = true) }
        _uiState.update { it.copy(isSaving = true, showErrors = true, failure = null) }
        viewModelScope.launch {
            val input = state.form.toInput()
            finish(if (termId == null) repository.addTerm(scheduleId, input) else repository.updateTerm(scheduleId, termId, input))
        }
    }

    /** Removes the term (confirmed by the screen); the earlier price applies again. */
    fun delete() {
        val state = _uiState.value
        if (termId == null || state.isSaving || state.isFirst || !state.canEdit) return
        _uiState.update { it.copy(isSaving = true, failure = null) }
        viewModelScope.launch { finish(repository.deleteTerm(scheduleId, termId)) }
    }

    private fun finish(result: InvoicesResult<InvoiceSchedule>) = when (result) {
        is InvoicesResult.Success -> {
            events.notifyScheduleChanged(scheduleId)
            _uiState.update { it.copy(isSaving = false, isDone = true) }
        }
        is InvoicesResult.Failure -> _uiState.update { it.copy(isSaving = false, failure = SaveFailure(result.error, result.code, result.message)) }
    }
}
