package com.usesecuro.securoapp

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.usesecuro.core.datastore.ServerConfigDataSource
import com.usesecuro.core.datastore.UserPreferencesDataSource
import com.usesecuro.core.model.ServerConfig
import com.usesecuro.core.model.UserPreferences
import com.usesecuro.core.model.SessionState
import com.usesecuro.core.network.BlockedServer
import com.usesecuro.core.network.ProxyBlock
import com.usesecuro.core.network.ProxyProbe
import com.usesecuro.core.session.SessionManager
import com.usesecuro.core.syncapi.SyncRequester
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.scan
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject
import kotlin.time.Duration.Companion.seconds

@HiltViewModel
class MainActivityViewModel @Inject constructor(
    serverConfigDataSource: ServerConfigDataSource,
    private val sessionManager: SessionManager,
    private val syncRequester: SyncRequester,
    private val proxyProbe: ProxyProbe,
    private val userPreferencesDataSource: UserPreferencesDataSource,
) : ViewModel() {
    /** Theme, privacy mode and screenshot policy from Settings. */
    val preferences: StateFlow<UserPreferences?> = userPreferencesDataSource.preferences
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    /** The eye in the section top bars: the same switch as Preferences › Hide amounts. */
    fun setHideAmounts(hide: Boolean) {
        viewModelScope.launch { userPreferencesDataSource.update { it.copy(hideAmounts = hide) } }
    }

    val uiState: StateFlow<MainActivityUiState> = combine(
        serverConfigDataSource.serverConfig,
        sessionManager.state,
    ) { config, session -> (config != null) to session }
        .scan<Pair<Boolean, SessionState>, MainActivityUiState>(MainActivityUiState.Loading) { previous, (hasServer, session) ->
            nextUiState(previous, hasServer, session)
        }
        .stateIn(
            scope = viewModelScope,
            // Eagerly: the fold remembers whether the main flow was shown, which must survive
            // time in the background (restarting it would drop the screens under the lock).
            started = SharingStarted.Eagerly,
            initialValue = MainActivityUiState.Loading,
        )

    /** A proxy keeps the app from the saved server: setup covers the app, to update the headers. */
    val blockedByProxy: StateFlow<Boolean> =
        combine(serverConfigDataSource.serverConfig, ProxyBlock.blocked, ::needsNewHeaders)
            .stateIn(viewModelScope, SharingStarted.Eagerly, false)

    /** The app isn't on screen. Kept here, so a rotation doesn't count as leaving. */
    private val away = MutableStateFlow(true)

    fun onStart() {
        if (!away.value) return
        away.value = false
        // "Continue offline" lasts until the app is reopened; this sync finds out if it's still blocked.
        if (ProxyBlock.askAgain()) syncIfSignedIn()
    }

    fun onStop(changingConfigurations: Boolean) {
        away.value = !changingConfigurations
    }

    private fun syncIfSignedIn() {
        if (sessionManager.state.value == SessionState.SignedIn) syncRequester.requestSync()
    }

    init {
        // The proxy may let the app through again without new headers (its rules were fixed). While the
        // app is on screen, it checks now and then, so setup or its banner goes away by itself.
        viewModelScope.launch {
            combine(serverConfigDataSource.serverConfig, ProxyBlock.blocked, away) { saved, blocked, away ->
                saved.takeIf { !away && blocked?.config == saved }
            }.distinctUntilChanged().collectLatest { blocked ->
                if (blocked == null) return@collectLatest
                do delay(PROXY_CHECK_INTERVAL) while (!proxyProbe.reachesSecuro(blocked))
                ProxyBlock.clear()
                syncIfSignedIn()
            }
        }
        // Spec section 6, sync triggers: on start once signed in, then every 6 hours.
        viewModelScope.launch {
            sessionManager.state
                .map { it == SessionState.SignedIn }
                .distinctUntilChanged()
                .filter { it }
                .collect {
                    syncRequester.requestSync()
                    syncRequester.schedulePeriodicSync()
                }
        }
    }
}

/** How often the app checks whether a proxy still blocks it. */
private val PROXY_CHECK_INTERVAL = 10.seconds

/** Only a block of the [saved] server counts: a late answer to replaced headers names the old ones. */
internal fun needsNewHeaders(saved: ServerConfig?, blocked: BlockedServer?): Boolean =
    blocked != null && !blocked.putOff && blocked.config == saved

/** Which top-level flow the app shows. Each one gets a fresh navigation back stack. */
sealed interface MainActivityUiState {
    data object Loading : MainActivityUiState
    data object Onboarding : MainActivityUiState
    data object SignIn : MainActivityUiState

    /**
     * @property expired the session expired and "Use fingerprint" can renew it: that screen shows
     * on top of the main destinations.
     * @property shownOnce the main destinations were shown in this session, so they stay composed
     * under the expired-session screen (keeping their state). An expired session at a cold start
     * draws nothing underneath until it is renewed.
     */
    data class Main(val expired: Boolean, val shownOnce: Boolean = !expired) : MainActivityUiState
}

/** One step of the app state: [previous] followed by the latest server config and session. */
internal fun nextUiState(previous: MainActivityUiState, hasServer: Boolean, session: SessionState): MainActivityUiState = when {
    !hasServer -> MainActivityUiState.Onboarding
    session == SessionState.Loading -> MainActivityUiState.Loading
    session is SessionState.SignedOut -> MainActivityUiState.SignIn
    else -> {
        val expired = session == SessionState.Expired
        // Leaving the main flow (sign-out, onboarding) forgets it.
        val shownBefore = (previous as? MainActivityUiState.Main)?.shownOnce == true
        MainActivityUiState.Main(expired = expired, shownOnce = !expired || shownBefore)
    }
}
