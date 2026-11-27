package com.usesecuro.feature.invoices.ui.recurring

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.usesecuro.feature.invoices.repositoryapi.InvoiceSchedule
import com.usesecuro.feature.invoices.repositoryapi.InvoiceSchedulesRepository
import com.usesecuro.feature.invoices.repositoryapi.InvoicesError
import com.usesecuro.feature.invoices.repositoryapi.InvoicesResult
import com.usesecuro.feature.invoices.repositoryapi.ScheduleStatus
import com.usesecuro.feature.invoices.repositoryapi.ScheduleSummary
import com.usesecuro.feature.invoices.ui.InvoiceEvents
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

@Immutable
internal data class SchedulesUiState(
    /** `null`: every agreement. */
    val status: ScheduleStatus? = ScheduleStatus.ACTIVE,
    val summary: ScheduleSummary? = null,
    /** `null` until the first answer. */
    val schedules: List<InvoiceSchedule>? = null,
    val isRefreshing: Boolean = false,
    /** Why nothing could be shown. */
    val error: InvoicesError? = null,
    /** A refresh failed with something on screen. */
    val message: InvoicesError? = null,
) {
    /** The module is off, or the server has no recurring invoices. */
    val isNotAvailable: Boolean get() = error == InvoicesError.NOT_AVAILABLE
}

/** The recurring agreements, read from Securo each time, with its totals and a status filter. */
@HiltViewModel
internal class SchedulesViewModel @Inject constructor(
    private val repository: InvoiceSchedulesRepository,
    events: InvoiceEvents,
) : ViewModel() {

    private val _uiState = MutableStateFlow(SchedulesUiState())
    val uiState: StateFlow<SchedulesUiState> = _uiState.asStateFlow()
    private var job: Job? = null

    init {
        refresh()
        viewModelScope.launch { events.scheduleChanged.collect { refresh(force = true) } }
    }

    /** Reads the totals and the list again; [showProgress] for pull-to-refresh. */
    fun refresh(showProgress: Boolean = false, force: Boolean = false) {
        if (job?.isActive == true) {
            if (!force) return
            job?.cancel()
        }
        _uiState.update { it.copy(isRefreshing = showProgress) }
        val status = _uiState.value.status
        job = viewModelScope.launch {
            val summary = async { repository.summary() }
            val list = repository.list(status)
            _uiState.update { state ->
                val withSummary = (summary.await() as? InvoicesResult.Success)?.let { state.copy(summary = it.value) } ?: state
                when (list) {
                    is InvoicesResult.Success -> withSummary.copy(schedules = list.value.sortedWith(ScheduleOrder), isRefreshing = false, error = null)
                    is InvoicesResult.Failure -> if (withSummary.schedules == null || list.error == InvoicesError.NOT_AVAILABLE) {
                        withSummary.copy(error = list.error, isRefreshing = false)
                    } else {
                        withSummary.copy(message = list.error, isRefreshing = false)
                    }
                }
            }
        }
    }

    fun selectStatus(status: ScheduleStatus?) {
        if (status == _uiState.value.status) return
        _uiState.update { it.copy(status = status, schedules = null, error = null) }
        refresh(force = true)
    }

    fun dismissMessage() = _uiState.update { it.copy(message = null) }

    private companion object {
        /** Running ones first, then by name. */
        val ScheduleOrder: Comparator<InvoiceSchedule> = compareBy<InvoiceSchedule> { it.status.ordinal }.thenBy { it.name.lowercase() }
    }
}
