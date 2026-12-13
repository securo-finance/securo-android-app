package com.usesecuro.feature.assets.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.usesecuro.core.common.time.DayClock
import com.usesecuro.core.model.CurrencyCode
import com.usesecuro.feature.accounts.repositoryapi.AccountsRepository
import com.usesecuro.feature.assets.repositoryapi.AssetsRepository
import com.usesecuro.feature.assets.repositoryapi.AssetsError
import com.usesecuro.feature.assets.repositoryapi.AssetsResult
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.async
import kotlinx.coroutines.launch

@HiltViewModel
internal class AssetsViewModel @Inject constructor(
    private val repository: AssetsRepository,
    accountsRepository: AccountsRepository,
    private val editorArchives: EditorArchives = EditorArchives(),
    private val dayClock: DayClock,
) : ViewModel() {

    private val status = MutableStateFlow(AssetsUiState())
    private var refreshJob: Job? = null

    val uiState: StateFlow<AssetsUiState> = combine(
        repository.observeAssets(),
        repository.observeGroups(),
        accountsRepository.primaryCurrency,
        status,
    ) { assets, groups, primary, status ->
        status.copy(
            holdings = buildHoldings(assets, groups, primary ?: CurrencyCode("USD"), status.showArchived),
            groups = groups,
            today = dayClock.today(),
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), AssetsUiState())

    init {
        refresh()
        // A holding archived in its editor drops out of this list: say where it went, with a way back.
        // Collected for the ViewModel's life, so a change made behind the editor is still caught.
        // Only the editor's own archives: one a sync brings in was made elsewhere.
        viewModelScope.launch {
            var seen: Map<String, Boolean>? = null
            repository.observeAssets().collect { assets ->
                val now = assets.associate { it.id to it.isArchived }
                newlyArchived(seen, now).filter(editorArchives::claim).lastOrNull()?.let { id ->
                    status.update { it.copy(archivedMove = ArchivedMove(id, (it.archivedMove?.serial ?: 0L) + 1)) }
                }
                seen = now
            }
        }
    }

    fun setShowArchived(show: Boolean) = status.update { it.copy(showArchived = show) }

    /** The archived message was shown (or acted on). */
    fun archivedMoveShown(move: ArchivedMove) = status.update { if (it.archivedMove == move) it.copy(archivedMove = null) else it }

    /** The message's Undo: back to where it was. */
    fun undoArchive(assetId: String) {
        viewModelScope.launch { repository.setArchived(assetId, archived = false) }
    }

    /** Securo 0.21: re-quotes every market-priced holding at once (online); the result is shown once. */
    fun refreshAllPrices() {
        if (status.value.refreshingAllPrices) return
        status.update { it.copy(refreshingAllPrices = true, error = null) }
        viewModelScope.launch {
            when (val result = repository.refreshAllPrices()) {
                is AssetsResult.Success ->
                    status.update { it.copy(refreshingAllPrices = false, priceRefresh = result.value) }

                is AssetsResult.Failure ->
                    status.update { it.copy(refreshingAllPrices = false, error = result.error) }
            }
        }
    }

    fun dismissPriceRefresh() = status.update { it.copy(priceRefresh = null) }

    /**
     * Refreshes from the server. Only a pull-to-refresh passes [showProgress], so the indicator
     * shows for that gesture alone; opening the screen refreshes quietly.
     */
    fun refresh(showProgress: Boolean = false) {
        if (refreshJob?.isActive == true) return
        status.update { it.copy(isRefreshing = showProgress, error = null) }
        refreshJob = viewModelScope.launch {
            // The chart alongside the holdings, not after them: it used to appear seconds later and
            // push the holdings down. A pull asks the server again.
            val chart = async {
                val trend = repository.portfolioTrend(refresh = showProgress || status.value.portfolio != null)
                // Securo 0.24: the chart's net invested line, with it, so the chart draws once.
                val invested = repository.portfolioInvested()
                status.update { state ->
                    state.copy(
                        portfolio = (trend as? AssetsResult.Success)?.value ?: state.portfolio,
                        invested = (invested as? AssetsResult.Success)?.value ?: state.invested,
                        portfolioTried = true,
                    )
                }
            }
            val result = repository.refresh()
            status.update { it.copy(isRefreshing = false, error = (result as? AssetsResult.Failure)?.error) }
            chart.await()
            // Securo 0.24: whether anything is archived.
            (repository.archivedHoldings() as? AssetsResult.Success)?.let { archived -> status.update { it.copy(archived = archived.value) } }
        }
    }

    fun saveWallet(id: String?, name: String, color: String) {
        viewModelScope.launch {
            if (id == null) repository.createGroup(name, color) else repository.updateGroup(id, name, color)
        }
    }

    /** One place up ([up]) or down among the wallets; online only, like the web. */
    fun moveWallet(id: String, up: Boolean) {
        val ids = uiState.value.groups.map { it.id }.toMutableList()
        val from = ids.indexOf(id)
        val to = if (up) from - 1 else from + 1
        if (from < 0 || to !in ids.indices) return
        ids.add(to, ids.removeAt(from))
        viewModelScope.launch {
            (repository.orderGroups(ids) as? AssetsResult.Failure)?.let { failure ->
                status.update {
                    it.copy(
                        error = failure.error,
                        walletOrderUnsupported = it.walletOrderUnsupported || failure.error == AssetsError.UNSUPPORTED,
                    )
                }
            }
        }
    }

    /** One place up ([up]) or down among the holdings listed with it; online only, like the wallets. */
    fun moveHolding(assetId: String, up: Boolean) {
        val holdings = uiState.value.holdings ?: return
        val asset = holdings.all.firstOrNull { it.id == assetId } ?: return
        val ids = holdings.siblingsOf(asset).map { it.id }.toMutableList()
        val from = ids.indexOf(assetId)
        val to = if (up) from - 1 else from + 1
        if (from < 0 || to !in ids.indices) return
        ids.add(to, ids.removeAt(from))
        viewModelScope.launch {
            (repository.orderAssets(ids) as? AssetsResult.Failure)?.let { failure -> status.update { it.copy(error = failure.error) } }
        }
    }

    fun moveToWallet(assetId: String, groupId: String?) {
        viewModelScope.launch { repository.moveToGroup(assetId, groupId) }
    }

    fun deleteAsset(id: String) {
        viewModelScope.launch { repository.deleteAsset(id) }
    }

    /** Online only; a failure is said like the screen's other errors. */
    fun refreshPrice(id: String) {
        viewModelScope.launch {
            (repository.refreshPrice(id) as? AssetsResult.Failure)?.let { failure -> status.update { it.copy(error = failure.error) } }
        }
    }

    fun deleteWallet(id: String) {
        viewModelScope.launch { repository.deleteGroup(id) }
    }

    fun discardLocalChanges(assetId: String) {
        viewModelScope.launch { repository.discardLocalChanges(assetId) }
    }

    fun dismissError() = status.update { it.copy(error = null) }
}
