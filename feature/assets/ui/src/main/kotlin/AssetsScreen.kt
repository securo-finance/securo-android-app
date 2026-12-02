package com.usesecuro.feature.assets.ui

import com.usesecuro.core.ui.network.shouldShow
import com.usesecuro.core.ui.network.LocalOfflineNotice
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.lazy.LazyListScope
import com.usesecuro.core.designsystem.theme.contentWidth
import com.usesecuro.core.ui.pager.settleOnWholePage
import com.usesecuro.core.ui.workspace.LocalWorkspaceAccess
import androidx.compose.material3.MaterialTheme
import com.usesecuro.core.designsystem.theme.dims
import com.usesecuro.core.ui.dialog.SecuroAlertDialog
import com.usesecuro.feature.assets.repositoryapi.Asset
import com.usesecuro.core.ui.topbar.SecuroTopAppBar
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import com.usesecuro.core.ui.fab.closesFabMenuOnOutsideTap
import com.usesecuro.core.ui.fab.rememberExpandableFabState
import androidx.compose.material.icons.rounded.FileUpload
import androidx.compose.material3.ExperimentalMaterial3Api
import com.usesecuro.core.designsystem.component.SecuroExtendedFab
import androidx.compose.material3.FilterChip
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation3.runtime.NavKey
import com.usesecuro.core.designsystem.component.ShimmerList
import com.usesecuro.feature.assets.navigation.AssetEditorKey
import com.usesecuro.feature.assets.navigation.AssetImportKey
import com.usesecuro.feature.assets.navigation.AddTradeKey
import com.usesecuro.feature.assets.navigation.BenchmarkSearchKey
import com.usesecuro.feature.assets.navigation.TradeEditorKey
import com.usesecuro.feature.assets.repositoryapi.TradeKind
import com.usesecuro.feature.assets.ui.portfolio.PortfolioChartCard
import com.usesecuro.feature.assets.ui.shared.WalletDialog
import com.usesecuro.feature.assets.ui.shared.WalletEdit
import com.usesecuro.feature.assets.ui.trades.TradesPane
import com.usesecuro.feature.assets.ui.performance.PerformanceRoute
import com.usesecuro.feature.assets.ui.trades.TradesUiState
import com.usesecuro.feature.assets.ui.trades.TradesViewModel
import kotlinx.coroutines.launch

@Composable
internal fun AssetsRoute(
    onNavigate: (NavKey) -> Unit,
    modifier: Modifier = Modifier,
    onBack: (() -> Unit)? = null,
    viewModel: AssetsViewModel = hiltViewModel(),
    tradesViewModel: TradesViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val tradesState by tradesViewModel.uiState.collectAsStateWithLifecycle()
    AssetsScreen(
        uiState = uiState,
        tradesState = tradesState,
        tradeActions = TradeActions(
            onSelectKind = tradesViewModel::selectKind,
            onRefresh = { tradesViewModel.load(showProgress = true) },
            onDismissError = tradesViewModel::dismissError,
        ),
        onRefresh = { viewModel.refresh(showProgress = true) },
        onRefreshAllPrices = viewModel::refreshAllPrices,
        onDismissPriceRefresh = viewModel::dismissPriceRefresh,
        onShowArchived = viewModel::setShowArchived,
        onSaveWallet = viewModel::saveWallet,
        onDeleteWallet = viewModel::deleteWallet,
        onMoveWallet = viewModel::moveWallet,
        holdingActionHandlers = HoldingActions(
            onEdit = { onNavigate(AssetEditorKey(it.id)) },
            onRefreshPrice = { viewModel.refreshPrice(it.id) },
            onMove = { asset, group -> viewModel.moveToWallet(asset.id, group) },
            onReorder = { asset, up -> viewModel.moveHolding(asset.id, up) },
            onDelete = { viewModel.deleteAsset(it.id) },
        ),
        onDiscard = viewModel::discardLocalChanges,
        onDismissError = viewModel::dismissError,
        onNavigate = onNavigate,
        onBack = onBack,
        modifier = modifier,
        performance = { PerformanceRoute(onCompare = { onNavigate(BenchmarkSearchKey) }) },
    )
}

