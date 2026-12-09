package com.usesecuro.feature.budgets.ui.suggestions

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.assisted.Assisted
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.datetime.LocalDate
import com.usesecuro.feature.budgets.repositoryapi.BudgetDraft
import com.usesecuro.feature.budgets.repositoryapi.BudgetSuggestion
import com.usesecuro.feature.budgets.repositoryapi.BudgetsError
import com.usesecuro.feature.budgets.repositoryapi.BudgetsRepository
import com.usesecuro.feature.budgets.repositoryapi.BudgetsResult

internal data class BudgetSuggestionsUiState(
    val month: LocalDate,
    /** How many months back the suggestions average (3, 6 or 12, like the web). */
    val months: Int = SUGGESTION_MONTHS.first(),
    val suggestions: List<BudgetSuggestion> = emptyList(),
    /** Categories picked to get a budget; those without one start picked. */
    val picked: Set<String> = emptySet(),
    val isLoading: Boolean = true,
    /**
     * Another period is loading while the last one's rows stay on screen: they are swapped in place
     * when it lands, so the list never blanks out between 3, 6 and 12 months.
     */
    val isRefreshing: Boolean = false,
    val error: BudgetsError? = null,
    val isDone: Boolean = false,
)

/** The months the suggestions can look back over. */
internal val SUGGESTION_MONTHS = listOf(3, 6, 12)

/**
 * Securo 0.19's suggested limits: the average spent per category over the last months, read online.
 * The picked ones become this month's budgets, offline-first like any budget made in the app.
 */
@HiltViewModel(assistedFactory = BudgetSuggestionsViewModel.Factory::class)
internal class BudgetSuggestionsViewModel @AssistedInject constructor(
    @Assisted month: LocalDate,
    private val repository: BudgetsRepository,
) : ViewModel() {
    private val _uiState = MutableStateFlow(BudgetSuggestionsUiState(month = month))
    val uiState: StateFlow<BudgetSuggestionsUiState> = _uiState.asStateFlow()
    private var loading: Job? = null

    init {
        load()
    }

    fun selectMonths(months: Int) {
        if (months == _uiState.value.months) return
        _uiState.update { it.copy(months = months) }
        load()
    }

    fun toggle(categoryId: String) = _uiState.update { state ->
        state.copy(picked = if (categoryId in state.picked) state.picked - categoryId else state.picked + categoryId)
    }

    fun retry() = load()

    /**
     * Creates a one-month budget for every picked suggestion. Not while another period loads: the
     * rows on screen still carry the previous period's amounts.
     */
    fun addPicked() {
        val state = _uiState.value
        // After a failed load the rows on screen belong to the period before it, not the chosen one.
        if (state.isRefreshing || state.isLoading || state.error != null) return
        viewModelScope.launch {
            state.suggestions.filter { it.categoryId in state.picked && it.amount.amount.signum() > 0 }.forEach { suggestion ->
                repository.create(
                    BudgetDraft(
                        suggestion.categoryId,
                        suggestion.amount.amount,
                        state.month,
                        isRecurring = false
                    )
                )
            }
            _uiState.update { it.copy(isDone = true) }
        }
    }

    private fun load() {
        loading?.cancel()
        val state = _uiState.value
        // Rows already shown stay while another period loads; only a first load (or a retry after an
        // error, which has no rows) shows the skeleton.
        val keepRows = state.suggestions.isNotEmpty() && state.error == null
        _uiState.update { it.copy(isLoading = !keepRows, isRefreshing = keepRows, error = null) }
        loading = viewModelScope.launch {
            val result = repository.suggestions(state.month, state.months)
            _uiState.update { current ->
                when (result) {
                    is BudgetsResult.Success -> current.copy(
                        suggestions = result.value,
                        picked = pickedAfter(current, result.value),
                        isLoading = false,
                        isRefreshing = false,
                    )

                    is BudgetsResult.Failure -> current.copy(
                        error = result.error,
                        isLoading = false,
                        isRefreshing = false,
                    )
                }
            }
        }
    }

    /**
     * The picks once [fresh] suggestions arrive: a category already on screen keeps the person's own
     * choice (ticked or not), a new one starts picked when it has no budget. Either way only with
     * something to suggest: a zero amount would make an empty budget.
     */
    private fun pickedAfter(current: BudgetSuggestionsUiState, fresh: List<BudgetSuggestion>): Set<String> {
        val shown = current.suggestions.mapTo(mutableSetOf()) { it.categoryId }
        return fresh.filter { suggestion ->
            val hasAmount = suggestion.amount.amount.signum() > 0
            if (suggestion.categoryId in shown) {
                hasAmount && suggestion.categoryId in current.picked
            } else {
                hasAmount && !suggestion.hasBudget
            }
        }.mapTo(mutableSetOf()) { it.categoryId }
    }

    @AssistedFactory
    interface Factory {
        fun create(month: LocalDate): BudgetSuggestionsViewModel
    }
}
