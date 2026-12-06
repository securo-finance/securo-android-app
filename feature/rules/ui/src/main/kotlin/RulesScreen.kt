package com.usesecuro.feature.rules.ui

import com.usesecuro.core.ui.network.shouldShow
import com.usesecuro.core.ui.network.LocalOfflineNotice
import androidx.activity.compose.BackHandler
import com.usesecuro.core.designsystem.component.emptyStateItem
import com.usesecuro.core.designsystem.theme.contentWidth
import com.usesecuro.core.designsystem.theme.wideContentWidth
import com.usesecuro.core.ui.pager.settleOnWholePage
import com.usesecuro.core.ui.workspace.LocalWorkspaceAccess
import com.usesecuro.core.designsystem.theme.dims
import com.usesecuro.core.ui.dialog.SecuroAlertDialog
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.ExperimentalMaterial3Api
import com.usesecuro.core.designsystem.component.SecuroExtendedFab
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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.usesecuro.core.designsystem.component.isExpandedWindow
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation3.runtime.NavKey
import com.usesecuro.core.designsystem.theme.SecuroTheme
import com.usesecuro.feature.rules.navigation.MatchRuleEditorKey
import com.usesecuro.feature.rules.navigation.RuleEditorKey
import com.usesecuro.feature.rules.repositoryapi.MatchRule
import com.usesecuro.feature.rules.repositoryapi.Rule
import com.usesecuro.feature.rules.ui.matching.HistoryPane
import com.usesecuro.feature.rules.ui.matching.MatchingSetActions
import com.usesecuro.feature.rules.ui.matching.MatchingUiState
import com.usesecuro.feature.rules.ui.matching.MatchingViewModel
import com.usesecuro.feature.rules.ui.matching.QueuePane
import com.usesecuro.feature.rules.ui.matching.SectionTitle
import com.usesecuro.feature.rules.ui.matching.editor.MatchDeleteDialog
import com.usesecuro.feature.rules.ui.matching.matchingSets
import com.usesecuro.feature.rules.ui.matching.ruleName
import kotlinx.coroutines.launch

@Composable
internal fun RulesRoute(
    onNavigate: (NavKey) -> Unit,
    modifier: Modifier = Modifier,
    onBack: (() -> Unit)? = null,
    viewModel: RulesViewModel = hiltViewModel(),
    matchingViewModel: MatchingViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val matching by matchingViewModel.uiState.collectAsStateWithLifecycle()
    // Which set the next matching export or import is for.
    var fileNode by rememberSaveable { mutableStateOf<String?>(null) }
    // The export the unencrypted-file warning is open for (SECURITY_PENDING #G); null while closed.
    var pendingExport by rememberSaveable { mutableStateOf<PendingExport?>(null) }
    val matchExportLauncher =
        rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
            val node = fileNode
            if (uri != null && node != null) matchingViewModel.export(node, uri.toString())
        }
    val matchImportLauncher =
        rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            val node = fileNode
            if (uri != null && node != null) matchingViewModel.pickImport(node, uri.toString())
        }
    val exportLauncher =
        rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
            uri?.let {
                viewModel.export(it.toString())
            }
        }
    val importLauncher =
        rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            uri?.let {
                viewModel.pickImport(it.toString())
            }
        }
    RulesScreen(
        uiState = uiState,
        actions = RulesActions(
            onFiltersChange = viewModel::onFiltersChange,
            onRefresh = { viewModel.refresh(showProgress = true) },
            onSetActive = viewModel::setActive,
            onToggleSelection = viewModel::toggleSelection,
            onClearSelection = viewModel::clearSelection,
            onSetSelectedActive = viewModel::setSelectedActive,
            onDeleteSelected = viewModel::deleteSelected,
            onApplyAll = viewModel::applyAll,
            onScanTransfers = viewModel::scanForTransfers,
            onExport = { pendingExport = PendingExport.RULES },
            onImport = {
                importLauncher.launch(
                    arrayOf(
                        "application/json",
                        "text/plain",
                        "application/octet-stream"
                    )
                )
            },
            onConfirmImport = viewModel::confirmImport,
            onCancelImport = viewModel::cancelImport,
            onLoadPacks = viewModel::loadPacks,
            onInstallPack = viewModel::installPack,
            onDismissMessage = viewModel::dismissMessage,
        ),
        onNavigate = onNavigate,
        onBack = onBack,
        modifier = modifier,
        matching = matching,
        matchingActions = MatchingActions(
            onRefreshSets = matchingViewModel::loadSets,
            onRefreshQueue = { matchingViewModel.loadQueue(showProgress = true) },
            onRefreshHistory = { matchingViewModel.loadHistory(showProgress = true) },
            onAccept = matchingViewModel::accept,
            onDecline = matchingViewModel::decline,
            onConfirmImport = matchingViewModel::confirmImport,
            onCancelImport = matchingViewModel::cancelImport,
            sets = MatchingSetActions(
                onOpen = { node, id -> onNavigate(MatchRuleEditorKey(node, id)) },
                onToggle = { rule -> matchingViewModel.setEnabled(rule, !rule.enabled) },
                onMove = matchingViewModel::move,
                onReset = matchingViewModel::reset,
                onDelete = matchingViewModel::delete,
                onExport = { node ->
                    fileNode = node
                    pendingExport = PendingExport.MATCHING
                },
                onImport = { node ->
                    fileNode = node
                    matchImportLauncher.launch(
                        arrayOf(
                            "application/json",
                            "text/plain",
                            "application/octet-stream"
                        )
                    )
                },
            ),
        ),
    )
    RulesExportWarning(
        pending = pendingExport,
        rulesExport = exportLauncher,
        matchExport = matchExportLauncher,
        onDismiss = { pendingExport = null },
    )
}

