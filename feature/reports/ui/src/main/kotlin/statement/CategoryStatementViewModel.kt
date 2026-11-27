package com.usesecuro.feature.reports.ui.statement

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.datetime.LocalDate
import com.usesecuro.core.common.time.MonthClock
import com.usesecuro.feature.reports.repositoryapi.CategoryStatement
import com.usesecuro.feature.reports.repositoryapi.ReportsError
import com.usesecuro.feature.reports.repositoryapi.ReportsRepository
import com.usesecuro.feature.reports.repositoryapi.StatementResult
import javax.inject.Inject

internal data class CategoryStatementUiState(
    /** The month shown (its first day). */
    val month: LocalDate,
    /** The latest month, today's. */
    val latestMonth: LocalDate,
    /** `null` while it loads or when it couldn't be read. */
    val statement: CategoryStatement? = null,
    val isLoading: Boolean = true,
    val error: ReportsError? = null,
)

/**
 * Securo 0.19's income & expense statement: the month and the one before it, so each line shows its
 * change. Read online each time; nothing is kept on the device.
 */
@HiltViewModel
internal class CategoryStatementViewModel @Inject constructor(
    private val repository: ReportsRepository,
    clock: MonthClock,
) : ViewModel() {
    private val _uiState = clock.currentMonth()
        .let { MutableStateFlow(CategoryStatementUiState(month = it, latestMonth = it)) }
    val uiState: StateFlow<CategoryStatementUiState> = _uiState.asStateFlow()
    private var loading: Job? = null

    init {
        load()
    }

    fun selectMonth(month: LocalDate) {
        if (month == _uiState.value.month) return
        _uiState.update { it.copy(month = month, statement = null) }
        load()
    }

    fun retry() = load()

    private fun load() {
        loading?.cancel()
        val month = _uiState.value.month
        _uiState.update { it.copy(isLoading = true, error = null) }
        loading = viewModelScope.launch {
            val result = repository.categoryStatement(month, MONTHS_COMPARED)
            _uiState.update { state ->
                when (result) {
                    is StatementResult.Success -> state.copy(
                        statement = result.statement,
                        isLoading = false
                    )

                    is StatementResult.Failure -> state.copy(
                        error = result.error,
                        isLoading = false
                    )
                }
            }
        }
    }
}

/** The month shown and the one before it, for the change. */
private const val MONTHS_COMPARED = 2
