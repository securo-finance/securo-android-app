package com.usesecuro.feature.assets.ui.trades

import com.usesecuro.feature.assets.ui.shared.visibleTicker

import com.usesecuro.core.ui.form.SegmentedLabel
import com.usesecuro.core.ui.form.SecuroTextField
import com.usesecuro.core.designsystem.theme.dims
import com.usesecuro.core.ui.topbar.SecuroTopAppBar
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.stringResource
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.usesecuro.core.model.SyncState
import com.usesecuro.core.ui.form.DropdownField
import com.usesecuro.core.ui.form.DropdownOption
import com.usesecuro.core.ui.form.SheetOption
import com.usesecuro.core.ui.form.SheetSelectField
import com.usesecuro.core.ui.form.rememberAutoFocus
import com.usesecuro.feature.assets.repositoryapi.AssetGroup
import com.usesecuro.feature.assets.repositoryapi.AssetsError
import com.usesecuro.feature.assets.repositoryapi.AssetsRepository
import com.usesecuro.feature.assets.repositoryapi.AssetsResult
import com.usesecuro.feature.assets.repositoryapi.BuyInput
import com.usesecuro.feature.assets.repositoryapi.MarketSymbol
import com.usesecuro.feature.assets.repositoryapi.TradeInput
import com.usesecuro.feature.assets.repositoryapi.TradeKind
import com.usesecuro.feature.assets.repositoryapi.ValuationMethod
import com.usesecuro.feature.assets.ui.R
import com.usesecuro.feature.assets.ui.messageRes
import com.usesecuro.feature.assets.ui.shared.SymbolSearch
import com.usesecuro.feature.assets.ui.shared.TickerSearchField
import com.usesecuro.feature.assets.ui.shared.TradeFormFields
import com.usesecuro.feature.assets.ui.shared.labelRes
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** A holding that can be sold from "Add transaction": market-priced, on the server, not archived or sold. */
internal data class SellableHolding(
    val id: String,
    val name: String,
    val ticker: String?,
    val currency: String
)

internal data class AddTradeUiState(
    val wallets: List<AssetGroup> = emptyList(),
    val holdings: List<SellableHolding> = emptyList(),
    val isSaving: Boolean = false,
    val isDone: Boolean = false,
    val error: AssetsError? = null,
    /** Securo's own words, e.g. why the buy or sell was refused. */
    val errorDetail: String? = null,
)

@HiltViewModel
internal class AddTradeViewModel @Inject constructor(
    private val repository: AssetsRepository,
    private val events: TradeEvents,
) : ViewModel() {
    private val status = MutableStateFlow(AddTradeUiState())
    val symbols = SymbolSearch(viewModelScope, repository)

    val uiState: StateFlow<AddTradeUiState> = combine(
        status,
        repository.observeGroups(),
        repository.observeAssets()
    ) { status, groups, assets ->
        val holdings = assets
            .filter {
                it.valuationMethod == ValuationMethod.MARKET_PRICE
                        && !it.isArchived
                        && !it.isSold
                        && it.syncState != SyncState.PENDING_CREATE
            }
            .sortedBy { it.name.lowercase() }
            .map { SellableHolding(it.id, it.name, it.ticker, it.currency.value) }
        status.copy(wallets = groups, holdings = holdings)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), AddTradeUiState())

    /** `/assets/buy`: the holding is found or created in the wallet, then the buy recorded. */
    fun buy(input: BuyInput) = submit { repository.buy(input) }

    /** A sell is a trade on an existing holding (Securo has no ticker-based sell). */
    fun sell(assetId: String, input: TradeInput) = submit { repository.addTrade(assetId, input) }

    private fun submit(block: suspend () -> AssetsResult<Unit>) {
        if (status.value.isSaving || status.value.isDone) return
        status.update { it.copy(isSaving = true, error = null, errorDetail = null) }
        viewModelScope.launch {
            when (val result = block()) {
                is AssetsResult.Success -> {
                    events.notifyChanged()
                    status.update { it.copy(isSaving = false, isDone = true) }
                }

                is AssetsResult.Failure -> status.update {
                    it.copy(
                        isSaving = false,
                        error = result.error,
                        errorDetail = result.message
                    )
                }
            }
        }
    }
}

@Composable
internal fun AddTradeRoute(
    onDone: () -> Unit,
    onBack: () -> Unit,
    viewModel: AddTradeViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val symbols by viewModel.symbols.results.collectAsStateWithLifecycle()
    LaunchedEffect(uiState.isDone) { if (uiState.isDone) onDone() }
    AddTradeScreen(
        uiState,
        symbols,
        onSearch = viewModel.symbols::search,
        onBuy = viewModel::buy,
        onSell = viewModel::sell,
        onBack = onBack
    )
}

