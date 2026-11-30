package com.usesecuro.feature.reports.ui

import kotlinx.coroutines.flow.collectLatest
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.usesecuro.core.common.network.Dispatcher
import com.usesecuro.core.common.network.SecuroDispatchers.Default
import com.usesecuro.feature.accounts.repositoryapi.AccountsRepository
import com.usesecuro.feature.reports.repositoryapi.AccountCollection
import com.usesecuro.feature.reports.repositoryapi.ReportChoicesRepository
import com.usesecuro.feature.reports.repositoryapi.ReportInterval
import com.usesecuro.feature.reports.repositoryapi.ReportQuery
import com.usesecuro.feature.reports.repositoryapi.ReportRange
import com.usesecuro.feature.reports.repositoryapi.ReportsError
import com.usesecuro.feature.reports.repositoryapi.ReportsRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.datetime.LocalDate
import kotlinx.datetime.toKotlinLocalDate
import javax.inject.Inject

/** What the user picked; each tab keeps its own range and interval. */
internal data class ReportSelection(
    val tab: ReportTab = ReportTab.NET_WORTH,
    val presets: Map<ReportTab, RangePreset> = ReportTab.entries.associateWith {
        RangePreset.default(
            it.type
        )
    },
    val intervals: Map<ReportTab, ReportInterval> = ReportTab.entries.associateWith { ReportInterval.MONTHLY },
    val customFrom: LocalDate? = null,
    val customTo: LocalDate? = null,
    val includeEstimate: Boolean = false,
    val compositionViews: Map<ReportTab, CompositionView> = mapOf(
        ReportTab.NET_WORTH to CompositionView.ASSETS,
        ReportTab.INCOME_EXPENSES to CompositionView.EXPENSES,
        ReportTab.CASH_FLOW to CompositionView.NET,
        ReportTab.MONEY_MAP to CompositionView.EXPENSES,
    ),
    val filter: ReportFilter = ReportFilter.All,
) {
    val preset: RangePreset get() = presets.getValue(tab)

    /** The chosen collection has nothing this tab's report can use (only wallets, outside net worth). */
    val isFilterEmpty: Boolean get() = filter.scopeFor(tab.type)?.isEmpty == true

    /** `null` while a custom range is not chosen yet, or with [isFilterEmpty]. */
    val query: ReportQuery?
        get() {
            val scope = filter.scopeFor(tab.type)
            if (scope?.isEmpty == true) return null
            val range = preset.range ?: run {
                val from = customFrom ?: return null
                val to = customTo ?: return null
                ReportRange.Custom(from, to)
            }
            // The money map uses only the totals, so it shares the monthly report (and its saved copy).
            val interval =
                if (tab == ReportTab.MONEY_MAP) ReportInterval.MONTHLY else intervals.getValue(tab)
            return ReportQuery(
                type = tab.type,
                range = range,
                interval = interval,
                includeEstimate = includeEstimate && tab == ReportTab.CASH_FLOW,
                accountIds = scope?.accountIds.orEmpty(),
                walletIds = scope?.walletIds.orEmpty(),
            )
        }
}

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
internal class ReportsViewModel @Inject constructor(
    private val repository: ReportsRepository,
    private val choices: ReportChoicesRepository,
    accountsRepository: AccountsRepository,
    @Dispatcher(Default) private val defaultDispatcher: CoroutineDispatcher,
) : ViewModel() {

    /** Injectable for tests. */
    internal var today: () -> LocalDate = { java.time.LocalDate.now().toKotlinLocalDate() }

    private val selection = MutableStateFlow(ReportSelection())
    private val refresh = MutableStateFlow(RefreshState())

    /** The saved ranges are applied: until then nothing is shown or downloaded for the defaults. */
    private val restored = MutableStateFlow(false)

    private val accounts = accountsRepository.observeAccounts()

    /** The workspace's collections, read online; `null` when they couldn't be. */
    private val collections = MutableStateFlow<List<AccountCollection>?>(emptyList())

    private val presentation = combine(
        selection,
        restored
    ) { selection, restored -> selection.query.takeIf { restored } }.distinctUntilChanged()
        .flatMapLatest { query ->
            if (query == null) {
                flowOf(null)
            } else {
                repository.observe(query).map { report ->
                    report?.let {
                        it.toPresentation(
                            labelsFor(
                                it.points.map { point -> point.label },
                                query.interval
                            ),
                            today(),
                        )
                    }
                }
            }
        }.flowOn(defaultDispatcher)

    /** The last report shown and its tab, kept while the next one downloads. */
    private var shown: Pair<ReportTab, ReportPresentation>? = null

    private val filterChoices = combine(accounts, collections) { accounts, collections ->
        FilterChoices(filterAccountsOf(accounts), collections)
    }.flowOn(defaultDispatcher)

    val uiState: StateFlow<ReportsUiState> = combine(
        selection,
        presentation,
        refresh,
        filterChoices
    ) { selection, presentation, refresh, filterChoices ->
        val query = selection.query
        val current = presentation?.takeIf { it.report.query == query }
        if (current != null) shown = selection.tab to current
        // Nothing saved for these filters yet: the tab's last report stays until the new one lands.
        val previous =
            shown?.takeIf { current == null && refresh.isLoading && it.first == selection.tab }?.second
        ReportsUiState(
            tab = selection.tab,
            preset = selection.preset,
            customFrom = selection.customFrom,
            customTo = selection.customTo,
            period = query?.range?.takeIf { selection.tab != ReportTab.CASH_FLOW }
                ?.let { periodOf(it, today()) },
            canStepForward = query?.range?.let { periodOf(it, today()).to < today() } == true,
            years = pickableYears(today()),
            interval = selection.intervals.getValue(selection.tab),
            includeEstimate = selection.includeEstimate,
            compositionView = selection.compositionViews.getValue(selection.tab),
            presentation = current ?: previous,
            isShowingPrevious = previous != null,
            isRefreshing = refresh.isRefreshing,
            error = refresh.error,
            filter = selection.filter,
            isFilterEmpty = selection.isFilterEmpty,
            filterChoices = filterChoices,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ReportsUiState())

    init {
        viewModelScope.launch {
            // The ranges, intervals and accounts picked last time, even before a restart. Accounts
            // gone since are dropped; with none on the device yet, nothing can be told.
            val known = accounts.first().map { it.id }.toSet().takeIf { it.isNotEmpty() }
            val saved = choices.choices.first()
            selection.update { state ->
                // "This month" and "Last month" follow today, not the dates saved with them.
                state.restoredFrom(saved, known).let { restored ->
                    if (restored.preset == RangePreset.THIS_MONTH || restored.preset == RangePreset.LAST_MONTH) {
                        restored.withPeriod(monthPeriod(restored.preset))
                    } else {
                        restored
                    }
                }
            }
            restored.value = true
            launch { loadCollections() }
            // Every later change is saved.
            launch {
                selection.map { it.toSaved() }.distinctUntilChanged().drop(1)
                    .collect { choices.save(it) }
            }
            // Download whenever the question changes. A newer question cancels the download still
            // running for the previous one, so it starts at once instead of waiting behind it.
            selection.map { it.query }.distinctUntilChanged().filterNotNull()
                .collectLatest { load(it) }
        }
    }

    fun selectTab(tab: ReportTab) = selection.update { it.copy(tab = tab) }

    fun selectPreset(preset: RangePreset) = selection.update { state ->
        val withDefaults =
            if (preset == RangePreset.THIS_MONTH || preset == RangePreset.LAST_MONTH) {
                state.withPeriod(monthPeriod(preset))
            } else if (preset == RangePreset.CUSTOM && state.customFrom == null) {
                // Like the web: January 1 to today.
                val now = today()
                state.copy(customFrom = LocalDate(now.year, 1, 1), customTo = now)
            } else {
                state
            }
        withDefaults.copy(presets = state.presets + (state.tab to preset))
    }

    fun selectCustomRange(from: LocalDate, to: LocalDate) = selection.update {
        it.copy(
            customFrom = minOf(from, to),
            customTo = maxOf(from, to).coerceAtMost(today()),
            presets = it.presets + (it.tab to RangePreset.CUSTOM)
        )
    }

    /** The window before or after the one shown, of the same length (Securo 0.16.6's arrows). */
    fun stepPeriod(forward: Boolean) = selection.update { state ->
        val range = state.query?.range ?: return@update state
        val next = shiftedPeriod(periodOf(range, today()), forward, today()) ?: return@update state
        state.withPeriod(next).copy(presets = state.presets + (state.tab to RangePreset.CUSTOM))
    }

    /** A year from the year picker: January to December, up to today. */
    fun selectYear(year: Int) = selection.update { state ->
        state.withPeriod(yearPeriod(year, today()))
            .copy(presets = state.presets + (state.tab to RangePreset.CUSTOM))
    }

    private fun monthPeriod(preset: RangePreset): Period =
        if (preset == RangePreset.THIS_MONTH) thisMonth(today()) else lastMonth(today())

    private fun ReportSelection.withPeriod(period: Period) =
        copy(customFrom = period.from, customTo = period.to)

    fun selectInterval(interval: ReportInterval) =
        selection.update { it.copy(intervals = it.intervals + (it.tab to interval)) }

    fun setIncludeEstimate(include: Boolean) =
        selection.update { it.copy(includeEstimate = include) }

    fun selectCompositionView(view: CompositionView) =
        selection.update { it.copy(compositionViews = it.compositionViews + (it.tab to view)) }

    /** The filter sheet's choice: [collectionId] when one was picked, else [accountIds] (empty for every account). */
    fun applyFilter(collectionId: String?, accountIds: Set<String>) {
        // Offline the list may be missing, but the collection already chosen can be kept.
        val chosen = (selection.value.filter as? ReportFilter.Collection)?.collection
        val collection = collectionId?.let { id ->
            collections.value?.firstOrNull { it.id == id } ?: chosen?.takeIf { it.id == id }
        }
        val filter = when {
            collection != null -> ReportFilter.Collection(collection)
            accountIds.isNotEmpty() -> ReportFilter.Accounts(accountIds)
            else -> ReportFilter.All
        }
        selection.update { it.copy(filter = filter) }
    }

    /** Reads the collections again (the filter sheet opened while they couldn't be read). */
    fun reloadCollections() {
        viewModelScope.launch { loadCollections() }
    }

    private suspend fun loadCollections() {
        val list = repository.collections() ?: run {
            // Offline: the ones already read stay.
            if (collections.value.isNullOrEmpty()) collections.value = null
            return
        }
        collections.value = list
        // The chosen collection follows its current members, or is gone.
        selection.update { it.copy(filter = it.filter.followingCollections(list)) }
    }

    /**
     * Refreshes from the server. Only a pull-to-refresh passes [showProgress], so the indicator
     * shows for that gesture alone; automatic refreshes (opening, changing month, retry) are quiet.
     */
    fun refresh(showProgress: Boolean = false) {
        if (!restored.value) return
        selection.value.query?.let { viewModelScope.launch { load(it, showProgress) } }
        reloadCollections()
    }

    fun dismissError() = refresh.update { it.copy(error = null) }

    private suspend fun load(query: ReportQuery, showProgress: Boolean = false) {
        refresh.value = RefreshState(isRefreshing = showProgress, isLoading = true)
        val error = repository.refresh(query)
        // A newer question may have started meanwhile; only report on the current one.
        if (selection.value.query == query) refresh.value = RefreshState(error = error)
    }

    private data class RefreshState(
        val isRefreshing: Boolean = false,
        /** A download is running (quiet or not). */
        val isLoading: Boolean = false,
        val error: ReportsError? = null,
    )
}
