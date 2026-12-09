package com.usesecuro.feature.assets.ui.detail

import com.usesecuro.core.ui.progress.WorkingBar
import androidx.compose.foundation.layout.Box
import com.usesecuro.core.designsystem.theme.listItemMotion
import com.usesecuro.core.ui.network.shouldShow
import com.usesecuro.core.ui.network.LocalOfflineNotice
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.material3.TextButton
import com.usesecuro.core.ui.layout.SectionHeading
import com.usesecuro.core.designsystem.theme.contentWidth
import com.usesecuro.core.ui.workspace.LocalWorkspaceAccess
import com.usesecuro.core.designsystem.theme.dims
import com.usesecuro.core.ui.topbar.SecuroTopAppBar
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.DriveFileMove
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import com.usesecuro.core.ui.snackbar.SecuroSnackbarHost
import com.usesecuro.core.ui.snackbar.SnackbarTone
import com.usesecuro.core.ui.snackbar.showSnackbar
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import com.usesecuro.core.ui.refresh.SecuroPullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.usesecuro.feature.assets.repositoryapi.ValuationMethod
import com.usesecuro.feature.assets.ui.R
import com.usesecuro.feature.assets.ui.messageRes
import com.usesecuro.feature.assets.ui.trades.TradeRow
import java.math.BigDecimal
import kotlinx.datetime.LocalDate

