package com.usesecuro.feature.assets.ui

import com.usesecuro.core.ui.progress.WorkingBar
import androidx.compose.foundation.layout.Box
import com.usesecuro.core.designsystem.theme.MovingItem
import com.usesecuro.core.ui.network.shouldShow
import com.usesecuro.core.ui.network.LocalOfflineNotice
import androidx.compose.foundation.layout.BoxWithConstraints
import com.usesecuro.core.designsystem.component.emptyStateItem
import androidx.compose.foundation.lazy.LazyListScope
import com.usesecuro.core.ui.pager.settleOnWholePage
import com.usesecuro.core.ui.workspace.LocalWorkspaceAccess
import androidx.compose.material3.MaterialTheme
import com.usesecuro.core.designsystem.theme.dims
import com.usesecuro.core.ui.dialog.SecuroAlertDialog
import com.usesecuro.feature.assets.repositoryapi.Asset
import com.usesecuro.core.ui.topbar.SecuroTopAppBar
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import com.usesecuro.core.ui.fab.closesFabMenuOnOutsideTap
import com.usesecuro.core.ui.fab.rememberExpandableFabState
import androidx.compose.material3.ExperimentalMaterial3Api
import com.usesecuro.core.designsystem.component.SecuroExtendedFab
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Scaffold
import com.usesecuro.core.ui.snackbar.SecuroSnackbarHost
import com.usesecuro.core.ui.snackbar.SnackbarTone
import com.usesecuro.core.ui.snackbar.showSnackbar
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import com.usesecuro.core.ui.refresh.SecuroPullToRefreshBox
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
import com.usesecuro.feature.assets.ui.portfolio.PortfolioChartPlaceholder
import com.usesecuro.feature.assets.ui.shared.WalletDialog
import com.usesecuro.feature.assets.ui.shared.WalletEdit
import com.usesecuro.feature.assets.ui.trades.TradesPane
import com.usesecuro.feature.assets.ui.performance.PerformanceRoute
import com.usesecuro.feature.assets.ui.trades.TradesUiState
import com.usesecuro.feature.assets.ui.trades.TradesViewModel
import kotlinx.coroutines.launch
import com.usesecuro.core.designsystem.icon.SecuroIcons
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.graphics.vector.ImageVector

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
        onUndoArchive = viewModel::undoArchive,
        onArchivedMoveShown = viewModel::archivedMoveShown,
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
    onUndoArchive: (assetId: String) -> Unit = {},
    onArchivedMoveShown: (ArchivedMove) -> Unit = {},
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
            if (offlineNotice.shouldShow(errorText, offlineText)) snackbarHostState.showSnackbar(errorText, SnackbarTone.Error)
            onDismissError()
        }
    }
    val tradeError =
        tradesState.errorDetail ?: tradesState.error?.let { stringResource(it.messageRes) }
    LaunchedEffect(tradeError) {
        if (tradeError != null) {
            if (offlineNotice.shouldShow(tradeError, offlineText)) snackbarHostState.showSnackbar(tradeError, SnackbarTone.Error)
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
    ArchivedMoveMessage(uiState.archivedMove, snackbarHostState, onUndoArchive, onArchivedMoveShown)
    // The tabs are pages: swiping the content moves between them, like tapping a tab.
    val pagerState = rememberPagerState { AssetsTab.entries.size }
    val scope = rememberCoroutineScope()
    val tab = AssetsTab.entries[pagerState.currentPage]
    var collapsed by rememberSaveable { mutableStateOf(emptyList<String>()) }
    var walletActions by rememberSaveable { mutableStateOf<String?>(null) }
    // A failed move closes the wallet's menu, so its message shows instead of hiding behind it.
    LaunchedEffect(uiState.error) { if (uiState.error != null) walletActions = null }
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
                    // Viewers have no FAB menu: the import screen shows them the past imports, read only.
                    if (!canWrite) {
                        IconButton(onClick = { onNavigate(AssetImportKey) }) {
                            Icon(
                                ImageVector.vectorResource(SecuroIcons.Import),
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
        snackbarHost = { SecuroSnackbarHost(snackbarHostState) },
    ) { padding ->
        // "Refresh all prices" runs from the FAB menu; the line over the tabs' top edge shows it working
        // and takes no room, so nothing in the bar or the list moves while it runs.
        Box(Modifier.fillMaxSize().padding(padding)) {
            Column(Modifier.fillMaxSize()) {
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
                        SecuroPullToRefreshBox(
                            isRefreshing = uiState.isRefreshing,
                            onRefresh = onRefresh,
                            modifier = Modifier.fillMaxSize()
                        ) {
                            val holdings = uiState.holdings
                            val controls: @Composable (fillWidth: Boolean) -> Unit = { fillWidth ->
                                HoldingsControls(
                                    showArchivedChip = uiState.offersArchived,
                                    showArchived = uiState.showArchived,
                                    onShowArchived = onShowArchived,
                                    onNewWallet = { editingWallet = WalletEdit(null, "", WalletColors.first()) }.takeIf { canWrite },
                                    fillWidth = fillWidth,
                                )
                            }
                            // The list's rows, under the cards.
                            val listContent: LazyListScope.() -> Unit = {
                                if (holdings == null) {
                                    item(key = AssetsScreenItem.LOADING.key) { ShimmerList() }
                                } else {
                                    item(key = AssetsScreenItem.SUMMARY.key) { MovingItem { SummaryCard(holdings) } }
                                    val trend = uiState.portfolio
                                    if (trend != null) {
                                        item(key = AssetsScreenItem.PORTFOLIO.key) {
                                            MovingItem {
                                                PortfolioChartCard(
                                                    trend,
                                                    uiState.groups,
                                                    total = holdings.total,
                                                    modifier = Modifier.padding(bottom = dims.spacing.s),
                                                    invested = uiState.invested,
                                                )
                                            }
                                        }
                                    } else if (!uiState.portfolioTried) {
                                        item(key = AssetsScreenItem.PORTFOLIO.key) {
                                            MovingItem { PortfolioChartPlaceholder(Modifier.padding(bottom = dims.spacing.s)) }
                                        }
                                    }
                                    item(key = AssetsScreenItem.CONTROLS.key) { MovingItem { controls(false) } }
                                    if (holdings.isEmpty) {
                                        emptyStateItem(key = AssetsScreenItem.EMPTY.key) {
                                            AssetsEmptyState(onAdd = {
                                                onNavigate(
                                                    AssetEditorKey()
                                                )
                                            })
                                        }
                                    } else {
                                        holdings.wallets.forEach { section ->
                                            val isCollapsed = section.group.id in collapsed
                                            item(key = "wallet-${section.group.id}") { MovingItem {
                                                WalletHeader(
                                                    section = section,
                                                    collapsed = isCollapsed,
                                                    onToggle = {
                                                        collapsed =
                                                            if (isCollapsed) collapsed - section.group.id else collapsed + section.group.id
                                                    },
                                                    onMore = { walletActions = section.group.id },
                                                )
                                            } }
                                            if (!isCollapsed) {
                                                if (section.assets.isEmpty()) {
                                                    item(key = "wallet-empty-${section.group.id}") {
                                                        MovingItem { Hint(R.string.feature_assets_ui_wallet_empty) }
                                                    }
                                                }
                                                assetRows(section.assets, holdings.shares, onNavigate, onDiscard, uiState.today, openActions)
                                            }
                                        }
                                        if (holdings.ungrouped.isNotEmpty()) {
                                            item(key = AssetsScreenItem.UNGROUPED.key) { MovingItem { SectionHeader(R.string.feature_assets_ui_ungrouped) } }
                                            assetRows(holdings.ungrouped, holdings.shares, onNavigate, onDiscard, uiState.today, openActions)
                                        }
                                        if (holdings.sold.isNotEmpty()) {
                                            // Closed at first, like the web: sold holdings are history.
                                            item(key = AssetsScreenItem.SOLD.key) {
                                                MovingItem { SoldHeader(holdings.sold.size, holdings.soldRealized, soldOpen, onToggle = { soldOpen = !soldOpen }) }
                                            }
                                            if (soldOpen) assetRows(holdings.sold, holdings.shares, onNavigate, onDiscard, onLongClick = openActions)
                                        }
                                        if (holdings.archived.isNotEmpty()) {
                                            item(key = AssetsScreenItem.ARCHIVED.key) { MovingItem { SectionHeader(R.string.feature_assets_ui_archived) } }
                                            assetRows(holdings.archived, holdings.shares, onNavigate, onDiscard, onLongClick = openActions)
                                        }
                                    }
                                }
                            }
                            BoxWithConstraints(Modifier.fillMaxSize()) {
                                // Also while the holdings load, so the page doesn't switch layouts when they arrive.
                                if (holdings?.isEmpty != true && maxWidth >= dims.layout.twoColumnMinWidth) {
                                    // Wide windows (a tablet in landscape): the cards across the width, then
                                    // square-like tiles under each wallet.
                                    HoldingsGrid(
                                        uiState,
                                        holdings,
                                        collapsed,
                                        soldOpen,
                                        HoldingsGridActions(
                                            onNavigate = onNavigate,
                                            onDiscard = onDiscard,
                                            onToggleWallet = { id -> collapsed = if (id in collapsed) collapsed - id else collapsed + id },
                                            onWalletMore = { walletActions = it },
                                            onToggleSold = { soldOpen = !soldOpen },
                                            onLongClick = openActions,
                                        ),
                                        controls,
                                    )
                                } else {
                                    LazyColumn(
                                        modifier = Modifier.fillMaxSize(),
                                        contentPadding = PaddingValues(bottom = dims.layout.fabClearance),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                    ) { listContent() }
                                }
                            }
                        }
                    }
                }
            }
            WorkingBar(uiState.refreshingAllPrices, Modifier.align(Alignment.TopCenter))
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
            onMoveUp = { onMoveWallet(actionsFor.id, true) }
                .takeIf { !uiState.walletOrderUnsupported && wallets.firstOrNull()?.group?.id != actionsFor.id },
            onMoveDown = { onMoveWallet(actionsFor.id, false) }
                .takeIf { !uiState.walletOrderUnsupported && wallets.lastOrNull()?.group?.id != actionsFor.id },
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
