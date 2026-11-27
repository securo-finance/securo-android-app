package com.usesecuro.feature.invoices.ui.recurring

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.usesecuro.feature.invoices.repositoryapi.Invoice
import com.usesecuro.feature.invoices.repositoryapi.InvoiceSchedule
import com.usesecuro.feature.invoices.repositoryapi.InvoiceSchedulesRepository
import com.usesecuro.feature.invoices.repositoryapi.InvoicesError
import com.usesecuro.feature.invoices.repositoryapi.InvoicesRepository
import com.usesecuro.feature.invoices.repositoryapi.InvoicesResult
import com.usesecuro.feature.invoices.repositoryapi.ScheduleEndReason
import com.usesecuro.feature.invoices.repositoryapi.ScheduleStatus
import com.usesecuro.feature.invoices.ui.InvoiceEvents
import dagger.assisted.Assisted
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.datetime.LocalDate

/** What the detail says after an action. */
internal sealed interface ScheduleMessage {
    data object Paused : ScheduleMessage

    data object Resumed : ScheduleMessage

    data object Ended : ScheduleMessage

    /** "Generate now" made [count] invoices. */
    data class Generated(val count: Int) : ScheduleMessage

    data object Linked : ScheduleMessage

    data class Failed(val error: InvoicesError, val code: String? = null, val detail: String? = null) : ScheduleMessage
}

@Immutable
internal data class ScheduleDetailUiState(
    val schedule: InvoiceSchedule? = null,
    /** Its invoices, newest period first; `null` until read. */
    val invoices: List<Invoice>? = null,
    /** The workspace's number prefix, for the invoices' numbers. */
    val numberPrefix: String? = null,
    val isRefreshing: Boolean = false,
    val error: InvoicesError? = null,
    val isWorking: Boolean = false,
    val message: ScheduleMessage? = null,
    /** Deleted (or gone): the screen closes. */
    val isGone: Boolean = false,
)

/** What may be done to an agreement, mirroring Securo's rules; viewers only look. */
@Immutable
internal data class ScheduleActions(
    val canEdit: Boolean = false,
    val canPause: Boolean = false,
    val canResume: Boolean = false,
    val canEnd: Boolean = false,
    val canGenerate: Boolean = false,
    /** Only without invoices; one with invoices is ended instead. */
    val canDelete: Boolean = false,
    val canChangeTerms: Boolean = false,
    val canLink: Boolean = false,
)

internal fun actionsFor(schedule: InvoiceSchedule, canWrite: Boolean): ScheduleActions {
    val open = canWrite && schedule.status != ScheduleStatus.ENDED
    return ScheduleActions(
        canEdit = open,
        canPause = open && schedule.status == ScheduleStatus.ACTIVE,
        canResume = open && schedule.status == ScheduleStatus.PAUSED,
        canEnd = open,
        canGenerate = open && schedule.status == ScheduleStatus.ACTIVE,
        canDelete = canWrite && schedule.invoiceCount == 0,
        canChangeTerms = open,
        canLink = open,
    )
}

/**
 * One agreement, read from Securo each time: its prices over time and its invoices; pause,
 * resume, end, "Generate now", delete, and linking an invoice that was issued by hand ([linking]).
 */
