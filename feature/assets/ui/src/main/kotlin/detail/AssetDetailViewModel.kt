package com.usesecuro.feature.assets.ui.detail

import com.usesecuro.feature.assets.ui.shared.newestFirst
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.usesecuro.core.model.SyncState
import com.usesecuro.feature.assets.repositoryapi.Asset
import com.usesecuro.feature.assets.repositoryapi.AssetGroup
import com.usesecuro.feature.assets.repositoryapi.AssetTrade
import com.usesecuro.feature.assets.repositoryapi.AssetValue
import com.usesecuro.feature.assets.repositoryapi.AssetsError
import com.usesecuro.feature.assets.repositoryapi.AssetsRepository
import com.usesecuro.feature.assets.repositoryapi.AssetsResult
import com.usesecuro.feature.assets.ui.trades.TradeEvents
import com.usesecuro.feature.assets.repositoryapi.ValuationMethod
import dagger.assisted.Assisted
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
import dagger.hilt.android.lifecycle.HiltViewModel
import java.math.BigDecimal
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.datetime.LocalDate

internal data class AssetDetailUiState(
    val isLoading: Boolean = true,
    /** `null` once loaded means it was deleted. */
    val asset: Asset? = null,
    val wallet: AssetGroup? = null,
    /** Newest first. */
    val values: List<AssetValue> = emptyList(),
    val isRefreshing: Boolean = false,
    val isRefreshingPrice: Boolean = false,
    val error: AssetsError? = null,
    /** Securo's own words, e.g. why a sell was refused. */
    val errorDetail: String? = null,
    /** Market-priced holdings: the buys and sells (online); `null` until loaded. */
    val trades: List<AssetTrade>? = null,
    val tradesFailed: Boolean = false,
    /** The value over time from Securo (market-priced holdings are rebuilt from their ledger). */
    val trend: List<Pair<LocalDate, BigDecimal>>? = null,
    /** The first ledger and trend request has answered (or wasn't needed): the chart stops waiting for it. */
    val ledgerLoaded: Boolean = false,
    val wallets: List<AssetGroup> = emptyList(),
)

@HiltViewModel(assistedFactory = AssetDetailViewModel.Factory::class)
internal class AssetDetailViewModel @AssistedInject constructor(
    @Assisted private val assetId: String,
    private val repository: AssetsRepository,
    events: TradeEvents,
) : ViewModel() {

    @AssistedFactory
    interface Factory {
        fun create(assetId: String): AssetDetailViewModel
    }

    private val status = MutableStateFlow(AssetDetailUiState())
    private var refreshJob: Job? = null

    val uiState: StateFlow<AssetDetailUiState> = combine(
        repository.observeAsset(assetId),
        repository.observeValues(assetId),
        repository.observeGroups(),
        status,
    ) { asset, values, groups, status ->
        status.copy(isLoading = false, asset = asset, wallet = groups.firstOrNull { it.id == asset?.groupId }, values = values, wallets = groups)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), AssetDetailUiState())

    init {
        refresh()
        // A buy or sell added, changed or deleted on its own screen: the ledger and chart follow.
        viewModelScope.launch { events.changed.collect { loadLedger() } }
    }

    /** Only a pull-to-refresh passes [showProgress]; opening the screen refreshes quietly. */
    fun refresh(showProgress: Boolean = false) {
        if (refreshJob?.isActive == true) return
        status.update { it.copy(isRefreshing = showProgress, error = null) }
        refreshJob = viewModelScope.launch {
            val result = repository.refreshValues(assetId)
            status.update { it.copy(isRefreshing = false, error = (result as? AssetsResult.Failure)?.error) }
            loadLedger()
        }
    }

    /** Buys, sells and the rebuilt value trend of a market-priced holding (online). */
    private suspend fun loadLedger() {
        val asset = repository.observeAsset(assetId).first() ?: return
        if (asset.valuationMethod != ValuationMethod.MARKET_PRICE || asset.syncState == SyncState.PENDING_CREATE) {
            status.update { it.copy(ledgerLoaded = true) }
            return
        }
        when (val trades = repository.trades(assetId)) {
            is AssetsResult.Success -> status.update { it.copy(trades = trades.value.newestFirst(), tradesFailed = false) }
            is AssetsResult.Failure -> status.update { it.copy(tradesFailed = it.trades == null) }
        }
        val trend = (repository.valueTrend(assetId) as? AssetsResult.Success)?.value
        status.update { it.copy(trend = trend ?: it.trend, ledgerLoaded = true) }
    }

    fun moveToGroup(groupId: String?) {
        viewModelScope.launch { repository.moveToGroup(assetId, groupId) }
    }

    fun addValue(amount: BigDecimal, date: LocalDate) {
        viewModelScope.launch { repository.addValue(assetId, amount, date) }
    }

    fun deleteValue(id: String) {
        viewModelScope.launch { repository.deleteValue(id) }
    }

    fun refreshPrice() {
        if (status.value.isRefreshingPrice) return
        status.update { it.copy(isRefreshingPrice = true) }
        viewModelScope.launch {
            val result = repository.refreshPrice(assetId)
            status.update { it.copy(isRefreshingPrice = false, error = (result as? AssetsResult.Failure)?.error) }
        }
    }

    fun dismissError() = status.update { it.copy(error = null, errorDetail = null) }
}
