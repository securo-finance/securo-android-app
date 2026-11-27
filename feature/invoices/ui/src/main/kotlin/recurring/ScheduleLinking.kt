package com.usesecuro.feature.invoices.ui.recurring

import androidx.compose.runtime.Immutable
import com.usesecuro.feature.invoices.repositoryapi.Invoice
import com.usesecuro.feature.invoices.repositoryapi.InvoiceDirection
import com.usesecuro.feature.invoices.repositoryapi.InvoiceFilter
import com.usesecuro.feature.invoices.repositoryapi.InvoiceSchedule
import com.usesecuro.feature.invoices.repositoryapi.InvoiceSchedulesRepository
import com.usesecuro.feature.invoices.repositoryapi.InvoiceStatus
import com.usesecuro.feature.invoices.repositoryapi.InvoicesError
import com.usesecuro.feature.invoices.repositoryapi.InvoicesRepository
import com.usesecuro.feature.invoices.repositoryapi.InvoicesResult
import com.usesecuro.feature.invoices.repositoryapi.SchedulePeriod
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.datetime.LocalDate

@Immutable
internal data class LinkUiState(
    /** The sheet is open. */
    val isOpen: Boolean = false,
    val isLoading: Boolean = false,
    /** Invoices that could answer for a period: ours, not voided, not in an agreement, same currency and client. */
    val candidates: List<Invoice> = emptyList(),
    /** Periods no invoice answers for yet. */
    val periods: List<SchedulePeriod> = emptyList(),
    val invoiceId: String? = null,
    val periodStart: LocalDate? = null,
    val isLinking: Boolean = false,
    val error: InvoicesError? = null,
    val code: String? = null,
    val detail: String? = null,
)

/** Which invoices can be linked to [schedule], like Securo checks: newest first. */
internal fun linkCandidates(invoices: List<Invoice>, schedule: InvoiceSchedule): List<Invoice> = invoices.filter { invoice ->
    invoice.direction == InvoiceDirection.RECEIVABLE &&
        !invoice.isImported &&
        invoice.scheduleId == null &&
        invoice.status != InvoiceStatus.VOID &&
        invoice.currency.equals(schedule.currency, ignoreCase = true) &&
        (schedule.payeeId == null || invoice.payeeId == schedule.payeeId)
}

/**
 * "Link an invoice" on an agreement's detail: reads the invoices that could answer for a period
 * and the periods still free, then links the picked pair. [onLinked] gets Securo's answer.
 */
internal class ScheduleLinking(
    private val scheduleId: String,
    private val repository: InvoiceSchedulesRepository,
    private val invoices: InvoicesRepository,
    private val scope: CoroutineScope,
    private val onLinked: (Invoice) -> Unit,
) {
    private val _state = MutableStateFlow(LinkUiState())
    val state: StateFlow<LinkUiState> = _state.asStateFlow()

    fun open(schedule: InvoiceSchedule) {
        _state.value = LinkUiState(isOpen = true, isLoading = true)
        scope.launch {
            val periods = async { repository.periods(scheduleId) }
            val list = invoices.list(InvoiceDirection.RECEIVABLE, InvoiceFilter.ALL, year = null, offset = 0, limit = CANDIDATE_PAGE)
            val free = periods.await()
            _state.update { state ->
                when {
                    list is InvoicesResult.Failure -> state.copy(isLoading = false, error = list.error, code = list.code, detail = list.message)
                    free is InvoicesResult.Failure -> state.copy(isLoading = false, error = free.error, code = free.code, detail = free.message)
                    else -> {
                        val candidates = linkCandidates((list as InvoicesResult.Success).value.invoices, schedule)
                        val open = (free as InvoicesResult.Success).value.filterNot { it.taken }
                        state.copy(
                            isLoading = false,
                            candidates = candidates,
                            periods = open,
                            invoiceId = candidates.firstOrNull()?.id,
                            periodStart = open.firstOrNull()?.start,
                        )
                    }
                }
            }
        }
    }

    fun selectInvoice(id: String) = _state.update { it.copy(invoiceId = id, error = null) }

    fun selectPeriod(start: LocalDate) = _state.update { it.copy(periodStart = start, error = null) }

    fun close() {
        _state.value = LinkUiState()
    }

    fun link() {
        val state = _state.value
        val invoiceId = state.invoiceId ?: return
        val start = state.periodStart ?: return
        if (state.isLinking) return
        _state.update { it.copy(isLinking = true, error = null) }
        scope.launch {
            when (val result = repository.link(scheduleId, invoiceId, start)) {
                is InvoicesResult.Success -> {
                    _state.value = LinkUiState()
                    onLinked(result.value)
                }
                is InvoicesResult.Failure -> _state.update { it.copy(isLinking = false, error = result.error, code = result.code, detail = result.message) }
            }
        }
    }

    private companion object {
        /** The latest invoices looked through for ones to link. */
        const val CANDIDATE_PAGE = 200
    }
}
