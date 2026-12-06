package com.usesecuro.feature.connections.ui

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.usesecuro.feature.connections.repositoryapi.BankConnection
import com.usesecuro.feature.connections.repositoryapi.BankProvider
import com.usesecuro.feature.connections.repositoryapi.ConnectFlow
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
    /** Securo's providers by id, for each connection's label and how it reconnects. */
    val providers: Map<String, BankProvider> = emptyMap(),
    /** The server answered that none of its providers is set up: "Connect a bank" would lead nowhere. */
    val noProviders: Boolean = false,
    val isRefreshing: Boolean = false,
    /** The list couldn't be loaded (shown instead of it when there is none yet). */
    val error: ConnectionsError? = null,
    /** The connection a sync, renewal or disconnect is running for. */
    val busyId: String? = null,
    val message: ConnectionsMessage? = null,
    /** An `https` address for the Route to open in the browser, once. */
    val openUrl: String? = null,
    /** A token connection to renew: the Route opens the connect screen for it, once. */
    val renewWithToken: BankConnection? = null,
    /** Securo's web app (its Accounts page), for what only the web can do. */
    val webUrl: String? = null,
)

internal sealed interface ConnectionsMessage {
    data class Synced(val name: String, val mergedCount: Int, val rateLimited: Boolean) :
        ConnectionsMessage

    data class Disconnected(val name: String) : ConnectionsMessage

    data class SettingsSaved(val name: String) : ConnectionsMessage

    data class Failed(val error: ConnectionsError, val detail: String? = null) : ConnectionsMessage

    /** No browser on the phone to open the page in. */
    data object NoBrowser : ConnectionsMessage

    /** A bank that wasn't on the list came in (connected in the browser or with a token). */
    data object Connected : ConnectionsMessage

    /** A connection that needed reconnecting works again. */
    data object Reconnected : ConnectionsMessage
}

/**
 * What a new load brought compared with the list on screen: the web says "Bank connected
 * successfully" (or reconnected) at that moment, so the app does too. Nothing on the first load.
 */
internal fun arrivalMessage(before: List<BankConnection>?, after: List<BankConnection>): ConnectionsMessage? {
    if (before == null) return null
    val known = before.associateBy(BankConnection::id)
    return when {
        after.any { it.id !in known } -> ConnectionsMessage.Connected
        after.any { now -> known[now.id]?.status?.needsReconnect == true && !now.status.needsReconnect } ->
            ConnectionsMessage.Reconnected
        else -> null
    }
}

/** The workspace's bank connections, read from Securo each time (online only). */
@HiltViewModel
internal class ConnectionsViewModel @Inject constructor(
    private val repository: ConnectionsRepository,
) : ViewModel() {

    private val state = MutableStateFlow(ConnectionsUiState())
    val uiState: StateFlow<ConnectionsUiState> = state.asStateFlow()
    private var refreshJob: Job? = null

    init {
        refresh()
        // A connection renamed or changed on its settings screen.
        viewModelScope.launch {
            repository.settingsSaved.collect { saved ->
                state.update {
                    it.copy(
                        connections = it.connections?.map { other -> if (other.id == saved.id) saved else other },
                        message = ConnectionsMessage.SettingsSaved(saved.name),
                    )
                }
            }
        }
        viewModelScope.launch {
            val web = repository.webAccountsUrl()
            state.update { it.copy(webUrl = web) }
        }
    }

    /**
     * Loads the list (and the providers, for labels); [showProgress] for pull-to-refresh only. A
     * running load isn't started twice. Also runs when the app comes back from the browser, where a
     * bank may have just been connected.
     */
    fun refresh(showProgress: Boolean = false) {
        if (refreshJob?.isActive == true) return
        state.update { it.copy(isRefreshing = showProgress) }
        refreshJob = viewModelScope.launch {
            if (state.value.providers.isEmpty()) {
                (repository.providers() as? ConnectionsResult.Success)?.let { result ->
                    state.update {
                        it.copy(
                            providers = result.value.associateBy(BankProvider::name),
                            noProviders = result.value.none(BankProvider::configured),
                        )
                    }
                }
            }
            when (val result = repository.connections()) {
                is ConnectionsResult.Success -> state.update {
                    it.copy(
                        connections = result.value,
                        isRefreshing = false,
                        error = null,
                        message = arrivalMessage(it.connections, result.value) ?: it.message,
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

    /**
     * Renews a connection the way its provider allows: the bank's page in the browser, a new setup
     * token in the app, or (a provider window that runs only on the web) Securo's web app.
     */
    fun reconnect(connection: BankConnection) {
        when (state.value.providers[connection.provider]?.flow) {
            ConnectFlow.TOKEN -> state.update { it.copy(renewWithToken = connection) }
            ConnectFlow.OAUTH -> busy(connection) {
                when (val result = repository.renewalUrl(connection.id)) {
                    is ConnectionsResult.Success -> state.update { it.copy(openUrl = result.value) }
                    is ConnectionsResult.Failure -> fail(result)
                }
            }

            else -> openWeb()
        }
    }

    /** Removes the connection (the user confirmed); Securo deletes its accounts and transactions. */
    fun disconnect(connection: BankConnection) = busy(connection) {
        when (val result = repository.disconnect(connection.id)) {
            is ConnectionsResult.Success -> state.update {
                it.copy(
                    connections = it.connections?.filterNot { other -> other.id == connection.id },
                    message = ConnectionsMessage.Disconnected(connection.name),
                )
            }

            is ConnectionsResult.Failure -> fail(result)
        }
    }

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

    fun renewalShown() = state.update { it.copy(renewWithToken = null) }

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
