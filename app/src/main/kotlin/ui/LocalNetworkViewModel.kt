package com.usesecuro.securoapp.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.usesecuro.core.connectivity.LocalNetworkAccess
import com.usesecuro.core.connectivity.NetworkMonitor
import com.usesecuro.core.datastore.ServerConfigDataSource
import com.usesecuro.core.model.SessionState
import com.usesecuro.core.network.ServerReachability
import com.usesecuro.core.session.SessionManager
import com.usesecuro.core.syncapi.SyncRequester
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import javax.inject.Inject

/**
 * Whether Android keeps the app from the configured server because it is on the local network. The
 * same server can be reachable on mobile data and blocked at home, so this follows the network.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class LocalNetworkViewModel @Inject constructor(
    serverConfigDataSource: ServerConfigDataSource,
    networkMonitor: NetworkMonitor,
    private val localNetworkAccess: LocalNetworkAccess,
    private val syncRequester: SyncRequester,
    private val sessionManager: SessionManager,
) : ViewModel() {
    private val rechecks = MutableStateFlow(0)

    val isBlocked: StateFlow<Boolean> = combine(
        serverConfigDataSource.serverConfig,
        networkMonitor.status,
        // Another Wi-Fi network can look the same to the monitor; a request with no answer looks again.
        ServerReachability.isUnreachable,
        rechecks,
    ) { server, _, _, _ -> server?.baseUrl }
        .mapLatest { url -> url != null && localNetworkAccess.isBlocked(url) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), false)

    /** The permission was allowed: the notice leaves and, signed in, what waited for the server syncs. */
    fun onAllowed() {
        rechecks.update { it + 1 }
        // Signed out, a pass could only fail, and the first one after signing in would queue behind it.
        if (sessionManager.state.value == SessionState.SignedIn) syncRequester.requestSync()
    }

    private companion object {
        const val STOP_TIMEOUT_MILLIS = 5_000L
    }
}
