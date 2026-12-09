package com.usesecuro.feature.categories.ui

import com.usesecuro.core.designsystem.theme.MovingCell
import com.usesecuro.core.ui.transition.ContainerTransform
import com.usesecuro.core.ui.transition.containerTransformSource
import androidx.compose.ui.res.painterResource
import com.usesecuro.core.designsystem.icon.SecuroIcons
import com.usesecuro.core.designsystem.component.COMPACT_TILE_RATIO
import com.usesecuro.core.designsystem.component.ShimmerTiles
import com.usesecuro.core.ui.network.shouldShow
import com.usesecuro.core.ui.network.LocalOfflineNotice
import com.usesecuro.core.ui.fab.rememberExpandableFabState
import com.usesecuro.core.ui.state.EmptyState
import com.usesecuro.core.designsystem.component.emptyStateItem
import com.usesecuro.core.ui.fab.closesFabMenuOnOutsideTap
import com.usesecuro.core.designsystem.component.filterRowArrangement
import androidx.compose.foundation.layout.fillMaxWidth
import com.usesecuro.core.designsystem.component.listSidePadding
import com.usesecuro.core.designsystem.component.listColumns
import com.usesecuro.core.designsystem.component.fullLineItem
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import com.usesecuro.core.ui.workspace.LocalWorkspaceAccess
import com.usesecuro.core.designsystem.theme.dims
import com.usesecuro.core.ui.dialog.SecuroAlertDialog
import com.usesecuro.core.ui.topbar.SecuroTopAppBar
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CreateNewFolder
import androidx.compose.material.icons.rounded.Sell
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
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
import androidx.compose.foundation.layout.Box
import androidx.compose.ui.unit.dp
import com.usesecuro.core.designsystem.component.edgeToEdgeItem
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.ui.res.stringResource
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation3.runtime.NavKey
import com.usesecuro.core.designsystem.component.ShimmerList
import com.usesecuro.core.ui.category.DEFAULT_GROUP_ICON
import com.usesecuro.core.ui.fab.ExpandableFab
import com.usesecuro.core.ui.fab.FabAction
import com.usesecuro.feature.categories.navigation.CategoryEditorKey
import com.usesecuro.feature.categories.repositoryapi.CategoryGroupDraft
import com.usesecuro.feature.categories.repositoryapi.isFeeCategory
import kotlinx.coroutines.launch

@Composable
internal fun CategoriesRoute(
    onNavigate: (NavKey) -> Unit,
    modifier: Modifier = Modifier,
    onBack: (() -> Unit)? = null,
    viewModel: CategoriesViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    CategoriesScreen(
        uiState = uiState,
        onRefresh = { viewModel.refresh(showProgress = true) },
        onShowHidden = viewModel::setShowHidden,
        onSaveGroup = viewModel::saveGroup,
        onSetGroupHidden = viewModel::setGroupHidden,
        onDeleteGroup = viewModel::deleteGroup,
        onDismissError = viewModel::dismissError,
        onNavigate = onNavigate,
        onBack = onBack,
        modifier = modifier,
    )
}