@HiltViewModel(assistedFactory = ScheduleDetailViewModel.Factory::class)
internal class ScheduleDetailViewModel @AssistedInject constructor(
    @Assisted private val scheduleId: String,
    private val repository: InvoiceSchedulesRepository,
    private val invoices: InvoicesRepository,
    private val events: InvoiceEvents,
) : ViewModel() {

    @AssistedFactory
    interface Factory {
        fun create(scheduleId: String): ScheduleDetailViewModel
    }

    private val _uiState = MutableStateFlow(ScheduleDetailUiState())
    val uiState: StateFlow<ScheduleDetailUiState> = _uiState.asStateFlow()

    /** "Link an invoice": which invoice answers for which period. */
    val linking = ScheduleLinking(scheduleId, repository, invoices, viewModelScope) { invoice -> linked(invoice) }
    private var refreshJob: Job? = null

    init {
        refresh()
        viewModelScope.launch { events.scheduleChanged.filter { it == scheduleId }.collect { refresh(force = true) } }
        viewModelScope.launch { events.changed.collect { id -> if (_uiState.value.invoices.orEmpty().any { it.id == id }) refresh(force = true) } }
    }

    fun refresh(showProgress: Boolean = false, force: Boolean = false) {
        if (refreshJob?.isActive == true) {
            if (!force) return
            refreshJob?.cancel()
        }
        _uiState.update { it.copy(isRefreshing = showProgress) }
        refreshJob = viewModelScope.launch {
            val settings = async { invoices.settings() }
            val list = async { repository.invoices(scheduleId) }
            val result = repository.schedule(scheduleId)
            _uiState.update { state ->
                val prefix = (settings.await() as? InvoicesResult.Success)?.value?.numberPrefix ?: state.numberPrefix
                val listed = (list.await() as? InvoicesResult.Success)?.value?.sortedByDescending { it.periodStart ?: it.issueDate } ?: state.invoices
                val next = state.copy(numberPrefix = prefix, invoices = listed, isRefreshing = false)
                when (result) {
                    is InvoicesResult.Success -> next.copy(schedule = result.value, error = null)
                    is InvoicesResult.Failure -> when {
                        result.error == InvoicesError.NOT_FOUND -> next.copy(isGone = true)
                        next.schedule == null -> next.copy(error = result.error)
                        else -> next.copy(message = ScheduleMessage.Failed(result.error, result.code, result.message))
                    }
                }
            }
        }
    }

    fun pause() = act(ScheduleMessage.Paused) { repository.pause(scheduleId) }

    fun resume() = act(ScheduleMessage.Resumed) { repository.resume(scheduleId) }

    /** Ends it for good (confirmed by the screen, with why and since when: `null` is today). */
    fun end(reason: ScheduleEndReason, endedAt: LocalDate?) = act(ScheduleMessage.Ended) { repository.end(scheduleId, reason, endedAt) }

    /** Emits the next period's invoice now. */
    fun generate() = work {
        when (val result = repository.generate(scheduleId)) {
            is InvoicesResult.Success -> {
                result.value.forEach { events.notifyChanged(it.id) }
                events.notifyScheduleChanged(scheduleId)
                _uiState.update { it.copy(message = ScheduleMessage.Generated(result.value.size)) }
            }
            is InvoicesResult.Failure -> fail(result)
        }
    }

    /** Deletes an agreement without invoices (confirmed by the screen); the screen closes. */
    fun delete() = work {
        when (val result = repository.delete(scheduleId)) {
            is InvoicesResult.Success -> {
                events.notifyScheduleChanged(scheduleId)
                _uiState.update { it.copy(isGone = true) }
            }
            is InvoicesResult.Failure -> fail(result)
        }
    }

    fun dismissMessage() = _uiState.update { it.copy(message = null) }

    private fun linked(invoice: Invoice) {
        events.notifyChanged(invoice.id)
        events.notifyScheduleChanged(scheduleId)
        _uiState.update { it.copy(message = ScheduleMessage.Linked) }
    }

    private fun act(message: ScheduleMessage, call: suspend () -> InvoicesResult<InvoiceSchedule>) = work {
        when (val result = call()) {
            is InvoicesResult.Success -> {
                events.notifyScheduleChanged(scheduleId)
                _uiState.update { it.copy(schedule = result.value, message = message) }
            }
            is InvoicesResult.Failure -> fail(result)
        }
    }

    private fun work(block: suspend () -> Unit) {
        if (_uiState.value.isWorking) return
        _uiState.update { it.copy(isWorking = true) }
        viewModelScope.launch {
            try {
                block()
            } finally {
                _uiState.update { it.copy(isWorking = false) }
            }
        }
    }

    private fun fail(result: InvoicesResult.Failure) = _uiState.update { it.copy(message = ScheduleMessage.Failed(result.error, result.code, result.message)) }
}
