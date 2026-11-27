package com.usesecuro.feature.accounts.ui.list

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.usesecuro.core.common.time.MonthClock
import com.usesecuro.core.connectivity.NetworkMonitor
import com.usesecuro.feature.accounts.repositoryapi.Account
import com.usesecuro.feature.accounts.repositoryapi.AccountsError
import com.usesecuro.feature.accounts.repositoryapi.AccountsRepository
import com.usesecuro.feature.accounts.repositoryapi.AccountsResult
import com.usesecuro.feature.dashboard.repositoryapi.DashboardRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import javax.inject.Inject
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.datetime.toJavaLocalDate

internal data class AccountsUiState(
    /** The local database has not answered yet. */
    val isLoading: Boolean = true,
    val isRefreshing: Boolean = false,
    val isOnline: Boolean = true,
    /** Manual accounts first, then bank-connected ones grouped by institution, like the web page. */
    val sections: List<AccountSection> = emptyList(),
    val closed: List<AccountRow> = emptyList(),
    /** Why the last refresh failed; the cached list is still shown. */
    val refreshError: AccountsError? = null,
    /** The top card; `null` until the current month's dashboard was downloaded once. */
    val netWorth: NetWorthFigures? = null,
) {
    val isEmpty: Boolean get() = !isLoading && sections.isEmpty() && closed.isEmpty()
}

internal sealed interface AccountSection {
    val rows: List<AccountRow>

    data class Manual(override val rows: List<AccountRow>) : AccountSection

    data class Institution(val name: String?, override val rows: List<AccountRow>) : AccountSection
}

internal data class AccountRow(
    val account: Account,
    /** Days until a credit card's next due date (negative when overdue). */
    val dueInDays: Int?,
)

@HiltViewModel
internal class AccountsViewModel @Inject constructor(
    private val repository: AccountsRepository,
    networkMonitor: NetworkMonitor,
    private val dashboardRepository: DashboardRepository,
    private val clock: MonthClock,
) : ViewModel() {

    /** Injectable for tests. */
    internal var today: () -> LocalDate = LocalDate::now

    private val refreshState = MutableStateFlow(RefreshState())
    private var refreshJob: Job? = null

    val uiState: StateFlow<AccountsUiState> = combine(
        repository.observeAccounts(),
        refreshState,
        networkMonitor.isOnline,
        // Net worth as Securo computed it for this month; the sync and the Dashboard keep it current.
        dashboardRepository.observe(clock.currentMonth()),
    ) { accounts, refresh, online, dashboard ->
        val rows = accounts.map { AccountRow(it, dueInDays(it)) }
        val (closed, open) = rows.partition { it.account.isClosed }
        AccountsUiState(
            isLoading = false,
            isRefreshing = refresh.isRefreshing,
            isOnline = online,
            sections = sections(open),
            closed = closed,
            refreshError = refresh.error,
            netWorth = netWorthOf(dashboard),
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), AccountsUiState())

    init {
        // Show the cache immediately and bring it up to date in the background.
        refresh()
    }

    /**
     * Refreshes from the server. Only a pull-to-refresh passes [showProgress], so the indicator
     * shows for that gesture alone; automatic refreshes (opening, changing month, retry) are quiet.
     */
    fun refresh(showProgress: Boolean = false) {
        if (refreshJob?.isActive == true) return
        refreshState.update { it.copy(isRefreshing = showProgress, error = null) }
        // A pull also brings this month's net worth, quietly: a failure there keeps the saved figures.
        if (showProgress) viewModelScope.launch { dashboardRepository.refresh(clock.currentMonth()) }
        refreshJob = viewModelScope.launch {
            val result = repository.refresh()
            refreshState.value = RefreshState(error = (result as? AccountsResult.Failure)?.error)
        }
    }

    fun dismissRefreshError() = refreshState.update { it.copy(error = null) }

    private fun sections(open: List<AccountRow>): List<AccountSection> {
        val (manual, connected) = open.partition { it.account.isManual }
        return buildList {
            if (manual.isNotEmpty()) add(AccountSection.Manual(manual))
            connected.groupBy { it.account.institutionName }
                .toSortedMap(nullsLast(String.CASE_INSENSITIVE_ORDER))
                .forEach { (institution, rows) -> add(AccountSection.Institution(institution, rows)) }
        }
    }

    private fun dueInDays(account: Account): Int? =
        account.creditCard?.nextDueDate?.let { ChronoUnit.DAYS.between(today(), it.toJavaLocalDate()).toInt() }

    private data class RefreshState(val isRefreshing: Boolean = false, val error: AccountsError? = null)
}