@Composable
internal fun AssetDetailRoute(
    assetId: String,
    onEdit: () -> Unit,
    onOpenTrade: (tradeId: String?) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: AssetDetailViewModel = hiltViewModel<AssetDetailViewModel, AssetDetailViewModel.Factory>(
        key = assetId,
        creationCallback = { factory -> factory.create(assetId) },
    ),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    // Deleted from the form (or elsewhere): nothing left to show.
    val currentOnBack by rememberUpdatedState(onBack)
    LaunchedEffect(uiState.isLoading, uiState.asset) {
        if (!uiState.isLoading && uiState.asset == null) currentOnBack()
    }
    AssetDetailScreen(
        uiState = uiState,
        onRefresh = { viewModel.refresh(showProgress = true) },
        onAddValue = viewModel::addValue,
        onDeleteValue = viewModel::deleteValue,
        onRefreshPrice = viewModel::refreshPrice,
        onDismissError = viewModel::dismissError,
        onOpenTrade = onOpenTrade,
        onMove = viewModel::moveToGroup,
        onEdit = onEdit,
        onBack = onBack,
        modifier = modifier,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun AssetDetailScreen(
    uiState: AssetDetailUiState,
    onRefresh: () -> Unit,
    onAddValue: (BigDecimal, LocalDate) -> Unit,
    onDeleteValue: (String) -> Unit,
    onRefreshPrice: () -> Unit,
    onDismissError: () -> Unit,
    onOpenTrade: (tradeId: String?) -> Unit,
    onMove: (String?) -> Unit,
    onEdit: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val dims = MaterialTheme.dims
    val snackbarHostState = remember { SnackbarHostState() }
    val errorText = uiState.errorDetail ?: uiState.error?.let { stringResource(it.messageRes) }
    // The banner says the server can't be reached; this screen says it only once per outage.
    val offlineNotice = LocalOfflineNotice.current
    val offlineText = stringResource(R.string.feature_assets_ui_error_offline)
    LaunchedEffect(errorText) {
        if (errorText != null) {
            if (offlineNotice.shouldShow(errorText, offlineText)) snackbarHostState.showSnackbar(errorText, SnackbarTone.Error)
            onDismissError()
        }
    }
    var addingValue by rememberSaveable { mutableStateOf(false) }
    var moving by rememberSaveable { mutableStateOf(false) }
    val asset = uiState.asset
    val canWrite = LocalWorkspaceAccess.current.canWrite
    Scaffold(
        modifier = modifier,
        topBar = {
            SecuroTopAppBar(
                title = asset?.name.orEmpty(),
                onBack = onBack,
                actions = {
                    if (canWrite && asset?.valuationMethod == ValuationMethod.MARKET_PRICE) {
                        // Stays in its place while the price loads (the line under the bar shows the work), so
                        // Move and Edit never slide under a thumb heading for them.
                        IconButton(onClick = onRefreshPrice, enabled = !uiState.isRefreshingPrice) {
                            Icon(
                                Icons.Rounded.Refresh,
                                stringResource(R.string.feature_assets_ui_refresh_price)
                            )
                        }
                    }
                    if (canWrite && asset != null) {
                        IconButton(onClick = { moving = true }) {
                            Icon(
                                Icons.AutoMirrored.Rounded.DriveFileMove,
                                stringResource(R.string.feature_assets_ui_move)
                            )
                        }
                        IconButton(onClick = onEdit) {
                            Icon(
                                Icons.Rounded.Edit,
                                stringResource(R.string.feature_assets_ui_edit)
                            )
                        }
                    }
                },
            )
        },
        snackbarHost = { SecuroSnackbarHost(snackbarHostState) },
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding)) {
            SecuroPullToRefreshBox(
                isRefreshing = uiState.isRefreshing,
                onRefresh = onRefresh,
                modifier = Modifier.fillMaxSize()
            ) {
                if (asset == null) {
                    AssetDetailLoading()
                } else {
                    // The ledger (market prices) or the value history, under the cards or beside them.
                    val history: LazyListScope.() -> Unit = {
                        if (asset.valuationMethod == ValuationMethod.MARKET_PRICE) {
                            item(key = AssetDetailScreenItem.TRADES_HEADER.key) {
                                // As tall as the Add button even before it shows, so the heading stays put.
                                Row(
                                    Modifier.contentWidth()
                                        .padding(
                                            start = dims.spacing.l,
                                            end = dims.spacing.l,
                                            top = dims.spacing.s
                                        )
                                        .heightIn(min = dims.layout.minTouchTarget),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    // Like "Value history": a section heading with a text button.
                                    SectionHeading(
                                        stringResource(R.string.feature_assets_ui_ledger),
                                        modifier = Modifier.weight(1f)
                                    )
                                    if (canWrite && !asset.isSynced && uiState.trades != null) {
                                        TextButton(onClick = { onOpenTrade(null) }) {
                                            Icon(
                                                Icons.Rounded.Add,
                                                contentDescription = null,
                                                modifier = Modifier.size(dims.icon.medium)
                                            )
                                            Text(
                                                stringResource(R.string.feature_assets_ui_add_trade),
                                                modifier = Modifier.padding(start = dims.spacing.xs)
                                            )
                                        }
                                    }
                                }
                            }
                            val trades = uiState.trades
                            when {
                                // While they load, rows shaped like the real ones; the trades fade in over them.
                                trades == null && !uiState.tradesFailed -> item(key = AssetDetailScreenItem.TRADES_LOADING.key) {
                                    LedgerSkeleton(listItemMotion())
                                }

                                uiState.tradesFailed || trades == null -> item(key = AssetDetailScreenItem.TRADES_NOTE.key) {
                                    Text(
                                        stringResource(R.string.feature_assets_ui_ledger_offline),
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = listItemMotion().contentWidth()
                                            .padding(horizontal = dims.spacing.l),
                                    )
                                }

                                trades.isEmpty() -> item(key = AssetDetailScreenItem.TRADES_EMPTY.key) {
                                    Text(
                                        stringResource(R.string.feature_assets_ui_ledger_empty),
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = listItemMotion().contentWidth()
                                            .padding(horizontal = dims.spacing.l),
                                    )
                                }

                                else -> items(trades, key = { "trade-" + it.id }) { trade ->
                                    TradeRow(
                                        trade,
                                        showAsset = false,
                                        // A synced holding's trades come from the bank: a row that opens
                                        // nothing isn't tappable (and grows nothing).
                                        onClick = if (canWrite && !asset.isSynced) {
                                            { onOpenTrade(trade.id) }
                                        } else null,
                                        // A trade added or deleted fades in and the others glide.
                                        modifier = listItemMotion(),
                                    )
                                }
                            }
                        } else {
                            item(key = AssetDetailScreenItem.VALUES_HEADER.key) {
                                Row(
                                    Modifier.contentWidth().padding(
                                        start = dims.spacing.l,
                                        end = dims.spacing.l,
                                        top = dims.spacing.s
                                    ), verticalAlignment = Alignment.CenterVertically
                                ) {
                                    SectionHeading(
                                        stringResource(R.string.feature_assets_ui_history),
                                        modifier = Modifier.weight(1f)
                                    )
                                    // Market-priced holdings are valued from the price; the web edits their buys instead.
                                    // A text button in the heading row, like a group's "Add member".
                                    if (canWrite && !asset.isSynced) {
                                        TextButton(onClick = { addingValue = true }) {
                                            Icon(
                                                Icons.Rounded.Add,
                                                contentDescription = null,
                                                modifier = Modifier.size(dims.icon.medium)
                                            )
                                            Text(
                                                stringResource(R.string.feature_assets_ui_add_value),
                                                modifier = Modifier.padding(start = dims.spacing.xs)
                                            )
                                        }
                                    }
                                }
                            }
                            if (uiState.values.isEmpty()) {
                                item(key = AssetDetailScreenItem.VALUES_EMPTY.key) {
                                    Text(
                                        stringResource(R.string.feature_assets_ui_history_empty),
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.contentWidth()
                                            .padding(horizontal = dims.spacing.l),
                                    )
                                }
                            }
                            val values = uiState.values
                            items(values, key = { it.id }) { value ->
                                val previous = values.getOrNull(values.indexOf(value) + 1)
                                ValueRow(
                                    value,
                                    previous,
                                    canDelete = canWrite && !asset.isSynced,
                                    onDelete = { onDeleteValue(value.id) }
                                )
                            }
                        }
                    }
                    BoxWithConstraints(Modifier.fillMaxSize()) {
                        if (maxWidth >= dims.layout.twoColumnMinWidth) {
                            // Wide windows (a tablet in landscape): the cards on the left, the history beside them.
                            Row(Modifier.fillMaxSize()) {
                                Column(
                                    Modifier.weight(1f).fillMaxHeight().verticalScroll(rememberScrollState())
                                        .padding(bottom = dims.spacing.xxl),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(dims.spacing.m),
                                ) {
                                    HeroCard(asset, uiState.wallet?.name)
                                    ValueChartCard(asset, uiState.values, uiState.trend, uiState.trades, loading = !uiState.ledgerLoaded)
                                }
                                LazyColumn(
                                    modifier = Modifier.weight(1f).fillMaxHeight(),
                                    contentPadding = PaddingValues(bottom = dims.spacing.xxl),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(dims.spacing.m),
                                    content = history,
                                )
                            }
                        } else {
                            LazyColumn(
                                modifier = Modifier.fillMaxSize(),
                                contentPadding = PaddingValues(bottom = dims.spacing.xxl),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(dims.spacing.m),
                            ) {
                                item(key = AssetDetailScreenItem.HERO.key) { HeroCard(asset, uiState.wallet?.name) }
                                item(key = AssetDetailScreenItem.CHART.key) {
                                    ValueChartCard(asset, uiState.values, uiState.trend, uiState.trades, loading = !uiState.ledgerLoaded)
                                }
                                history()
                            }
                        }
                    }
                }
            }
            WorkingBar(uiState.isRefreshingPrice, Modifier.align(Alignment.TopCenter))
        }
    }
    if (moving && asset != null) {
        MoveSheet(
            selected = asset.groupId,
            wallets = uiState.wallets.map { it.id to it.name },
            onPick = {
                moving = false
                onMove(it)
            },
            onDismiss = { moving = false },
        )
    }
    if (addingValue && asset != null) {
        AddValueDialog(
            currency = asset.currency.value,
            onAdd = { amount, date ->
                addingValue = false
                onAddValue(amount, date)
            },
            onDismiss = { addingValue = false },
        )
    }
}

/** This file's fixed list rows, by key. */
private enum class AssetDetailScreenItem(val key: String) {
    HERO("hero"),
    CHART("chart"),
    TRADES_HEADER("trades-header"),
    TRADES_LOADING("trades-loading"),
    TRADES_NOTE("trades-note"),
    TRADES_EMPTY("trades-empty"),
    VALUES_HEADER("values-header"),
    VALUES_EMPTY("values-empty"),
}