/** The Transactions tab's callbacks. */
internal class TradeActions(
    val onSelectKind: (TradeKind?) -> Unit = {},
    val onRefresh: () -> Unit = {},
    val onDismissError: () -> Unit = {},
)

private enum class AssetsTab(val labelRes: Int) {
    HOLDINGS(R.string.feature_assets_ui_holdings),
    TRANSACTIONS(R.string.feature_assets_ui_transactions),
    PERFORMANCE(R.string.feature_assets_ui_performance),
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun AssetsScreen(
    uiState: AssetsUiState,
    tradesState: TradesUiState,
    tradeActions: TradeActions,
    onRefresh: () -> Unit,
    onShowArchived: (Boolean) -> Unit,
    onSaveWallet: (id: String?, name: String, color: String) -> Unit,
    onDeleteWallet: (String) -> Unit,
    onDiscard: (String) -> Unit,
    onDismissError: () -> Unit,
    onNavigate: (NavKey) -> Unit,
    modifier: Modifier = Modifier,
    onRefreshAllPrices: () -> Unit = {},
    onMoveWallet: (id: String, up: Boolean) -> Unit = { _, _ -> },
    holdingActionHandlers: HoldingActions = HoldingActions(),
    onDismissPriceRefresh: () -> Unit = {},
    onBack: (() -> Unit)? = null,
    performance: @Composable () -> Unit = {},
) {
    val dims = MaterialTheme.dims
    val snackbarHostState = remember { SnackbarHostState() }
    val errorText = uiState.error?.let { stringResource(it.messageRes) }
    val offlineNotice = LocalOfflineNotice.current
    val offlineText = stringResource(R.string.feature_assets_ui_error_offline)
    LaunchedEffect(errorText) {
        if (errorText != null) {
            if (offlineNotice.shouldShow(errorText, offlineText)) snackbarHostState.showSnackbar(errorText)
            onDismissError()
        }
    }
    val tradeError =
        tradesState.errorDetail ?: tradesState.error?.let { stringResource(it.messageRes) }
    LaunchedEffect(tradeError) {
        if (tradeError != null) {
            if (offlineNotice.shouldShow(tradeError, offlineText)) snackbarHostState.showSnackbar(tradeError)
            tradeActions.onDismissError()
        }
    }
    // "Refresh all prices" result, with a note when some holdings were rate-limited.
    val priceRefreshText = uiState.priceRefresh?.let { result ->
        if (result.rateLimited > 0) {
            stringResource(
                R.string.feature_assets_ui_prices_refreshed_limited,
                result.refreshed, result.rateLimited
            )
        } else {
            stringResource(R.string.feature_assets_ui_prices_refreshed, result.refreshed)
        }
    }
    LaunchedEffect(priceRefreshText) {
        if (priceRefreshText != null) {
            snackbarHostState.showSnackbar(priceRefreshText)
            onDismissPriceRefresh()
        }
    }
    // The tabs are pages: swiping the content moves between them, like tapping a tab.
    val pagerState = rememberPagerState { AssetsTab.entries.size }
    val scope = rememberCoroutineScope()
    val tab = AssetsTab.entries[pagerState.currentPage]
    var collapsed by rememberSaveable { mutableStateOf(emptyList<String>()) }
    var walletActions by rememberSaveable { mutableStateOf<String?>(null) }
    var soldOpen by rememberSaveable { mutableStateOf(false) }
    // A long press on a holding opens its menu; viewers can't change holdings.
    var holdingActions by rememberSaveable { mutableStateOf<String?>(null) }
    var editingWallet by remember { mutableStateOf<WalletEdit?>(null) }
    var deletingWallet by rememberSaveable { mutableStateOf<String?>(null) }
    val canWrite = LocalWorkspaceAccess.current.canWrite
    val openActions: ((Asset) -> Unit)? = { asset: Asset -> holdingActions = asset.id }.takeIf { canWrite }

    // A tap outside the open FAB menu closes it, and so does leaving the Holdings tab.
    val fabState = rememberExpandableFabState()
    LaunchedEffect(tab) { fabState.expanded = false }

    Scaffold(
        modifier = modifier.closesFabMenuOnOutsideTap(fabState),
        topBar = {
            SecuroTopAppBar(
                title = stringResource(R.string.feature_assets_ui_title),
                onBack = onBack,
                actions = {
                    // "Refresh all prices" runs from the FAB menu; its progress shows here.
                    if (uiState.refreshingAllPrices) {
                        CircularProgressIndicator(
                            Modifier.size(dims.icon.medium).padding(end = dims.spacing.m),
                        )
                    }
                    // Viewers have no FAB menu: the import screen shows them the past imports, read only.
                    if (!canWrite) {
                        IconButton(onClick = { onNavigate(AssetImportKey) }) {
                            Icon(
                                Icons.Rounded.FileUpload,
                                stringResource(R.string.feature_assets_ui_import)
                            )
                        }
                    }
                },
            )
        },
        floatingActionButton = {
            if (canWrite) {
                if (tab == AssetsTab.HOLDINGS) {
                    HoldingsFabMenu(
                        state = fabState,
                        onAddAsset = { onNavigate(AssetEditorKey()) },
                        onRefreshAllPrices = { if (!uiState.refreshingAllPrices) onRefreshAllPrices() },
                        onImport = { onNavigate(AssetImportKey) },
                    )
                } else if (tab == AssetsTab.TRANSACTIONS) {
                    SecuroExtendedFab(
                        onClick = { onNavigate(AddTradeKey) },
                        text = stringResource(R.string.feature_assets_ui_add_transaction),
                    )
                }
            }
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            PrimaryTabRow(selectedTabIndex = tab.ordinal) {
                AssetsTab.entries.forEach { option ->
                    Tab(
                        selected = tab == option,
                        // Unselected labels in onSurfaceVariant, as Material 3 specifies: only the selected one takes the accent.
                        unselectedContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        onClick = { scope.launch { pagerState.animateScrollToPage(option.ordinal) } },
                        text = { Text(stringResource(option.labelRes)) },
                    )
                }
            }
            HorizontalPager(
                state = pagerState,
                modifier = Modifier.fillMaxSize().settleOnWholePage(pagerState),
                key = { it }) { page ->
                if (AssetsTab.entries[page] == AssetsTab.PERFORMANCE) {
                    performance()
                } else if (AssetsTab.entries[page] == AssetsTab.TRANSACTIONS) {
                    TradesPane(
                        uiState = tradesState,
                        onOpenTrade = { trade ->
                            onNavigate(
                                TradeEditorKey(
                                    trade.assetId,
                                    trade.id
                                )
                            )
                        },
                        onSelectKind = tradeActions.onSelectKind,
                        onRefresh = tradeActions.onRefresh,
                    )
                } else {
                    PullToRefreshBox(
                        isRefreshing = uiState.isRefreshing,
                        onRefresh = onRefresh,
                        modifier = Modifier.fillMaxSize()
                    ) {
                        val holdings = uiState.holdings
                        // The list's rows; beside the cards on wide windows (they then leave the list).
                        val listContent: LazyListScope.(withCards: Boolean) -> Unit = { withCards ->
                            if (holdings == null) {
                                item(key = AssetsScreenItem.LOADING.key) { ShimmerList() }
                            } else {
                                if (withCards) {
                                    item(key = AssetsScreenItem.SUMMARY.key) { SummaryCard(holdings) }
                                    uiState.portfolio?.let { trend ->
                                        item(key = AssetsScreenItem.PORTFOLIO.key) {
                                            PortfolioChartCard(
                                                trend,
                                                uiState.groups,
                                                total = holdings.total,
                                                modifier = Modifier.padding(bottom = dims.spacing.s),
                                                invested = uiState.invested,
                                            )
                                        }
                                    }
                                }
                                item(key = AssetsScreenItem.CONTROLS.key) {
                                    Row(
                                        Modifier.contentWidth()
                                            .padding(horizontal = dims.spacing.l),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(dims.spacing.s)
                                    ) {
                                        if (uiState.offersArchived) {
                                            FilterChip(
                                                selected = uiState.showArchived,
                                                onClick = { onShowArchived(!uiState.showArchived) },
                                                label = { Text(stringResource(R.string.feature_assets_ui_show_archived)) },
                                            )
                                        }
                                        Box(Modifier.weight(1f))
                                        if (canWrite) {
                                            TextButton(onClick = {
                                                editingWallet =
                                                    WalletEdit(null, "", WalletColors.first())
                                            }) {
                                                Icon(
                                                    Icons.Rounded.Add,
                                                    contentDescription = null,
                                                    modifier = Modifier.size(dims.icon.medium)
                                                )
                                                Text(
                                                    stringResource(R.string.feature_assets_ui_new_wallet),
                                                    modifier = Modifier.padding(start = dims.spacing.xs)
                                                )
                                            }
                                        }
                                    }
                                }
                                if (holdings.isEmpty) {
                                    item(key = AssetsScreenItem.EMPTY.key) {
                                        AssetsEmptyState(onAdd = {
                                            onNavigate(
                                                AssetEditorKey()
                                            )
                                        })
                                    }
                                } else {
                                    holdings.wallets.forEach { section ->
                                        val isCollapsed = section.group.id in collapsed
                                        item(key = "wallet-${section.group.id}") {
                                            WalletHeader(
                                                section = section,
                                                collapsed = isCollapsed,
                                                onToggle = {
                                                    collapsed =
                                                        if (isCollapsed) collapsed - section.group.id else collapsed + section.group.id
                                                },
                                                onMore = { walletActions = section.group.id },
                                            )
                                        }
                                        if (!isCollapsed) {
                                            if (section.assets.isEmpty()) {
                                                item(key = "wallet-empty-${section.group.id}") {
                                                    Hint(
                                                        R.string.feature_assets_ui_wallet_empty
                                                    )
                                                }
                                            }
                                            assetRows(section.assets, holdings.shares, onNavigate, onDiscard, uiState.today, openActions)
                                        }
                                    }
                                    if (holdings.ungrouped.isNotEmpty()) {
                                        item(key = AssetsScreenItem.UNGROUPED.key) { SectionHeader(R.string.feature_assets_ui_ungrouped) }
                                        assetRows(holdings.ungrouped, holdings.shares, onNavigate, onDiscard, uiState.today, openActions)
                                    }
                                    if (holdings.sold.isNotEmpty()) {
                                        // Closed at first, like the web: sold holdings are history.
                                        item(key = AssetsScreenItem.SOLD.key) {
                                            SoldHeader(holdings.sold.size, holdings.soldRealized, soldOpen) { soldOpen = !soldOpen }
                                        }
                                        if (soldOpen) assetRows(holdings.sold, holdings.shares, onNavigate, onDiscard, onLongClick = openActions)
                                    }
                                    if (holdings.archived.isNotEmpty()) {
                                        item(key = AssetsScreenItem.ARCHIVED.key) { SectionHeader(R.string.feature_assets_ui_archived) }
                                        assetRows(holdings.archived, holdings.shares, onNavigate, onDiscard, onLongClick = openActions)
                                    }
                                }
                            }
                        }
                        BoxWithConstraints(Modifier.fillMaxSize()) {
                            if (holdings != null && !holdings.isEmpty && maxWidth >= dims.layout.twoColumnMinWidth) {
                                // Wide windows (a tablet in landscape): the totals and the portfolio
                                // chart beside the wallets and their holdings.
                                Row(Modifier.fillMaxSize()) {
                                    Column(
                                        Modifier
                                            .weight(1f)
                                            .fillMaxHeight()
                                            .verticalScroll(rememberScrollState())
                                            .padding(bottom = dims.layout.fabClearance),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                    ) {
                                        SummaryCard(holdings)
                                        uiState.portfolio?.let { trend ->
                                            PortfolioChartCard(
                                                trend,
                                                uiState.groups,
                                                total = holdings.total,
                                                modifier = Modifier.padding(bottom = dims.spacing.s),
                                                invested = uiState.invested,
                                            )
                                        }
                                    }
                                    LazyColumn(
                                        modifier = Modifier.weight(1f).fillMaxHeight(),
                                        contentPadding = PaddingValues(bottom = dims.layout.fabClearance),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                    ) { listContent(false) }
                                }
                            } else {
                                LazyColumn(
                                    modifier = Modifier.fillMaxSize(),
                                    contentPadding = PaddingValues(bottom = dims.layout.fabClearance),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                ) { listContent(true) }
                            }
                        }
                    }
                }
            }
        }
    }

    uiState.holdings?.all?.firstOrNull { it.id == holdingActions }?.let { asset ->
        val (up, down) = if (uiState.canReorderHoldings && canWrite) uiState.holdings.reorderOptions(asset) else false to false
        HoldingActionsSheet(asset, uiState.groups, holdingActionHandlers, { holdingActions = null }, canMoveUp = up, canMoveDown = down)
    }
    val wallets = uiState.holdings?.wallets.orEmpty()
    val actionsFor = wallets.firstOrNull { it.group.id == walletActions }?.group
    if (actionsFor != null) {
        WalletActionsSheet(
            group = actionsFor,
            onAddAsset = {
                walletActions = null
                onNavigate(AssetEditorKey(groupId = actionsFor.id))
            },
            onEdit = {
                walletActions = null
                editingWallet = WalletEdit(actionsFor.id, actionsFor.name, actionsFor.color)
            },
            onDelete = {
                walletActions = null
                deletingWallet = actionsFor.id
            },
            onDismiss = { walletActions = null },
            onMoveUp = { onMoveWallet(actionsFor.id, true) }.takeIf { wallets.firstOrNull()?.group?.id != actionsFor.id },
            onMoveDown = { onMoveWallet(actionsFor.id, false) }.takeIf { wallets.lastOrNull()?.group?.id != actionsFor.id },
        )
    }
    editingWallet?.let { edit ->
        WalletDialog(
            initial = edit,
            onSave = { name, color ->
                editingWallet = null
                onSaveWallet(edit.id, name, color)
            },
            onDismiss = { editingWallet = null },
        )
    }
    val deleting = uiState.holdings?.wallets?.firstOrNull { it.group.id == deletingWallet }?.group
    if (deleting != null) {
        SecuroAlertDialog(
            title = stringResource(R.string.feature_assets_ui_delete_wallet_title),
            confirmText = stringResource(R.string.feature_assets_ui_delete),
            onConfirm = {
                deletingWallet = null
                onDeleteWallet(deleting.id)
            },
            onDismiss = { deletingWallet = null },
            text = stringResource(R.string.feature_assets_ui_delete_wallet_body, deleting.name),
            dismissText = stringResource(R.string.feature_assets_ui_cancel),
            destructive = true,
        )
    }
}

/** This file's fixed list rows, by key. */
private enum class AssetsScreenItem(val key: String) {
    LOADING("loading"),
    SUMMARY("summary"),
    PORTFOLIO("portfolio"),
    CONTROLS("controls"),
    EMPTY("empty"),
    UNGROUPED("ungrouped"),
    SOLD("sold"),
    ARCHIVED("archived"),
}
