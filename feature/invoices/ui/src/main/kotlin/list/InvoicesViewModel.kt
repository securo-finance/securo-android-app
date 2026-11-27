package com.usesecuro.feature.invoices.ui.list

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.usesecuro.feature.accounts.repositoryapi.AccountsRepository
import com.usesecuro.feature.invoices.repositoryapi.Invoice
import com.usesecuro.feature.invoices.repositoryapi.InvoiceDirection
import com.usesecuro.feature.invoices.repositoryapi.InvoiceFacets
import com.usesecuro.feature.invoices.repositoryapi.InvoiceFilter
import com.usesecuro.feature.invoices.repositoryapi.InvoicePage
import com.usesecuro.feature.invoices.repositoryapi.InvoiceSettings
import com.usesecuro.feature.invoices.repositoryapi.InvoiceSummary
import com.usesecuro.feature.invoices.repositoryapi.InvoicesError
import com.usesecuro.feature.invoices.repositoryapi.InvoicesRepository
import com.usesecuro.feature.invoices.repositoryapi.InvoicesResult
import com.usesecuro.feature.invoices.ui.InvoiceEvents
import com.usesecuro.feature.invoices.ui.Today
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

@Immutable
internal data class InvoicesUiState(
    val direction: InvoiceDirection = InvoiceDirection.RECEIVABLE,
    val filter: InvoiceFilter = InvoiceFilter.ALL,
    /** `null`: every year. */
    val year: Int? = null,
    /** Years with invoices, newest first (always with [year] in it). */
    val years: List<Int> = emptyList(),
    val counts: Map<InvoiceFilter, Int> = emptyMap(),
    val summary: InvoiceSummary? = null,
    val settings: InvoiceSettings = InvoiceSettings(),
    /** `null` until the first page arrives. */
    val invoices: List<Invoice>? = null,
    /** Where the next page starts; `null` once everything is listed. */
    val nextOffset: Int? = null,
    val isLoadingMore: Boolean = false,
    val isRefreshing: Boolean = false,
    /** Why the list couldn't be loaded (shown instead of it when there is none yet). */
    val error: InvoicesError? = null,
    /** The workspace has no invoicing: one calm message instead of errors. */
    val isNotAvailable: Boolean = false,
    /** A failure while a list is on screen, for a snackbar. */
    val message: InvoicesError? = null,
    /** For the summary, which Securo adds up across currencies. */
    val primaryCurrency: String? = null,
)

/**
 * The invoices list, read from Securo each time (online only, kept in memory): the summary, the
 * year and state filters with their counts, and the invoices a page at a time.
 */
@HiltViewModel
internal class InvoicesViewModel @Inject constructor(
    private val repository: InvoicesRepository,
    accountsRepository: AccountsRepository,
    events: InvoiceEvents,
    today: Today,
) : ViewModel() {

    private val state = MutableStateFlow(InvoicesUiState(year = today.date().year))
    private var refreshJob: Job? = null
    private var pageJob: Job? = null

    val uiState: StateFlow<InvoicesUiState> = combine(state, accountsRepository.primaryCurrency) { state, primary ->
        state.copy(primaryCurrency = primary?.value)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), state.value)

    init {
        refresh()
        viewModelScope.launch { events.changed.collect { reload() } }
        viewModelScope.launch { events.settingsChanged.collect { reload() } }
    }

    /** Loads everything again; [showProgress] for pull-to-refresh only. A running load isn't started twice. */
    fun refresh(showProgress: Boolean = false) {
        if (refreshJob?.isActive == true) return
        state.update { it.copy(isRefreshing = showProgress) }
        refreshJob = viewModelScope.launch { load() }
    }

    fun selectDirection(direction: InvoiceDirection) {
        if (direction == state.value.direction) return
        state.update { it.copy(direction = direction, invoices = null, summary = null, counts = emptyMap(), error = null) }
        reload()
    }

    fun selectFilter(filter: InvoiceFilter) {
        if (filter == state.value.filter) return
        state.update { it.copy(filter = filter, invoices = null, error = null) }
        reload()
    }

    fun selectYear(year: Int?) {
        if (year == state.value.year) return
        state.update { it.copy(year = year, invoices = null, error = null) }
        reload()
    }

    /** The next page, when there is one and none is loading. */
    fun loadMore() {
        val current = state.value
        val offset = current.nextOffset ?: return
        if (current.isLoadingMore || pageJob?.isActive == true || refreshJob?.isActive == true) return
        state.update { it.copy(isLoadingMore = true) }
        pageJob = viewModelScope.launch {
            when (val result = repository.list(current.direction, current.filter, current.year, offset)) {
                is InvoicesResult.Success -> state.update {
                    it.copy(invoices = it.invoices.orEmpty() + result.value.invoices, nextOffset = result.value.nextOffset, isLoadingMore = false)
                }
                is InvoicesResult.Failure -> state.update { it.copy(isLoadingMore = false, message = result.error) }
            }
        }
    }

    fun dismissMessage() = state.update { it.copy(message = null) }

    /** A filter changed or an invoice changed elsewhere: the running load would bring the old answer. */
    private fun reload() {
        refreshJob?.cancel()
        pageJob?.cancel()
        state.update { it.copy(isLoadingMore = false) }
        refreshJob = viewModelScope.launch { load() }
    }

    private suspend fun load() = coroutineScope {
        val query = state.value
        val settings = async { repository.settings() }
        val summary = async { repository.summary(query.direction) }
        val facets = async { repository.facets(query.direction, query.year) }
        val page = repository.list(query.direction, query.filter, query.year, offset = 0)
        show(settings.await(), summary.await(), facets.await(), page)
    }

    private fun show(
        settings: InvoicesResult<InvoiceSettings>,
        summary: InvoicesResult<InvoiceSummary>,
        facets: InvoicesResult<InvoiceFacets>,
        page: InvoicesResult<InvoicePage>,
    ) = state.update { current ->
        var next = current.copy(isRefreshing = false)
        if (settings is InvoicesResult.Success) next = next.copy(settings = settings.value)
        if (summary is InvoicesResult.Success) next = next.copy(summary = summary.value)
        if (facets is InvoicesResult.Success) {
            // The chosen year stays offered even when it has nothing yet (a new year).
            val years = (facets.value.years + listOfNotNull(current.year)).distinct().sortedDescending()
            next = next.copy(years = years, counts = facets.value.counts)
        }
        if (page is InvoicesResult.Success) {
            next = next.copy(invoices = page.value.invoices, nextOffset = page.value.nextOffset, error = null, isNotAvailable = false)
        }
        val failure = listOf(page, summary, facets).filterIsInstance<InvoicesResult.Failure>().firstOrNull()
        when {
            failure == null -> next
            failure.error == InvoicesError.NOT_AVAILABLE -> next.copy(isNotAvailable = true, invoices = null, error = null)
            // With a list on screen, say it in a snackbar instead of replacing it.
            next.invoices == null -> next.copy(error = failure.error)
            else -> next.copy(message = failure.error)
        }
    }

    private companion object {
        const val STOP_TIMEOUT_MILLIS = 5_000L
    }
}
