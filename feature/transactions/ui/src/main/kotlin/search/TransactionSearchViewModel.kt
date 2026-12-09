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
 * A list the search screen opens on, across every month: the flags (the overdue-flags notification)
 * or what has no category yet (Home's "Needs attention", which counts them across every month too).
 */
internal enum class SearchOnly { FLAGGED, UNCATEGORIZED }

/**
 * The device's filters for [query] within this list. Like Securo's count, "no category" leaves out
 * ignored rows, transfers and rows split across categories.
 */
internal fun SearchOnly?.filters(query: String): TransactionFilters = when (this) {
    null -> TransactionFilters(query = query)
    SearchOnly.FLAGGED -> TransactionFilters(query = query, flaggedOnly = true)
    SearchOnly.UNCATEGORIZED -> TransactionFilters(query = query, categoryId = TransactionFilters.UNCATEGORIZED, hideIgnored = true)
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

    /** What the screen was opened to list across every month, if anything; the chip turns it off. */
    private val _only = MutableStateFlow<SearchOnly?>(null)
    val only: StateFlow<SearchOnly?> = _only.asStateFlow()
    private var onlyApplied = false

    private val server = MutableStateFlow<ServerSearch>(ServerSearch.Idle)
    private var serverJob: Job? = null

    /** `null` until loaded. Typing is debounced so a long history isn't filtered on every key. */
    @OptIn(FlowPreview::class)
    val results: StateFlow<SearchResults?> = combine(
        repository.observeAll(),
        _query.debounce { if (it.isBlank()) 0L else DEBOUNCE_MILLIS },
        accountsRepository.primaryCurrency,
        server,
        _only,
    ) { all, query, primary, server, only ->
        val currency = primary ?: CurrencyCode(DEFAULT_CURRENCY)
        val local = buildPresentation(all, only.filters(query), currency).days.flatMap { it.transactions }
        val found = (server as? ServerSearch.Found)?.takeIf { it.query == query.trim() }
        val within = only.filters("")
        val shownServer = if (only != null && found != null) found.within(all, within, currency) else server
        SearchResults(withServerMatches(local, all, found, currency, within), onDevice = all.size, server = shownServer)
    }
        .flowOn(defaultDispatcher)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** What the screen was opened for; once, so turning the chip off sticks across rotations. */
    fun openOnly(only: SearchOnly?) {
        if (onlyApplied) return
        onlyApplied = true
        _only.value = only
    }

    /** Gives one row a category from the list of uncategorized ones; it then leaves the list. */
    fun setCategory(transactionId: String, categoryId: String) {
        viewModelScope.launch { repository.setCategory(listOf(transactionId), categoryId) }
    }

    /** The chip's tap: every transaction again, for the search field. */
    fun clearOnly() {
        _only.value = null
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
 * app doesn't), one row per transfer, newest first. Securo searches every transaction, so its
 * matches go through [within], the list's own filters without the text (only uncategorized, only
 * flagged): a categorized row in the Uncategorized list would offer to replace its category.
 */
/**
 * Securo's answer as this list sees it: in a filtered list (only uncategorized, only flagged) its
 * count would include matches the list leaves out, so only those that belong to it are counted.
 */
internal fun ServerSearch.Found.within(all: List<Transaction>, filters: TransactionFilters, primary: CurrencyCode): ServerSearch.Found {
    val wanted = ids.toSet()
    val kept = buildPresentation(all.filter { it.id in wanted }, filters, primary).days
        .flatMap { it.transactions }
        .mapTo(HashSet()) { it.id }
    val inList = ids.filter { it in kept }
    // Securo sent only its newest matches: more of this list's may be among the rest, so the
    // footer keeps saying only the newest are shown.
    return copy(ids = inList, total = if (total > ids.size) total else inList.size)
}

internal fun withServerMatches(
    local: List<Transaction>,
    all: List<Transaction>,
    found: ServerSearch.Found?,
    primary: CurrencyCode,
    within: TransactionFilters = TransactionFilters(),
): List<Transaction> {
    if (found == null || found.ids.isEmpty()) return local
    val wanted = found.ids.toSet()
    val shownIds = local.mapTo(HashSet()) { it.id }
    val shownPairs = local.mapNotNullTo(HashSet()) { it.transfer?.pairId }
    val extra = buildPresentation(all.filter { it.id in wanted }, within, primary).days.flatMap { it.transactions }
        .filter { it.id !in shownIds && (it.transfer?.pairId == null || it.transfer?.pairId !in shownPairs) }
    if (extra.isEmpty()) return local
    return (local + extra).sortedByDescending { it.listDate }
}
