package com.usesecuro.feature.dashboard.ui

import com.usesecuro.core.common.time.DayClock
import com.usesecuro.core.common.time.MonthClock
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.usesecuro.core.common.network.Dispatcher
import com.usesecuro.core.common.network.SecuroDispatchers.Default
import com.usesecuro.feature.accounts.repositoryapi.AccountsRepository
import com.usesecuro.feature.budgets.repositoryapi.BudgetSummary
import com.usesecuro.feature.budgets.repositoryapi.BudgetsRepository
import com.usesecuro.feature.budgets.repositoryapi.summary
import com.usesecuro.feature.connections.repositoryapi.BankConnection
import com.usesecuro.feature.connections.repositoryapi.ConnectionsRepository
import com.usesecuro.feature.connections.repositoryapi.ConnectionsResult
import com.usesecuro.feature.dashboard.repositoryapi.DashboardError
import com.usesecuro.feature.dashboard.repositoryapi.DashboardRepository
import com.usesecuro.feature.settings.repositoryapi.SettingsRepository
import com.usesecuro.feature.transactions.repositoryapi.Transaction
import com.usesecuro.feature.transactions.repositoryapi.TransactionsRepository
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
import kotlinx.datetime.minus
import kotlinx.datetime.plus

internal data class DashboardUiState(
    val month: LocalDate,
    /** The month shown is the current one, so there is no "next". */
    val isCurrentMonth: Boolean = true,
    /** `null` until a copy of this month exists on the device. */
    val presentation: DashboardPresentation? = null,
    val isRefreshing: Boolean = false,
    /** The last refresh's failure, shown once (a snackbar, or the full error without a copy). */
    val error: DashboardError? = null,
    /**
     * Why the copy shown could not be updated: the last refresh of this month failed. Stays until
     * one succeeds, so the "Updated" line keeps saying the figures may be out of date.
     */
    val updateFailure: DashboardError? = null,
    /** The current month: the last one that can be shown. */
    val latestMonth: LocalDate = month,
    /** The month's budgets added up; `null` without budgets. */
    val budgets: BudgetSummary? = null,
    /** The month's latest transactions that already happened, newest first (from the device's copy). */
    val recent: List<Transaction> = emptyList(),
    /**
     * Overdue flags and bank connections that stopped syncing; shown only on the current month
     * (it's about now).
     */
    val attention: HomeAttention = HomeAttention(),
    /** What the open credit cards owe, from the device's copy; `null` when none owes anything. */
    val cards: HomeCards? = null,
    /** Optional cards turned off in "Personalize Home"; the others show when they have something to say. */
    val hiddenCards: Set<DashBoardItemsKeys> = emptySet(),
)

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
internal class DashboardViewModel @Inject constructor(
    private val repository: DashboardRepository,
    private val budgetsRepository: BudgetsRepository,
    transactionsRepository: TransactionsRepository,
    private val connectionsRepository: ConnectionsRepository,
    private val accountsRepository: AccountsRepository,
    private val settingsRepository: SettingsRepository,
    @Dispatcher(Default) private val defaultDispatcher: CoroutineDispatcher,
    private val dayClock: DayClock,
    private val clock: MonthClock,
) : ViewModel() {

    private fun currentMonth(): LocalDate = clock.currentMonth()

    private val month = MutableStateFlow(currentMonth())
    private val refresh = MutableStateFlow(RefreshState())
    private var refreshJob: Job? = null

    /** Names of the bank connections Securo can't sync until they're reconnected, as last read. */
    private val brokenConnections = MutableStateFlow(emptyList<String>())

    val uiState: StateFlow<DashboardUiState> = combine(
        month,
        // Mapping to the presentation happens here, once per new snapshot, off the draw path.
        month.flatMapLatest { repository.observe(it) }
            .map { it?.toPresentation(today = dayClock.today()) }.flowOn(defaultDispatcher),
        refresh,
        month.flatMapLatest { budgetsRepository.observeMonth(it) }
            .map { budgetMonth ->
                budgetMonth.month to budgetMonth.summary().takeIf { it.budgetCount > 0 }
            }
            .flowOn(defaultDispatcher),
        combine(
            month.flatMapLatest { target ->
                transactionsRepository.observeMonth(target)
                    .map { target to recentTransactions(it, today = dayClock.today()) }
            },
            transactionsRepository.observeAll().map { overdueFlagCount(it, today = dayClock.today()) },
            brokenConnections,
            combine(accountsRepository.observeAccounts(), accountsRepository.primaryCurrency) { accounts, primary ->
                homeCards(accounts, primary, today = dayClock.today())
            },
            settingsRepository.preferences.map { prefs -> hiddenHomeCards(prefs.hiddenHomeCards) },
        ) { recent, overdue, broken, cards, hidden ->
            HomeLists(recent.first, recent.second, HomeAttention(overdue, broken), cards, hidden)
        }
            .flowOn(defaultDispatcher),
    ) { month, presentation, refresh, (budgetMonth, budgets), lists ->
        DashboardUiState(
            month = month,
            isCurrentMonth = month >= currentMonth(),
            latestMonth = currentMonth(),
            presentation = presentation?.takeIf { it.month == month },
            isRefreshing = refresh.isRefreshing,
            error = refresh.error,
            updateFailure = refresh.updateFailure,
            budgets = budgets.takeIf { budgetMonth == month },
            recent = lists.recent.takeIf { lists.month == month }.orEmpty(),
            attention = lists.attention.takeIf { month >= currentMonth() } ?: HomeAttention(),
            // What's owed now: like "Needs attention", only on the current month.
            cards = lists.cards.takeIf { month >= currentMonth() },
            hiddenCards = lists.hidden,
        )
    }.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5_000),
        DashboardUiState(month = month.value)
    )

    init {
        refresh(showProgress = false)
        loadConnections()
        // A transaction added, edited or deleted reached Securo: its totals changed. Quietly, and
        // even if a refresh started before the change was sent (it would bring the old figures).
        viewModelScope.launch {
            transactionsRepository.serverChanges.collect {
                refreshJob?.cancel()
                refresh(showProgress = false)
            }
        }
    }

    fun previousMonth() = selectMonth(month.value.minus(DatePeriod(months = 1)))

    fun nextMonth() = selectMonth(month.value.plus(DatePeriod(months = 1)))

    /** Shows [target] (never past the current month): the saved copy at once, updated quietly. */
    fun selectMonth(target: LocalDate) {
        val first = LocalDate(target.year, target.month, 1)
        if (first == month.value || first > currentMonth()) return
        month.value = first
        refreshJob?.cancel()
        refresh.value = RefreshState()
        refresh(showProgress = false)
    }

    /**
     * Downloads the shown month. Only a pull shows the progress indicator; opening the screen or
     * changing month refreshes quietly behind the saved copy.
     */
    fun refresh(showProgress: Boolean = false) {
        if (refreshJob?.isActive == true) return
        val target = month.value
        // A pull asks again whether a bank connection broke (or was fixed) since Home opened, and
        // for the cards' balances (a bill paid on the web).
        if (showProgress) {
            loadConnections()
            viewModelScope.launch { accountsRepository.refresh() }
        }
        refresh.update { it.copy(isRefreshing = showProgress, error = null) }
        // The budgets card has its own figures; they update alongside, quietly.
        viewModelScope.launch { budgetsRepository.refresh(target) }
        refreshJob = viewModelScope.launch {
            val error = repository.refresh(target)
            // A month change meanwhile makes this result stale.
            if (month.value == target) refresh.value = RefreshState(error = error, updateFailure = error)
        }
    }

    /**
     * Reads the workspace's bank connections. Online only: a failure (offline, a viewer, a server
     * without connections) keeps what was last read, so a dropped request never hides a broken one.
     */
    private fun loadConnections() {
        viewModelScope.launch {
            val result = connectionsRepository.connections() as? ConnectionsResult.Success ?: return@launch
            brokenConnections.value = result.value.filter { it.status.needsReconnect }.map(BankConnection::name)
        }
    }

    fun dismissError() = refresh.update { it.copy(error = null) }

    /** "Personalize Home": shows or hides one optional [card]; Home updates as the switch moves. */
    fun setCardShown(card: DashBoardItemsKeys, shown: Boolean) {
        if (card !in DashBoardItemsKeys.optional) return
        viewModelScope.launch { settingsRepository.setHomeCardShown(card.key, shown) }
    }

    private val _view = MutableStateFlow(DashboardView.STATS)

    /** Stats or Calendar; kept while the Dashboard is (it's retained across sections). */
    val view: StateFlow<DashboardView> = _view

    fun selectView(view: DashboardView) {
        _view.value = view
    }

    /** Home's lists: [recent] belongs to [month]; [attention] and [cards] to every month. */
    private data class HomeLists(
        val month: LocalDate,
        val recent: List<Transaction>,
        val attention: HomeAttention,
        val cards: HomeCards?,
        val hidden: Set<DashBoardItemsKeys>,
    )

    private data class RefreshState(
        val isRefreshing: Boolean = false,
        val error: DashboardError? = null,
        /** Kept while a new refresh runs and after [error] is dismissed; cleared by a success. */
        val updateFailure: DashboardError? = null,
    )
}
