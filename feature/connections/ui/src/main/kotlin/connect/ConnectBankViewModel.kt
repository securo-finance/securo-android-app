package com.usesecuro.feature.connections.ui.connect

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.usesecuro.core.common.text.normalizedForSearch
import com.usesecuro.feature.connections.repositoryapi.BankProvider
import com.usesecuro.feature.connections.repositoryapi.ConnectFlow
import com.usesecuro.feature.connections.repositoryapi.ConnectionsError
import com.usesecuro.feature.connections.repositoryapi.ConnectionsRepository
import com.usesecuro.feature.connections.repositoryapi.ConnectionsResult
import com.usesecuro.feature.connections.repositoryapi.Institution
import dagger.assisted.Assisted
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Where the connect flow is. */
internal sealed interface ConnectStep {
    data object ChooseProvider : ConnectStep

    /** Paste a setup token; with [reconnectId], it renews that connection. */
    data class Token(val provider: BankProvider, val reconnectId: String? = null) : ConnectStep

    data class Country(val provider: BankProvider) : ConnectStep

    data class Bank(val provider: BankProvider, val country: String) : ConnectStep

    /** The provider's window runs only inside Securo's web app. */
    data class WebOnly(val provider: BankProvider) : ConnectStep

    /** The bank's page was opened in the browser; Securo's web app finishes there. */
    data class InBrowser(val provider: BankProvider, val bank: String) : ConnectStep
}

@Immutable
internal data class ConnectBankUiState(
    val step: ConnectStep = ConnectStep.ChooseProvider,
    /** Providers this server has set up; `null` until read. */
    val providers: List<BankProvider>? = null,
    val loadError: ConnectionsError? = null,
    val countries: List<String>? = null,
    /** The chosen country's banks; `null` while loading. */
    val banks: List<Institution>? = null,
    val bankSearch: String = "",
    val isLoadingBanks: Boolean = false,
    val token: String = "",
    val syncAssets: Boolean = true,
    /** A connect request is running (token sent, or the bank's address asked for). */
    val isWorking: Boolean = false,
    val failure: ConnectionsError? = null,
    val failureDetail: String? = null,
    /** The token connection is made: the Route goes back to the list. */
    val connected: Boolean = false,
    /** An `https` address for the Route to open in the browser, once. */
    val openUrl: String? = null,
    val noBrowser: Boolean = false,
    val webUrl: String? = null,
) {
    /** The chosen country's banks matching the search (name, ignoring case and accents). */
    val shownBanks: List<Institution>?
        get() {
            val query = bankSearch.trim().normalizedForSearch()
            return if (query.isEmpty()) banks else banks?.filter { it.displayName.normalizedForSearch().contains(query) }
        }
}

/**
 * Connects a bank where a phone can do it safely: a setup token pasted in the app (SimpleFIN), or
 * the bank's own consent page in the browser (Enable Banking), which returns to Securo's web app.
 * Bank credentials never pass through the app.
 */