internal class MatchingActions(
    val onRefreshSets: () -> Unit = {},
    val onRefreshQueue: () -> Unit = {},
    val onRefreshHistory: () -> Unit = {},
    val onAccept: (String) -> Unit = {},
    val onDecline: (String) -> Unit = {},
    val onConfirmImport: () -> Unit = {},
    val onCancelImport: () -> Unit = {},
    val sets: MatchingSetActions = MatchingSetActions(),
)

/** The web's three tabs: configuration, work waiting, and what happened. */
internal enum class RulesTab { RULES, QUEUE, HISTORY }

internal class RulesActions(
    val onFiltersChange: (RuleFilters) -> Unit = {},
    val onRefresh: () -> Unit = {},
    val onSetActive: (Rule, Boolean) -> Unit = { _, _ -> },
    val onToggleSelection: (String) -> Unit = {},
    val onClearSelection: () -> Unit = {},
    val onSetSelectedActive: (Boolean) -> Unit = {},
    val onDeleteSelected: () -> Unit = {},
    val onApplyAll: () -> Unit = {},
    val onScanTransfers: () -> Unit = {},
    val onExport: () -> Unit = {},
    val onImport: () -> Unit = {},
    val onConfirmImport: () -> Unit = {},
    val onCancelImport: () -> Unit = {},
    val onLoadPacks: () -> Unit = {},
    val onInstallPack: (String, Boolean) -> Unit = { _, _ -> },
    val onDismissMessage: () -> Unit = {},
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun RulesScreen(
    uiState: RulesUiState,
    actions: RulesActions,
    onNavigate: (NavKey) -> Unit,
    modifier: Modifier = Modifier,
    onBack: (() -> Unit)? = null,
    matching: MatchingUiState = MatchingUiState(),
    matchingActions: MatchingActions = MatchingActions(),
) {
    val dims = MaterialTheme.dims
    val snackbarHostState = remember { SnackbarHostState() }
    // The tabs are pages: swiping the content moves between them, like tapping a tab.
    val pagerState = rememberPagerState { RulesTab.entries.size }
    val scope = rememberCoroutineScope()
    val tab = RulesTab.entries[pagerState.currentPage]
    var deletingMatch by remember { mutableStateOf<MatchRule?>(null) }
    val text = uiState.message?.let { messageText(it) } ?: uiState.errorDetail
    ?: uiState.error?.let { stringResource(it.messageRes) }
    // The banner says the server can't be reached; this screen says it only once per outage.
    val offlineNotice = LocalOfflineNotice.current
    val offlineText = stringResource(R.string.feature_rules_ui_error_offline)
    LaunchedEffect(text) {
        if (text != null) {
            if (offlineNotice.shouldShow(text, offlineText)) snackbarHostState.showSnackbar(text, SnackbarTone.Error)
            actions.onDismissMessage()
        }
    }
    val canWrite = LocalWorkspaceAccess.current.canWrite
    var confirmReapply by rememberSaveable { mutableStateOf(false) }
    var confirmBulkDelete by rememberSaveable { mutableStateOf(false) }
    // Back ends a selection first.
    BackHandler(enabled = uiState.isSelecting) { actions.onClearSelection() }
    var packsOpen by rememberSaveable { mutableStateOf(false) }
    var sheet by rememberSaveable { mutableStateOf<FilterSheet?>(null) }

    Scaffold(
        modifier = modifier,
        topBar = {
            RulesTopBar(
                tab = tab,
                uiState = uiState,
                actions = actions,
                onNavigate = onNavigate,
                onBack = onBack,
                onOpenPacks = { packsOpen = true },
                onReapply = { confirmReapply = true },
                onDeleteSelected = { confirmBulkDelete = true },
            )
        },
        floatingActionButton = {
            if (LocalWorkspaceAccess.current.canWrite) {
                if (tab == RulesTab.RULES && !uiState.isSelecting) SecuroExtendedFab(
                    onClick = { onNavigate(RuleEditorKey()) },
                    text = stringResource(R.string.feature_rules_ui_add),
                )
            }
        },
        snackbarHost = { SecuroSnackbarHost(snackbarHostState) },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            RulesTabs(
                tab,
                waiting = matching.suggestions?.size ?: 0,
                onSelect = {
                    actions.onClearSelection()
                    scope.launch { pagerState.animateScrollToPage(it.ordinal) }
                },
                enabled = !uiState.isSelecting,
            )
            HorizontalPager(
                state = pagerState,
                modifier = Modifier.fillMaxSize().settleOnWholePage(pagerState),
                // A selection keeps the Rules tab in place.
                userScrollEnabled = !uiState.isSelecting,
                key = { it }) { page ->
                when (RulesTab.entries[page]) {
                    RulesTab.QUEUE -> QueuePane(
                        matching,
                        uiState.names,
                        matchingActions.onRefreshQueue,
                        matchingActions.onAccept,
                        matchingActions.onDecline
                    )

                    RulesTab.HISTORY -> HistoryPane(matching, matchingActions.onRefreshHistory)
                    RulesTab.RULES -> Column(Modifier.fillMaxSize()) {
                        FilterRow(uiState, onOpen = { sheet = it })
                        SecuroPullToRefreshBox(
                            isRefreshing = uiState.isRefreshing,
                            onRefresh = {
                                actions.onRefresh()
                                matchingActions.onRefreshSets()
                            },
                            modifier = Modifier.fillMaxSize(),
                        ) {
                            val rules = uiState.rules
                            val twoColumns = isExpandedWindow()
                            LazyColumn(
                                modifier = Modifier.fillMaxSize(),
                                contentPadding = PaddingValues(bottom = dims.layout.fabClearance),
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                val hasSets = matching.sets.orEmpty().any { it.active }
                                // Always there, so the list doesn't open scrolled past it when the matching sets arrive.
                                item(key = RulesScreenItem.CATEGORIZATION.key) {
                                    SectionTitle(
                                        stringResource(R.string.feature_rules_ui_categorization),
                                        stringResource(R.string.feature_rules_ui_categorization_hint),
                                        if (twoColumns) Modifier.wideContentWidth() else Modifier.contentWidth()
                                    )
                                }
                                when {
                                    rules == null -> item(key = RulesScreenItem.LOADING.key) { RulesLoading(twoColumns) }
                                    rules.isEmpty() -> emptyStateItem(key = RulesScreenItem.EMPTY.key) {
                                        Column(
                                            Modifier.contentWidth().padding(dims.spacing.xxl),
                                            horizontalAlignment = Alignment.CenterHorizontally,
                                            verticalArrangement = Arrangement.spacedBy(dims.spacing.s)
                                        ) {
                                            Text(
                                                stringResource(if (uiState.filters.isFiltering) R.string.feature_rules_ui_no_match else R.string.feature_rules_ui_empty),
                                                style = MaterialTheme.typography.titleMedium,
                                            )
                                            if (!uiState.filters.isFiltering) {
                                                Text(
                                                    stringResource(R.string.feature_rules_ui_empty_body),
                                                    style = MaterialTheme.typography.bodyMedium,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                )
                                            }
                                        }
                                    }

                                    // Rows, or cards two to a line on wide windows.
                                    else -> ruleItems(rules, twoColumns) { rule, cardModifier, card ->
                                        RuleRow(
                                            rule = rule,
                                            modifier = cardModifier,
                                            card = card,
                                            names = uiState.names,
                                            enabled = !uiState.isWorking,
                                            onClick = {
                                                if (uiState.isSelecting) actions.onToggleSelection(
                                                    rule.id
                                                ) else onNavigate(RuleEditorKey(rule.id))
                                            },
                                            onToggle = { actions.onSetActive(rule, !rule.isActive) }.takeIf { canWrite },
                                            selecting = uiState.isSelecting,
                                            selected = rule.id in uiState.selected,
                                            onLongClick = { actions.onToggleSelection(rule.id) }.takeIf { canWrite },
                                        )
                                    }
                                }
                                if (hasSets) {
                                    matchingSets(
                                        sets = matching.sets.orEmpty(),
                                        names = uiState.names,
                                        working = matching.isWorking,
                                        actions = MatchingSetActions(
                                            onOpen = matchingActions.sets.onOpen,
                                            onToggle = matchingActions.sets.onToggle,
                                            onMove = matchingActions.sets.onMove,
                                            onReset = matchingActions.sets.onReset,
                                            onDelete = { deletingMatch = it },
                                            onExport = matchingActions.sets.onExport,
                                            onImport = matchingActions.sets.onImport,
                                        ),
                                        wide = twoColumns,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    deletingMatch?.let { rule ->
        MatchDeleteDialog(ruleName(rule), onConfirm = {
            deletingMatch = null
            matchingActions.sets.onDelete(rule)
        }, onDismiss = { deletingMatch = null })
    }
    matching.pendingImport?.let { pending ->
        SecuroAlertDialog(
            title = stringResource(R.string.feature_rules_ui_match_import_title),
            confirmText = stringResource(R.string.feature_rules_ui_import_confirm),
            onConfirm = matchingActions.onConfirmImport,
            onDismiss = matchingActions.onCancelImport,
            dismissText = stringResource(R.string.feature_rules_ui_cancel),
            destructive = true,
            content = {
                Column(verticalArrangement = Arrangement.spacedBy(dims.spacing.s)) {
                    Text(
                        pluralStringResource(
                            R.plurals.feature_rules_ui_import_body,
                            pending.ruleCount,
                            pending.fileName,
                            pending.ruleCount
                        )
                    )
                    Text(
                        stringResource(R.string.feature_rules_ui_match_import_warning),
                        color = SecuroTheme.extendedColors.warning,
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
            },
        )
    }

    val chosen = uiState.selected.size
    if (confirmBulkDelete && chosen > 0) {
        // One rule gets the editor's wording, with its name.
        val single = uiState.all.singleOrNull { it.id in uiState.selected }?.takeIf { chosen == 1 }
        SecuroAlertDialog(
            title = if (single != null) {
                stringResource(R.string.feature_rules_ui_delete_title)
            } else {
                pluralStringResource(R.plurals.feature_rules_ui_bulk_delete_title, chosen, chosen)
            },
            confirmText = stringResource(R.string.feature_rules_ui_delete),
            onConfirm = {
                confirmBulkDelete = false
                actions.onDeleteSelected()
            },
            onDismiss = { confirmBulkDelete = false },
            text = if (single != null) {
                stringResource(R.string.feature_rules_ui_delete_body, single.name)
            } else {
                stringResource(R.string.feature_rules_ui_bulk_delete_body)
            },
            dismissText = stringResource(R.string.feature_rules_ui_cancel),
            destructive = true,
        )
    }
    if (confirmReapply) {
        SecuroAlertDialog(
            title = stringResource(R.string.feature_rules_ui_reapply),
            confirmText = stringResource(R.string.feature_rules_ui_reapply),
            onConfirm = {
                confirmReapply = false
                actions.onApplyAll()
            },
            onDismiss = { confirmReapply = false },
            text = stringResource(R.string.feature_rules_ui_reapply_body),
            dismissText = stringResource(R.string.feature_rules_ui_cancel),
        )
    }
    uiState.pendingImport?.let { pending ->
        SecuroAlertDialog(
            title = stringResource(R.string.feature_rules_ui_import_title),
            confirmText = stringResource(R.string.feature_rules_ui_import_confirm),
            onConfirm = actions.onConfirmImport,
            onDismiss = actions.onCancelImport,
            dismissText = stringResource(R.string.feature_rules_ui_cancel),
            destructive = true,
            content = {
                Column(verticalArrangement = Arrangement.spacedBy(dims.spacing.s)) {
                    Text(
                        pluralStringResource(
                            R.plurals.feature_rules_ui_import_body,
                            pending.ruleCount,
                            pending.fileName,
                            pending.ruleCount
                        )
                    )
                    Text(
                        stringResource(R.string.feature_rules_ui_import_warning),
                        color = SecuroTheme.extendedColors.warning,
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
            },
        )
    }
    if (packsOpen) {
        PacksSheet(
            packs = uiState.packs,
            working = uiState.isWorking,
            onInstall = actions.onInstallPack,
            onDismiss = { packsOpen = false })
    }
    sheet?.let { open -> RulesFilterSheet(open, uiState, actions, onDismiss = { sheet = null }) }
}

/** This file's fixed list rows, by key. */
private enum class RulesScreenItem(val key: String) {
    CATEGORIZATION("categorization"),
    LOADING("loading"),
    EMPTY("empty"),
}