/** A group being created ([id] `null`) or edited. */
internal data class GroupEdit(
    val id: String?,
    val name: String,
    val icon: String,
    val color: String
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun CategoriesScreen(
    uiState: CategoriesUiState,
    onRefresh: () -> Unit,
    onShowHidden: (Boolean) -> Unit,
    onSaveGroup: (String?, CategoryGroupDraft) -> Unit,
    onSetGroupHidden: (String, Boolean) -> Unit,
    onDeleteGroup: (String) -> Unit,
    onDismissError: () -> Unit,
    onNavigate: (NavKey) -> Unit,
    modifier: Modifier = Modifier,
    onBack: (() -> Unit)? = null,
) {
    val dims = MaterialTheme.dims
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val lockedText = stringResource(R.string.feature_categories_ui_fee_locked)
    val errorText = uiState.errorDetail ?: uiState.error?.let { stringResource(it.messageRes) }
    // The banner says the server can't be reached; this screen says it only once per outage.
    val offlineNotice = LocalOfflineNotice.current
    val offlineText = stringResource(R.string.feature_categories_ui_error_offline)
    LaunchedEffect(errorText) {
        if (errorText != null) {
            if (offlineNotice.shouldShow(errorText, offlineText)) snackbarHostState.showSnackbar(errorText, SnackbarTone.Error)
            onDismissError()
        }
    }
    var collapsed by rememberSaveable { mutableStateOf(emptyList<String>()) }
    var groupActions by rememberSaveable { mutableStateOf<String?>(null) }
    var editingGroup by remember { mutableStateOf<GroupEdit?>(null) }
    var deletingGroup by rememberSaveable { mutableStateOf<String?>(null) }

    // A tap outside the open FAB menu closes it.
    val fabState = rememberExpandableFabState()
    Scaffold(
        modifier = modifier.closesFabMenuOnOutsideTap(fabState),
        topBar = {
            SecuroTopAppBar(
                title = stringResource(R.string.feature_categories_ui_title),
                onBack = onBack
            )
        },
        floatingActionButton = {
            if (LocalWorkspaceAccess.current.canWrite) {
                val newGroup = stringResource(R.string.feature_categories_ui_new_group)
                val addCategory = stringResource(R.string.feature_categories_ui_add)
                ExpandableFab(
                    state = fabState,
                    actions = listOf(
                        FabAction(Icons.Rounded.CreateNewFolder, newGroup) {
                            editingGroup =
                                GroupEdit(null, "", DEFAULT_GROUP_ICON, CategoryColors.last())
                        },
                        FabAction(
                            Icons.Rounded.Sell,
                            addCategory
                        ) { onNavigate(CategoryEditorKey()) },
                    ),
                )
            }
        },
        snackbarHost = { SecuroSnackbarHost(snackbarHostState) },
    ) { padding ->
        SecuroPullToRefreshBox(
            isRefreshing = uiState.isRefreshing,
            onRefresh = onRefresh,
            modifier = Modifier.fillMaxSize().padding(padding)
        ) {
            val sections = uiState.sections
            // Each group's heading across the width, its categories under it: rows on phones,
            // square-like cards in as many columns as fit on wide windows.
            BoxWithConstraints(Modifier.fillMaxSize()) {
                val tiles = dims.listColumns(maxWidth) > 1
                val side = if (tiles) dims.spacing.l else dims.listSidePadding(maxWidth, columns = 1)
                val gap = if (tiles) dims.spacing.m else 0.dp
                // A line across: on wide windows drawn over the grid's side padding, so the headings
                // (which pad themselves like a list's) line up with the cards.
                val line: LazyGridScope.(String, @Composable () -> Unit) -> Unit = { key, content ->
                    // Headings move with the rows, so collapsing a group slides the ones below up.
                    if (tiles) edgeToEdgeItem(key, side, moving = true, content) else fullLineItem(key = key, moving = true, content = content)
                }
                LazyVerticalGrid(
                    columns = if (tiles) GridCells.Adaptive(dims.layout.tileMinWidth) else GridCells.Fixed(1),
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(
                        start = side,
                        top = if (tiles) dims.spacing.s else 0.dp,
                        end = side,
                        bottom = dims.layout.fabClearance
                    ),
                    horizontalArrangement = Arrangement.spacedBy(gap),
                    verticalArrangement = Arrangement.spacedBy(gap),
                ) {
                    if (sections == null) {
                        fullLineItem(key = CategoriesScreenItem.LOADING.key) {
                            if (tiles) ShimmerTiles(Modifier.padding(top = dims.spacing.s), sections = 2, rows = 1, heightRatio = COMPACT_TILE_RATIO) else ShimmerList()
                        }
                    } else {
                        // Nothing hidden: the chip would do nothing, so it isn't offered.
                        if (uiState.hasHidden || uiState.showHidden) line(CategoriesScreenItem.CONTROLS.key) {
                            Row(
                                Modifier.fillMaxWidth().padding(
                                    horizontal = dims.spacing.l,
                                    vertical = dims.spacing.xs
                                ),
                                // Centered on wide windows, like every filter row.
                                horizontalArrangement = filterRowArrangement(dims.spacing.s),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                FilterChip(
                                    selected = uiState.showHidden,
                                    onClick = { onShowHidden(!uiState.showHidden) },
                                    label = { Text(stringResource(R.string.feature_categories_ui_show_hidden)) },
                                )
                            }
                        }
                        if (sections.all { it.categories.isEmpty() } && sections.none { it.group != null }) {
                            emptyStateItem(key = CategoriesScreenItem.EMPTY.key, pageHeight = maxHeight) {
                                EmptyState(
                                    stringResource(R.string.feature_categories_ui_empty),
                                    Modifier.fillMaxWidth().padding(dims.spacing.xxl),
                                    icon = painterResource(SecuroIcons.Categories),
                                )
                            }
                        }
                        sections.forEach { section ->
                            val key = section.group?.id ?: UNGROUPED
                            val isCollapsed = key in collapsed
                            line("header-$key") {
                                SectionHeader(
                                    section = section,
                                    collapsed = isCollapsed,
                                    onToggle = {
                                        collapsed =
                                            if (isCollapsed) collapsed - key else collapsed + key
                                    },
                                    onMore = section.group?.let { group ->
                                        {
                                            groupActions = group.id
                                        }
                                    },
                                )
                            }
                            if (!isCollapsed) {
                                if (section.categories.isEmpty()) {
                                    line("empty-$key") {
                                        Text(
                                            stringResource(R.string.feature_categories_ui_group_empty),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.fillMaxWidth().padding(
                                                start = dims.spacing.huge,
                                                top = dims.spacing.xs,
                                                bottom = dims.spacing.s
                                            ),
                                        )
                                    }
                                }
                                items(section.categories, key = { it.id }) { category ->
                                    // "Taxes & Fees" holds the transaction fees the app records: it can't be changed here.
                                    val locked = category.isFeeCategory && uiState.lockFeeCategory
                                    val onClick = {
                                        if (locked) {
                                            scope.launch { snackbarHostState.showSnackbar(lockedText) }
                                        } else {
                                            onNavigate(CategoryEditorKey(category.id))
                                        }
                                    }
                                    MovingCell {
                                    if (tiles) {
                                        CategoryTile(category, locked = locked, onClick = { onClick() })
                                    } else {
                                        // Centered at the content width, like the list it replaced.
                                        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
                                            // The category's editor grows out of its row; a locked one only explains why.
                                            CategoryRow(
                                                category,
                                                locked = locked,
                                                onClick = { onClick() },
                                                modifier = containerTransformSource(ContainerTransform.category(category.id), enabled = !locked),
                                            )
                                        }
                                    }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    val actionsFor = uiState.groups.firstOrNull { it.id == groupActions }
    if (actionsFor != null) {
        GroupActionsSheet(
            group = actionsFor,
            onAddCategory = {
                groupActions = null
                onNavigate(CategoryEditorKey(groupId = actionsFor.id))
            },
            onEdit = {
                groupActions = null
                editingGroup =
                    GroupEdit(actionsFor.id, actionsFor.name, actionsFor.icon, actionsFor.color)
            },
            onToggleHidden = {
                groupActions = null
                onSetGroupHidden(actionsFor.id, !actionsFor.isHidden)
            },
            onDelete = {
                groupActions = null
                deletingGroup = actionsFor.id
            },
            onDismiss = { groupActions = null },
        )
    }
    editingGroup?.let { edit ->
        GroupDialog(
            initial = edit,
            onSave = { draft ->
                editingGroup = null
                onSaveGroup(edit.id, draft)
            },
            onDismiss = { editingGroup = null },
        )
    }
    val deleting = uiState.groups.firstOrNull { it.id == deletingGroup }
    if (deleting != null) {
        SecuroAlertDialog(
            title = stringResource(R.string.feature_categories_ui_delete_group_title),
            confirmText = stringResource(R.string.feature_categories_ui_delete),
            onConfirm = {
                deletingGroup = null
                onDeleteGroup(deleting.id)
            },
            onDismiss = { deletingGroup = null },
            text = stringResource(R.string.feature_categories_ui_delete_group_body, deleting.name),
            dismissText = stringResource(R.string.feature_categories_ui_cancel),
            destructive = true,
        )
    }
}

internal const val UNGROUPED = "ungrouped"

/** This file's fixed list rows, by key. */
private enum class CategoriesScreenItem(val key: String) {
    LOADING("loading"),
    CONTROLS("controls"),
    EMPTY("empty"),
}
