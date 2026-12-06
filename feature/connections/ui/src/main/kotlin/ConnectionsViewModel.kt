package com.usesecuro.feature.connections.ui

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.usesecuro.feature.connections.repositoryapi.BankConnection
import com.usesecuro.feature.connections.repositoryapi.BankProvider
import com.usesecuro.feature.connections.repositoryapi.ConnectionsError
import com.usesecuro.feature.connections.repositoryapi.ConnectionsRepository
import com.usesecuro.feature.connections.repositoryapi.ConnectionsResult
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

@Immutable
internal data class ConnectionsUiState(
    /** `null` until the first answer. */
    val connections: List<BankConnection>? = null,
    /** Securo's providers by id, for each connection's label. */
    val providers: Map<String, BankProvider> = emptyMap(),
    val isRefreshing: Boolean = false,
    /** The list couldn't be loaded (shown instead of it when there is none yet). */
    val error: ConnectionsError? = null,
    /** The connection a sync is running for. */
    val busyId: String? = null,
    val message: ConnectionsMessage? = null,
    /** An `https` address for the Route to open in the browser, once. */
    val openUrl: String? = null,
    /** Securo's web app (its Accounts page), where banks are connected and set up. */
    val webUrl: String? = null,
)

internal sealed interface ConnectionsMessage {
    data class Synced(val name: String, val mergedCount: Int, val rateLimited: Boolean) :
        ConnectionsMessage

    data class Failed(val error: ConnectionsError, val detail: String? = null) : ConnectionsMessage

    /** No browser on the phone to open the page in. */
    data object NoBrowser : ConnectionsMessage
}

/**
 * The workspace's bank connections, read from Securo each time (online only). The app shows how
 * each one is doing and can sync it; connecting, renewing and setting a bank up happen on the web.
 */
@HiltViewModel
internal class ConnectionsViewModel @Inject constructor(
    private val repository: ConnectionsRepository,
) : ViewModel() {

    private val state = MutableStateFlow(ConnectionsUiState())
    val uiState: StateFlow<ConnectionsUiState> = state.asStateFlow()
    private var refreshJob: Job? = null

    init {
        refresh()
        viewModelScope.launch {
            val web = repository.webAccountsUrl()
            state.update { it.copy(webUrl = web) }
        }
    }

    /**
     * Loads the list (and the providers, for labels); [showProgress] for pull-to-refresh only. A
     * running load isn't started twice. Also runs when the app comes back from the browser, where a
     * bank may have just been connected or renewed.
     */
    fun refresh(showProgress: Boolean = false) {
        if (refreshJob?.isActive == true) return
        state.update { it.copy(isRefreshing = showProgress) }
        refreshJob = viewModelScope.launch {
            if (state.value.providers.isEmpty()) {
                (repository.providers() as? ConnectionsResult.Success)?.let { result ->
                    state.update { it.copy(providers = result.value.associateBy(BankProvider::name)) }
                }
            }
            when (val result = repository.connections()) {
                is ConnectionsResult.Success -> state.update {
                    it.copy(
                        connections = result.value,
                        isRefreshing = false,
                        error = null
                    )
                }

                is ConnectionsResult.Failure -> state.update {
                    if (it.connections == null) {
                        it.copy(isRefreshing = false, error = result.error)
                    } else {
                        it.copy(
                            isRefreshing = false,
                            message = ConnectionsMessage.Failed(result.error, result.message)
                        )
                    }
                }
            }
        }
    }

    /** Asks the bank for fresh data; the app's own sync then downloads what came in. */
    fun syncNow(connection: BankConnection) = busy(connection) {
        when (val result = repository.syncNow(connection.id)) {
            is ConnectionsResult.Success -> {
                val outcome = result.value
                state.update {
                    it.copy(
                        connections = it.connections?.map { other -> if (other.id == connection.id) outcome.connection else other },
                        message = ConnectionsMessage.Synced(
                            connection.name,
                            outcome.mergedCount,
                            outcome.rateLimited
                        ),
                    )
                }
            }

            is ConnectionsResult.Failure -> {
                fail(result)
                // A refused sync can turn the connection to "error" on the server.
                if (result.error == ConnectionsError.NEEDS_RECONNECT || result.error == ConnectionsError.SESSION_EXPIRED) refresh()
            }
        }
    }

    /** Renewing a bank's access is done on Securo's web app, where the bank was connected. */
    fun reconnect() = openWeb()

    fun openWeb() {
        val web = state.value.webUrl ?: return
        state.update { it.copy(openUrl = web) }
    }

    fun urlOpened(opened: Boolean) = state.update {
        it.copy(
            openUrl = null,
            message = if (opened) it.message else ConnectionsMessage.NoBrowser
        )
    }

    fun dismissMessage() = state.update { it.copy(message = null) }

    private fun busy(connection: BankConnection, block: suspend () -> Unit) {
        if (state.value.busyId != null) return
        state.update { it.copy(busyId = connection.id) }
        viewModelScope.launch {
            try {
                block()
            } finally {
                state.update { it.copy(busyId = null) }
            }
        }
    }

    private fun fail(result: ConnectionsResult.Failure) =
        state.update { it.copy(message = ConnectionsMessage.Failed(result.error, result.message)) }
}
