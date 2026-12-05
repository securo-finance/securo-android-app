package com.usesecuro.feature.budgets.ui

import com.usesecuro.core.common.money.parseDecimal
import com.usesecuro.core.common.time.DayClock
import com.usesecuro.core.common.time.MonthClock
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.usesecuro.core.common.network.Dispatcher
import com.usesecuro.core.common.network.SecuroDispatchers.Default
import com.usesecuro.feature.budgets.repositoryapi.BudgetsError
import com.usesecuro.feature.budgets.repositoryapi.BudgetsRepository
import com.usesecuro.feature.budgets.repositoryapi.BudgetsResult
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.datetime.DatePeriod
import kotlinx.datetime.LocalDate
import kotlinx.datetime.plus

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
internal class BudgetsViewModel @Inject constructor(
    private val repository: BudgetsRepository,
    @Dispatcher(Default) private val defaultDispatcher: CoroutineDispatcher,
    private val clock: MonthClock,
    private val dayClock: DayClock,
) : ViewModel() {

    private fun currentMonth(): LocalDate = clock.currentMonth()

    private val month = MutableStateFlow(currentMonth())
    private val refresh = MutableStateFlow(RefreshState())
    private var refreshJob: Job? = null

    val uiState: StateFlow<BudgetsUiState> = combine(
        month,
        month.flatMapLatest { repository.observeMonth(it) }.map { it.toPresentation() to it.month }
            .flowOn(defaultDispatcher),
        refresh,
    ) { month, (presentation, presentedMonth), refresh ->
        BudgetsUiState(
            month = month,
            isCurrentMonth = month == currentMonth(),
            currentMonth = currentMonth(),
            lastMonth = lastPlannableMonth(),
            presentation = presentation.takeIf { presentedMonth == month },
            isRefreshing = refresh.isRefreshing,
            error = refresh.error,
            copied = refresh.copied,
            pace = dayClock.today().takeIf { it.year == month.year && it.month == month.month }
                ?.let(MonthPace::of),
        )
    }.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5_000),
        BudgetsUiState(month = month.value)
    )

    init {
        refresh()
    }

    /** Opens [target]'s month; months after [lastPlannableMonth] are ignored. */
    fun selectMonth(target: LocalDate) {
        val first = LocalDate(target.year, target.month, 1)
        if (first <= lastPlannableMonth()) changeMonth(first)
    }

    /**
     * Refreshes from the server. Only a pull-to-refresh passes [showProgress], so the indicator
     * shows for that gesture alone; automatic refreshes (opening, changing month, retry) are quiet.
     */
    fun refresh(showProgress: Boolean = false) {
        if (refreshJob?.isActive == true) return
        val target = month.value
        refresh.update { it.copy(isRefreshing = showProgress, isLoading = true, error = null) }
        refreshJob = viewModelScope.launch {
            val result = repository.refresh(target)
            refresh.value = RefreshState(error = (result as? BudgetsResult.Failure)?.error)
        }
    }

    fun discardLocalChanges(budgetId: String) {
        viewModelScope.launch { repository.discardLocalChanges(budgetId) }
    }

    fun dismissError() = refresh.update { it.copy(error = null) }

    private fun changeMonth(target: LocalDate) {
        if (target == month.value) return
        month.value = target
        // The previous month's download no longer matters.
        refreshJob?.cancel()
        refresh.value = RefreshState()
        refresh()
    }

    private fun lastPlannableMonth() = currentMonth().plus(DatePeriod(months = PLANNING_MONTHS))

    /** Copies the month's budgets into the next one (Securo 0.17), online; [adjustment] is a percentage as typed. */
    fun copyToNextMonth(adjustment: String, overwrite: Boolean) =
        copy(from = month.value, to = month.value.plus(DatePeriod(months = 1)), adjustment, overwrite)

    /** Copies an earlier month's budgets into the shown one (Securo 0.21), online. */
    fun copyFromMonth(source: LocalDate, adjustment: String, overwrite: Boolean) =
        copy(from = source, to = month.value, adjustment, overwrite)

    private fun copy(from: LocalDate, to: LocalDate, adjustment: String, overwrite: Boolean) {
        val percent = parseDecimal(adjustment.ifBlank { "0" }) ?: return
        viewModelScope.launch {
            val result = repository.copyMonth(from, to, percent, overwrite)
            refresh.update { state ->
                when (result) {
                    is BudgetsResult.Success -> state.copy(copied = result.value)
                    is BudgetsResult.Failure -> state.copy(error = result.error)
                }
            }
        }
    }

    fun dismissCopied() = refresh.update { it.copy(copied = null) }

    private data class RefreshState(
        /** Budgets copied into the next month, for the snackbar. */
        val copied: Int? = null,
        val isRefreshing: Boolean = false,
        /** Any refresh in flight, shown or not. */
        val isLoading: Boolean = false,
        val error: BudgetsError? = null,
    )

    private companion object {
        const val PLANNING_MONTHS = 12
    }
}
