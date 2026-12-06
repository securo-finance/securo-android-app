package com.usesecuro.feature.assets.ui.trades

import com.usesecuro.feature.assets.ui.shared.newestFirst
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.usesecuro.feature.assets.repositoryapi.AssetGroup
import com.usesecuro.feature.assets.repositoryapi.AssetTrade
import com.usesecuro.feature.assets.repositoryapi.AssetsError
import com.usesecuro.feature.assets.repositoryapi.AssetsRepository
import com.usesecuro.feature.assets.repositoryapi.AssetsResult
import com.usesecuro.feature.assets.repositoryapi.TradeKind
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

internal data class TradesUiState(
    val kind: TradeKind? = null,
    /** `null` while loading. */
    val trades: List<AssetTrade>? = null,
    val wallets: List<AssetGroup> = emptyList(),
    val isRefreshing: Boolean = false,
    val error: AssetsError? = null,
    /** Securo's own words, e.g. why a sell was refused. */
    val errorDetail: String? = null,
)

/** The web's Transactions tab: every buy and sell (online), and "Add transaction". */
@HiltViewModel
internal class TradesViewModel @Inject constructor(
    private val repository: AssetsRepository,
    events: TradeEvents,
) : ViewModel() {

    private val status = MutableStateFlow(TradesUiState())

    val uiState: StateFlow<TradesUiState> = combine(status, repository.observeGroups()) { status, groups ->
        status.copy(wallets = groups)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), TradesUiState())

    init {
        load()
        // A buy or sell added, changed or deleted on its own screen: the list picks it up.
        viewModelScope.launch { events.changed.collect { load() } }
    }

    /**
     * Narrows the list on the spot from the trades already shown (a kind is a subset of any list
     * holding it), then asks the server: the rows that stay never blank out and reappear, they
     * glide into place, and widening back to "All" keeps what is there while the rest arrive.
     */
    fun selectKind(kind: TradeKind?) {
        status.update { state -> state.copy(kind = kind, trades = state.trades?.let { shown -> shown.ofKind(kind) }) }
        load()
    }

    fun load(showProgress: Boolean = false) {
        status.update { it.copy(isRefreshing = showProgress) }
        val kind = status.value.kind
        viewModelScope.launch {
            val result = repository.allTrades(kind)
            // An answer for a filter left in the meantime (tapping Buys, then Sells) is dropped.
            if (status.value.kind != kind) return@launch
            when (result) {
                is AssetsResult.Success -> status.update { it.copy(trades = result.value.newestFirst(), isRefreshing = false) }
                is AssetsResult.Failure -> status.update { it.copy(trades = it.trades ?: emptyList(), isRefreshing = false, error = result.error, errorDetail = result.message) }
            }
        }
    }

    fun dismissError() = status.update { it.copy(error = null, errorDetail = null) }
}

/** The trades of [kind], or all of them for `null`. */
internal fun List<AssetTrade>.ofKind(kind: TradeKind?): List<AssetTrade> =
    if (kind == null) this else filter { it.kind == kind }