/**
 * "Add transaction" as a pushed form. Buy or Sell first, like the transaction form's type; a buy
 * takes a ticker (it takes the keyboard), name and wallet, a sell one of the holdings; then the trade.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun AddTradeScreen(
    uiState: AddTradeUiState,
    symbols: List<MarketSymbol>,
    onSearch: (String) -> Unit,
    onBuy: (BuyInput) -> Unit,
    onSell: (assetId: String, TradeInput) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val dims = MaterialTheme.dims
    var kind by rememberSaveable { mutableStateOf(TradeKind.BUY) }
    var ticker by rememberSaveable { mutableStateOf("") }
    var name by rememberSaveable { mutableStateOf("") }
    var walletId by rememberSaveable { mutableStateOf<String?>(null) }
    var holdingId by rememberSaveable { mutableStateOf("") }
    Scaffold(
        modifier = modifier,
        topBar = {
            SecuroTopAppBar(
                title = stringResource(R.string.feature_assets_ui_add_transaction),
                onBack = onBack
            )
        },
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.TopCenter) {
            Column(
                Modifier
                    .widthIn(max = dims.layout.formMaxWidth)
                    .fillMaxSize()
                    .imePadding()
                    .verticalScroll(rememberScrollState())
                    .padding(dims.spacing.l),
                verticalArrangement = Arrangement.spacedBy(dims.spacing.m),
            ) {
                SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                    TradeKind.EDITABLE.forEachIndexed { index, option ->
                        SegmentedButton(
                            selected = kind == option,
                            onClick = { kind = option },
                            shape = SegmentedButtonDefaults.itemShape(
                                index,
                                TradeKind.EDITABLE.size
                            ),
                        ) { SegmentedLabel(stringResource(option.labelRes)) }
                    }
                }
                val error =
                    uiState.errorDetail ?: uiState.error?.let { stringResource(it.messageRes) }
                if (error != null) {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            error,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.padding(dims.spacing.m)
                        )
                    }
                }
                if (kind == TradeKind.BUY) {
                    val autoFocus = rememberAutoFocus()
                    TickerSearchField(
                        value = ticker,
                        onValueChange = {
                            ticker = it
                            onSearch(it)
                        },
                        results = symbols,
                        onPick = {
                            ticker = it.symbol
                            if (name.isBlank()) name = it.name.orEmpty()
                            onSearch("")
                        },
                        supportingText = { Text(stringResource(R.string.feature_assets_ui_buy_hint)) },
                        fieldModifier = Modifier.focusRequester(autoFocus),
                    )
                    SecuroTextField(
                        value = name,
                        onValueChange = { name = it },
                        label = { Text(stringResource(R.string.feature_assets_ui_name_optional)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    DropdownField(
                        label = stringResource(R.string.feature_assets_ui_wallet),
                        selectedId = walletId ?: NO_WALLET,
                        options = listOf(
                            DropdownOption(
                                NO_WALLET,
                                stringResource(R.string.feature_assets_ui_no_wallet)
                            )
                        ) + uiState.wallets.map { DropdownOption(it.id, it.name) },
                        onSelect = { walletId = it.takeIf { id -> id != NO_WALLET } },
                        modifier = Modifier.fillMaxWidth(),
                    )
                    // Keyed by type: switching gives each its own fields.
                    key(TradeKind.BUY) {
                        TradeFormFields(
                            trade = null,
                            currency = "",
                            fixedKind = TradeKind.BUY,
                            enabled = !uiState.isSaving && ticker.isNotBlank(),
                            focusQuantity = false,
                            onSave = { input ->
                                onBuy(
                                    BuyInput(
                                        ticker,
                                        input,
                                        name.takeIf { it.isNotBlank() },
                                        walletId
                                    )
                                )
                            },
                        )
                    }
                } else {
                    val holding = uiState.holdings.firstOrNull { it.id == holdingId }
                    if (uiState.holdings.isEmpty()) {
                        Text(
                            stringResource(R.string.feature_assets_ui_no_holdings_to_sell),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    } else {
                        SheetSelectField(
                            label = stringResource(R.string.feature_assets_ui_holding),
                            options = uiState.holdings.map {
                                SheetOption(
                                    it.id,
                                    visibleTicker(it.ticker)?.let { t -> "$t · ${it.name}" } ?: it.name)
                            },
                            selectedId = holdingId,
                            onSelect = { holdingId = it },
                            searchHint = stringResource(R.string.feature_assets_ui_holding_search),
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                    key(TradeKind.SELL) {
                        TradeFormFields(
                            trade = null,
                            currency = holding?.currency.orEmpty(),
                            fixedKind = TradeKind.SELL,
                            enabled = !uiState.isSaving && holding != null,
                            focusQuantity = false,
                            onSave = { input -> holding?.let { onSell(it.id, input) } },
                        )
                    }
                }
            }
        }
    }
}

private const val NO_WALLET = "none"