@HiltViewModel(assistedFactory = ConnectBankViewModel.Factory::class)
internal class ConnectBankViewModel @AssistedInject constructor(
    @Assisted("provider") private val presetProvider: String?,
    @Assisted("reconnectId") private val reconnectId: String?,
    private val repository: ConnectionsRepository,
) : ViewModel() {

    @AssistedFactory
    interface Factory {
        fun create(@Assisted("provider") provider: String?, @Assisted("reconnectId") reconnectId: String?): ConnectBankViewModel
    }

    private val state = MutableStateFlow(ConnectBankUiState())
    val uiState: StateFlow<ConnectBankUiState> = state.asStateFlow()
    private var banksJob: Job? = null

    init {
        loadProviders()
        viewModelScope.launch {
            val web = repository.webAccountsUrl()
            state.update { it.copy(webUrl = web) }
        }
    }

    fun loadProviders() {
        state.update { it.copy(loadError = null) }
        viewModelScope.launch {
            when (val result = repository.providers()) {
                is ConnectionsResult.Failure -> state.update { it.copy(loadError = result.error) }
                is ConnectionsResult.Success -> {
                    val configured = result.value.filter { it.configured }
                    state.update { it.copy(providers = configured) }
                    configured.firstOrNull { it.name == presetProvider }?.let { choose(it) }
                }
            }
        }
    }

    fun choose(provider: BankProvider) {
        val step = when (provider.flow) {
            ConnectFlow.TOKEN -> ConnectStep.Token(provider, reconnectId)
            ConnectFlow.OAUTH -> ConnectStep.Country(provider)
            ConnectFlow.WIDGET, ConnectFlow.UNKNOWN -> ConnectStep.WebOnly(provider)
        }
        state.update { it.copy(step = step, failure = null, failureDetail = null) }
        if (step is ConnectStep.Country) loadCountries(provider)
    }

    private fun loadCountries(provider: BankProvider) {
        state.update { it.copy(countries = null, isLoadingBanks = true) }
        banksJob?.cancel()
        banksJob = viewModelScope.launch {
            when (val result = repository.institutions(provider.name, country = null)) {
                is ConnectionsResult.Success -> state.update { it.copy(countries = result.value.countries, isLoadingBanks = false) }
                is ConnectionsResult.Failure -> state.update { it.copy(isLoadingBanks = false, failure = result.error, failureDetail = result.message) }
            }
        }
    }

    fun chooseCountry(country: String) {
        val provider = (state.value.step as? ConnectStep.Country)?.provider ?: return
        state.update { it.copy(step = ConnectStep.Bank(provider, country), banks = null, bankSearch = "", isLoadingBanks = true, failure = null) }
        banksJob?.cancel()
        banksJob = viewModelScope.launch {
            when (val result = repository.institutions(provider.name, country)) {
                is ConnectionsResult.Success -> state.update { it.copy(banks = result.value.institutions, isLoadingBanks = false) }
                is ConnectionsResult.Failure -> state.update { it.copy(isLoadingBanks = false, failure = result.error, failureDetail = result.message) }
            }
        }
    }

    fun retryBanks() {
        when (val step = state.value.step) {
            is ConnectStep.Country -> loadCountries(step.provider)
            is ConnectStep.Bank -> {
                state.update { it.copy(step = ConnectStep.Country(step.provider)) }
                chooseCountry(step.country)
            }
            else -> Unit
        }
    }

    fun searchBanks(text: String) = state.update { it.copy(bankSearch = text) }

    /** Asks Securo for the bank's consent page and hands it to the browser. */
    fun chooseBank(bank: Institution) {
        val step = state.value.step as? ConnectStep.Bank ?: return
        if (state.value.isWorking) return
        state.update { it.copy(isWorking = true, failure = null, failureDetail = null) }
        viewModelScope.launch {
            val syncAssets = state.value.syncAssets.takeIf { step.provider.supportsAssetSync }
            when (val result = repository.consentUrl(step.provider.name, step.country, bank, syncAssets)) {
                is ConnectionsResult.Success -> state.update {
                    it.copy(isWorking = false, openUrl = result.value, step = ConnectStep.InBrowser(step.provider, bank.displayName))
                }
                is ConnectionsResult.Failure -> state.update { it.copy(isWorking = false, failure = result.error, failureDetail = result.message) }
            }
        }
    }

    fun setToken(text: String) = state.update { it.copy(token = text, failure = null, failureDetail = null) }

    fun setSyncAssets(on: Boolean) = state.update { it.copy(syncAssets = on) }

    /** Sends the pasted token once; it is kept only in this screen's memory until then. */
    fun connectWithToken() {
        val step = state.value.step as? ConnectStep.Token ?: return
        val current = state.value
        if (current.isWorking || current.token.isBlank()) return
        state.update { it.copy(isWorking = true, failure = null, failureDetail = null) }
        viewModelScope.launch {
            val syncAssets = current.syncAssets.takeIf { step.provider.supportsAssetSync && step.reconnectId == null }
            when (val result = repository.connectWithToken(step.provider.name, current.token, syncAssets, step.reconnectId)) {
                is ConnectionsResult.Success -> state.update { it.copy(isWorking = false, token = "", connected = true) }
                is ConnectionsResult.Failure -> state.update { it.copy(isWorking = false, failure = result.error, failureDetail = result.message) }
            }
        }
    }

    fun openWeb() {
        val web = state.value.webUrl ?: return
        state.update { it.copy(openUrl = web) }
    }

    /** Opens a provider's own page (where a setup token is made). */
    fun openProviderPage(url: String) = state.update { it.copy(openUrl = url) }

    fun urlOpened(opened: Boolean) = state.update { it.copy(openUrl = null, noBrowser = !opened) }

    fun dismissNoBrowser() = state.update { it.copy(noBrowser = false) }

    /** One step back inside the flow; `false` when already at the start (the screen closes). */
    fun stepBack(): Boolean {
        val back = when (val step = state.value.step) {
            ConnectStep.ChooseProvider -> null
            is ConnectStep.Bank -> ConnectStep.Country(step.provider)
            // Renewing a connection opens straight on its token: Back leaves.
            is ConnectStep.Token -> if (step.reconnectId != null) null else ConnectStep.ChooseProvider
            is ConnectStep.Country, is ConnectStep.WebOnly, is ConnectStep.InBrowser -> ConnectStep.ChooseProvider
        } ?: return false
        banksJob?.cancel()
        state.update { it.copy(step = back, failure = null, failureDetail = null, isLoadingBanks = false, isWorking = false) }
        if (back is ConnectStep.Country && state.value.countries == null) loadCountries(back.provider)
        return true
    }
}
