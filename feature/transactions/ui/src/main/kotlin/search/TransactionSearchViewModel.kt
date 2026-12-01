package com.usesecuro.feature.transactions.ui.search

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import com.usesecuro.core.common.network.Dispatcher
import com.usesecuro.core.common.network.SecuroDispatchers.Default
import com.usesecuro.core.files.DocumentFiles
import com.usesecuro.core.model.CurrencyCode
import com.usesecuro.core.ui.category.CategoryOption
import com.usesecuro.feature.accounts.repositoryapi.AccountsRepository
import com.usesecuro.feature.categories.repositoryapi.CategoriesRepository
import com.usesecuro.feature.groups.repositoryapi.GroupsRepository
import com.usesecuro.feature.transactions.repositoryapi.Transaction
import com.usesecuro.feature.transactions.repositoryapi.TransactionsError
import com.usesecuro.feature.transactions.repositoryapi.TransactionsRepository
import com.usesecuro.feature.transactions.repositoryapi.TransactionsResult
import com.usesecuro.feature.transactions.ui.TransactionFilters
import com.usesecuro.feature.transactions.ui.TransactionSelection
import com.usesecuro.feature.transactions.ui.bulkCategoryOptions
import com.usesecuro.feature.transactions.ui.bulkSplitGroups
import com.usesecuro.feature.transactions.ui.buildPresentation
import com.usesecuro.feature.transactions.ui.editor.SplitGroupOption
import javax.inject.Inject
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** Searching Securo beyond the device, for the query in [query]. */
@Immutable
internal sealed interface ServerSearch {
    data object Idle : ServerSearch

    data class Searching(val query: String) : ServerSearch

    /** Securo's newest matches ([ids], now on the device) out of [total]. */
    data class Found(val query: String, val ids: List<String>, val total: Int) : ServerSearch

    data class Failed(val query: String, val error: TransactionsError, val detail: String? = null) : ServerSearch
}

/**
 * Matching transactions, newest first; [onDevice] counts everything that could match, and
 * [server] is the search on Securo for the same text.
 */
@Immutable
internal data class SearchResults(
    val transactions: List<Transaction>,
    val onDevice: Int,
    val server: ServerSearch = ServerSearch.Idle,
)

/**
 * Searches every transaction on the device, on the device (same matching as the month list), and
 * on request Securo too: its matches are stored on the device by the repository and listed with
 * the device's, whether or not the device's matching finds them.
 */
@HiltViewModel
internal class TransactionSearchViewModel @Inject constructor(
    private val repository: TransactionsRepository,
    accountsRepository: AccountsRepository,
    categoriesRepository: CategoriesRepository,
    groupsRepository: GroupsRepository,
    documentFiles: DocumentFiles,
    @Dispatcher(Default) defaultDispatcher: CoroutineDispatcher,
) : ViewModel() {
    /** Multi-select and the bulk actions, as on the month list. */
    val selection = TransactionSelection(repository, viewModelScope, documentFiles, accountsRepository)

    val categoryOptions: StateFlow<List<CategoryOption>> = categoriesRepository.bulkCategoryOptions()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** The groups "Add to group" can split with. */
    val groupOptions: StateFlow<List<SplitGroupOption>> = groupsRepository.observeGroups().map { it.bulkSplitGroups() }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val _query = MutableStateFlow("")
    val query: StateFlow<String> = _query.asStateFlow()

    /** Only flagged transactions (opened from the overdue-flags notification); the chip turns it off. */
    private val _flaggedOnly = MutableStateFlow(false)
    val flaggedOnly: StateFlow<Boolean> = _flaggedOnly.asStateFlow()
    private var flaggedApplied = false

    private val server = MutableStateFlow<ServerSearch>(ServerSearch.Idle)
    private var serverJob: Job? = null

    /** `null` until loaded. Typing is debounced so a long history isn't filtered on every key. */
    @OptIn(FlowPreview::class)
    val results: StateFlow<SearchResults?> = combine(
        repository.observeAll(),
        _query.debounce { if (it.isBlank()) 0L else DEBOUNCE_MILLIS },
        accountsRepository.primaryCurrency,
        server,
        _flaggedOnly,
    ) { all, query, primary, server, flaggedOnly ->
        val currency = primary ?: CurrencyCode(DEFAULT_CURRENCY)
        val local = buildPresentation(all, TransactionFilters(query = query, flaggedOnly = flaggedOnly), currency).days.flatMap { it.transactions }
        val found = (server as? ServerSearch.Found)?.takeIf { it.query == query.trim() }
        SearchResults(withServerMatches(local, all, found, currency), onDevice = all.size, server = server)
    }
        .flowOn(defaultDispatcher)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** What the screen was opened for; once, so turning the chip off sticks across rotations. */
    fun openFlaggedOnly(flaggedOnly: Boolean) {
        if (flaggedApplied) return
        flaggedApplied = true
        _flaggedOnly.value = flaggedOnly
    }

    fun setFlaggedOnly(flaggedOnly: Boolean) {
        _flaggedOnly.value = flaggedOnly
    }

    fun onQueryChange(query: String) {
        _query.value = query
        // Securo's answer was for another text.
        if (server.value.query != query.trim()) {
            serverJob?.cancel()
            server.value = ServerSearch.Idle
        }
    }

    /** Searches Securo for the current text; offline, the footer says it needs a connection. */
    fun searchServer() {
        val text = _query.value.trim()
        if (text.isEmpty() || server.value is ServerSearch.Searching) return
        server.value = ServerSearch.Searching(text)
        serverJob = viewModelScope.launch {
            server.value = when (val result = repository.searchServer(text)) {
                is TransactionsResult.Success -> ServerSearch.Found(text, result.value.ids, result.value.total)
                is TransactionsResult.Failure -> ServerSearch.Failed(text, result.error, result.message)
            }
        }
    }

    fun discardLocalChanges(id: String) {
        viewModelScope.launch { repository.discardLocalChanges(id) }
    }

    private companion object {
        const val DEBOUNCE_MILLIS = 150L
        const val DEFAULT_CURRENCY = "USD"
    }
}

private val ServerSearch.query: String?
    get() = when (this) {
        ServerSearch.Idle -> null
        is ServerSearch.Searching -> query
        is ServerSearch.Found -> query
        is ServerSearch.Failed -> query
    }

/**
 * [local] plus Securo's matches the device's matching left out (Securo also looks at fields the
 * app doesn't), one row per transfer, newest first.
 */
internal fun withServerMatches(local: List<Transaction>, all: List<Transaction>, found: ServerSearch.Found?, primary: CurrencyCode): List<Transaction> {
    if (found == null || found.ids.isEmpty()) return local
    val wanted = found.ids.toSet()
    val shownIds = local.mapTo(HashSet()) { it.id }
    val shownPairs = local.mapNotNullTo(HashSet()) { it.transfer?.pairId }
    val extra = buildPresentation(all.filter { it.id in wanted }, TransactionFilters(), primary).days.flatMap { it.transactions }
        .filter { it.id !in shownIds && (it.transfer?.pairId == null || it.transfer?.pairId !in shownPairs) }
    if (extra.isEmpty()) return local
    return (local + extra).sortedByDescending { it.listDate }
}
