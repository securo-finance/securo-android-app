package com.usesecuro.feature.accounts.ui.list

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.usesecuro.core.common.time.MonthClock
import com.usesecuro.core.connectivity.NetworkMonitor
import com.usesecuro.feature.accounts.repositoryapi.Account
import com.usesecuro.feature.accounts.repositoryapi.AccountsError
import com.usesecuro.feature.accounts.repositoryapi.AccountsRepository
import com.usesecuro.feature.accounts.repositoryapi.AccountsResult
import com.usesecuro.feature.connections.repositoryapi.BankConnection
import com.usesecuro.feature.connections.repositoryapi.BankProvider
import com.usesecuro.feature.connections.repositoryapi.ConnectionsRepository
import com.usesecuro.feature.connections.repositoryapi.ConnectionsResult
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
    /**
     * The server has a bank provider ready, so "Connect a bank" leads somewhere. Without one (or
     * offline) the button stays out: setting providers up is the server's business, done on the
     * web, and the app has nothing useful to say about it.
     */
    val canConnectBank: Boolean = false,
) {
    val isEmpty: Boolean get() = !isLoading && sections.isEmpty() && closed.isEmpty()
}

internal sealed interface AccountSection {
    val rows: List<AccountRow>

    data class Manual(override val rows: List<AccountRow>) : AccountSection

    data class Institution(
        val name: String?,
        override val rows: List<AccountRow>,
        /** How its bank connections are doing; `null` until Securo answered (or offline). */
        val health: ConnectionHealth? = null,
    ) : AccountSection
}

/** A bank section's sync state, as Securo's connections list says, shown under its heading. */
internal sealed interface ConnectionHealth {
    /** A connection stopped syncing (error or expired): the bank wants the person back. */
    data object NeedsReconnect : ConnectionHealth

    /** Every connection is fine; [lastSyncAt] is the oldest last sync (epoch millis), `null` before the first. */
    data class Synced(val lastSyncAt: Long?) : ConnectionHealth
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
    private val connectionsRepository: ConnectionsRepository,
    private val clock: MonthClock,
) : ViewModel() {

    /** Injectable for tests. */
    internal var today: () -> LocalDate = LocalDate::now

    private val refreshState = MutableStateFlow(RefreshState())
    private var refreshJob: Job? = null
    private val connectionInfo = MutableStateFlow(ConnectionInfo())

    val uiState: StateFlow<AccountsUiState> = combine(
        repository.observeAccounts(),
        refreshState,
        networkMonitor.isOnline,
        // Net worth as Securo computed it for this month; the sync and the Dashboard keep it current.
        dashboardRepository.observe(clock.currentMonth()),
        connectionInfo,
    ) { accounts, refresh, online, dashboard, connections ->
        val rows = accounts.map { AccountRow(it, dueInDays(it)) }
        val (closed, open) = rows.partition { it.account.isClosed }
        AccountsUiState(
            isLoading = false,
            isRefreshing = refresh.isRefreshing,
            isOnline = online,
            sections = sections(open, connections.byId),
            closed = closed,
            refreshError = refresh.error,
            netWorth = netWorthOf(dashboard),
            canConnectBank = connections.canConnect,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), AccountsUiState())

    init {
        // Show the cache immediately and bring it up to date in the background.
        refresh()
        viewModelScope.launch {
            val providers = connectionsRepository.providers() as? ConnectionsResult.Success
            connectionInfo.update { it.copy(canConnect = providers?.value?.any(BankProvider::configured) == true) }
        }
        refreshConnections()
    }

    /** Reads the connections' state; a failed read keeps what was last known. */
    private fun refreshConnections() {
        viewModelScope.launch {
            val connections = connectionsRepository.connections() as? ConnectionsResult.Success ?: return@launch
            connectionInfo.update { info -> info.copy(byId = connections.value.associateBy(BankConnection::id)) }
        }
    }

    /**
     * Refreshes from the server. Only a pull-to-refresh passes [showProgress], so the indicator
     * shows for that gesture alone; automatic refreshes (opening, changing month, retry) are quiet.
     */
    fun refresh(showProgress: Boolean = false) {
        if (refreshJob?.isActive == true) return
        refreshState.update { it.copy(isRefreshing = showProgress, error = null) }
        // A pull also brings this month's net worth, quietly: a failure there keeps the saved figures.
        if (showProgress) {
            viewModelScope.launch { dashboardRepository.refresh(clock.currentMonth()) }
            refreshConnections()
        }
        refreshJob = viewModelScope.launch {
            val result = repository.refresh()
            refreshState.value = RefreshState(error = (result as? AccountsResult.Failure)?.error)
        }
    }

    fun dismissRefreshError() = refreshState.update { it.copy(error = null) }

    private fun sections(open: List<AccountRow>, connections: Map<String, BankConnection>?): List<AccountSection> {
        val (manual, connected) = open.partition { it.account.isManual }
        return buildList {
            if (manual.isNotEmpty()) add(AccountSection.Manual(manual))
            connected.groupBy { it.account.institutionName }
                .toSortedMap(nullsLast(String.CASE_INSENSITIVE_ORDER))
                .forEach { (institution, rows) ->
                    add(AccountSection.Institution(institution, rows, connections?.let { healthOf(rows, it) }))
                }
        }
    }

    private fun dueInDays(account: Account): Int? =
        account.creditCard?.nextDueDate?.let { ChronoUnit.DAYS.between(today(), it.toJavaLocalDate()).toInt() }

    private data class ConnectionInfo(
        val canConnect: Boolean = false,
        /** The workspace's connections by id; `null` until Securo answered once. */
        val byId: Map<String, BankConnection>? = null,
    )

    private data class RefreshState(val isRefreshing: Boolean = false, val error: AccountsError? = null)
}

/**
 * The health of the connections behind [rows]: any one that stopped syncing wins, since a broken
 * sync silently freezes balances; otherwise the oldest last sync, the figure that bounds how
 * fresh the section is. `null` when none of them is in the list (removed elsewhere).
 */
internal fun healthOf(rows: List<AccountRow>, connections: Map<String, BankConnection>): ConnectionHealth? {
    val mine = rows.mapNotNull { row -> row.account.connectionId?.let(connections::get) }.distinctBy(BankConnection::id)
    return when {
        mine.isEmpty() -> null
        mine.any { it.status.needsReconnect } -> ConnectionHealth.NeedsReconnect
        mine.any { it.lastSyncAt == null } -> ConnectionHealth.Synced(null)
        else -> ConnectionHealth.Synced(mine.mapNotNull(BankConnection::lastSyncAt).minOrNull())
    }
}
