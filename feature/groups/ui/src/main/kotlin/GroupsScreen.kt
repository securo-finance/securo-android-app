package com.usesecuro.feature.groups.ui

import com.usesecuro.core.ui.transition.ContainerTransform
import com.usesecuro.core.ui.transition.containerTransformSource
import com.usesecuro.core.designsystem.theme.listItemMotion
import com.usesecuro.core.designsystem.component.COMPACT_TILE_RATIO
import com.usesecuro.core.designsystem.component.ShimmerListOrTiles
import com.usesecuro.core.ui.network.shouldShow
import com.usesecuro.core.ui.network.LocalOfflineNotice
import com.usesecuro.feature.groups.navigation.GroupSearchKey
import com.usesecuro.core.designsystem.component.emptyStateItem
import androidx.compose.material3.Tab
import androidx.compose.material3.PrimaryTabRow
import com.usesecuro.core.ui.pager.settleOnWholePage
import kotlinx.coroutines.launch
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.pager.HorizontalPager
import com.usesecuro.core.designsystem.theme.contentWidth
import com.usesecuro.core.ui.workspace.LocalWorkspaceAccess
import com.usesecuro.core.designsystem.theme.dims
import com.usesecuro.core.ui.badge.StatusBadge
import com.usesecuro.core.ui.topbar.SecuroTopAppBar
import com.usesecuro.core.designsystem.theme.AVATAR_ICON_RATIO
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.ExperimentalMaterial3Api
import com.usesecuro.core.designsystem.component.SecuroExtendedFab
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation3.runtime.NavKey
import com.usesecuro.core.designsystem.component.ShimmerList
import com.usesecuro.core.designsystem.theme.SecuroTheme
import com.usesecuro.core.ui.category.parseCategoryColor
import com.usesecuro.feature.groups.navigation.GroupDetailKey
import com.usesecuro.feature.groups.navigation.GroupEditorKey
import com.usesecuro.feature.groups.repositoryapi.GroupKind
import com.usesecuro.feature.groups.repositoryapi.GroupsError
import com.usesecuro.feature.groups.repositoryapi.SplitGroup

@Composable
internal fun GroupsRoute(
    onNavigate: (NavKey) -> Unit,
    modifier: Modifier = Modifier,
    onBack: (() -> Unit)? = null,
    viewModel: GroupsViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    GroupsScreen(
        uiState,
        viewModel::selectFilter,
        { viewModel.refresh(showProgress = true) },
        viewModel::dismissError,
        onNavigate,
        modifier,
        onBack
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun GroupsScreen(
    uiState: GroupsUiState,
    onSelectFilter: (GroupFilter) -> Unit,
    onRefresh: () -> Unit,
    onDismissError: () -> Unit,
    onNavigate: (NavKey) -> Unit,
    modifier: Modifier = Modifier,
    onBack: (() -> Unit)? = null,
) {
    val dims = MaterialTheme.dims
    val snackbarHostState = remember { SnackbarHostState() }
    val errorText = uiState.error?.let { stringResource(it.messageRes) }
    // The banner says the server can't be reached; this screen says it only once per outage.
    val offlineNotice = LocalOfflineNotice.current
    val offlineText = stringResource(R.string.feature_groups_ui_error_offline)
    LaunchedEffect(errorText) {
        if (errorText != null) {
            if (offlineNotice.shouldShow(errorText, offlineText)) snackbarHostState.showSnackbar(errorText, SnackbarTone.Error)
            onDismissError()
        }
    }
    Scaffold(
        modifier = modifier,
        topBar = {
            SecuroTopAppBar(
                title = stringResource(R.string.feature_groups_ui_title),
                onBack = onBack,
                actions = {
                    IconButton(onClick = { onNavigate(GroupSearchKey) }) {
                        Icon(
                            Icons.Rounded.Search,
                            stringResource(R.string.feature_groups_ui_search)
                        )
                    }
                },
            )
        },
        floatingActionButton = {
            if (LocalWorkspaceAccess.current.canWrite) {
                SecuroExtendedFab(
                    onClick = { onNavigate(GroupEditorKey()) },
                    text = stringResource(R.string.feature_groups_ui_add),
                )
            }
        },
        snackbarHost = { SecuroSnackbarHost(snackbarHostState) },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            // The tabs are pages: swiping the list moves between them, like tapping a tab.
            val pagerState =
                rememberPagerState(initialPage = uiState.filter.ordinal) { GroupFilter.entries.size }
            val scope = rememberCoroutineScope()
            val latestOnSelectFilter by rememberUpdatedState(onSelectFilter)
            // A settled page selects its tab (which filters the list).
            LaunchedEffect(pagerState) {
                snapshotFlow { pagerState.settledPage }.collect { latestOnSelectFilter(GroupFilter.entries[it]) }
            }
            // The tab changed elsewhere (restored state): the pager follows.
            LaunchedEffect(uiState.filter) {
                if (!pagerState.isScrollInProgress && pagerState.settledPage != uiState.filter.ordinal) {
                    pagerState.animateScrollToPage(uiState.filter.ordinal)
                }
            }
            PrimaryTabRow(selectedTabIndex = pagerState.currentPage) {
                GroupFilter.entries.forEach { filter ->
                    Tab(
                        selected = pagerState.currentPage == filter.ordinal,
                        // Unselected labels in onSurfaceVariant, as Material 3 specifies: only the selected one takes the accent.
                        unselectedContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        onClick = { scope.launch { pagerState.animateScrollToPage(filter.ordinal) } },
                        text = { Text(stringResource(filter.labelRes), maxLines = 1) },
                    )
                }
            }
            HorizontalPager(
                state = pagerState,
                modifier = Modifier
                    .fillMaxSize()
                    .settleOnWholePage(pagerState),
                key = { it },
            ) { page ->
                // Only the selected tab's page has its groups; the others shimmer until the swipe settles.
                if (page != uiState.filter.ordinal) {
                    ShimmerListOrTiles(heightRatio = COMPACT_TILE_RATIO, headings = false)
                } else {
                    SecuroPullToRefreshBox(
                        isRefreshing = uiState.isRefreshing,
                        onRefresh = onRefresh,
                        modifier = Modifier.fillMaxSize()
                    ) {
                        val groups = uiState.groups
                        // Nothing yet: the icon and what groups are for.
                        val empty: @Composable () -> Unit = {
                        Column(
                            Modifier.contentWidth().padding(
                                horizontal = dims.spacing.l,
                                vertical = dims.spacing.xxxl
                            ),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(dims.spacing.s)
                        ) {
                            Icon(
                                Icons.Rounded.Groups,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(dims.avatar.large)
                            )
                            Text(
                                stringResource(R.string.feature_groups_ui_empty_title),
                                style = MaterialTheme.typography.titleMedium
                            )
                            Text(
                                stringResource(R.string.feature_groups_ui_empty_body),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        }
                        BoxWithConstraints(Modifier.fillMaxSize()) {
                            // Wide windows (a tablet in landscape): square-like cards, the message centered.
                            if (maxWidth >= dims.layout.twoColumnMinWidth) {
                                if (groups == null) {
                                    ShimmerListOrTiles(heightRatio = COMPACT_TILE_RATIO, headings = false)
                                } else {
                                    GroupsGrid(groups, maxHeight, onOpen = { onNavigate(GroupDetailKey(it.id)) }, empty = empty)
                                }
                                return@BoxWithConstraints
                            }
                        LazyColumn(
                            modifier = Modifier.fillMaxSize(),
                            // Room between the tabs and the first group.
                            contentPadding = PaddingValues(
                                top = dims.spacing.l,
                                bottom = dims.layout.fabClearance
                            ),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            when {
                                groups == null -> item(key = GroupsScreenItem.LOADING.key) { ShimmerList() }
                                groups.isEmpty() -> emptyStateItem(key = GroupsScreenItem.EMPTY.key) {
                                    empty()
                                }

                                else -> items(groups, key = { it.id }) { group ->
                                    GroupRow(
                                        group,
                                        onClick = { onNavigate(GroupDetailKey(group.id)) },
                                        // The group's detail grows out of its row.
                                        modifier = listItemMotion().then(containerTransformSource(ContainerTransform.group(group.id))),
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

@Composable
internal fun GroupRow(group: SplitGroup, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val dims = MaterialTheme.dims
    Column(modifier.contentWidth()) {
        Row(
            Modifier.fillMaxWidth().clickable(onClick = onClick)
                .padding(horizontal = dims.spacing.l, vertical = dims.spacing.m),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(dims.spacing.m),
        ) {
            GroupAvatar(group.color)
            Column(
                Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(dims.spacing.xs)
            ) {
                Text(
                    group.name,
                    style = MaterialTheme.typography.bodyLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(dims.spacing.xs),
                    verticalArrangement = Arrangement.spacedBy(dims.spacing.xs)
                ) {
                    StatusBadge(
                        stringResource(group.kind.labelRes),
                        MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (group.isArchived) StatusBadge(
                        stringResource(R.string.feature_groups_ui_badge_archived),
                        SecuroTheme.extendedColors.warning
                    )
                    if (!group.isOwner) StatusBadge(
                        stringResource(R.string.feature_groups_ui_badge_shared),
                        MaterialTheme.colorScheme.primary
                    )
                }
                Text(
                    pluralStringResource(
                        R.plurals.feature_groups_ui_members,
                        group.members.size,
                        group.members.size
                    ) + " · " + group.defaultCurrency.value,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        HorizontalDivider(
            Modifier.padding(start = dims.layout.dividerInset),
            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
        )
    }
}

@Composable
internal fun GroupAvatar(color: String, size: Dp = MaterialTheme.dims.avatar.medium) {
    val tint = parseCategoryColor(color) ?: MaterialTheme.colorScheme.primary
    Box(
        Modifier.size(size).background(tint.copy(alpha = 0.18f), CircleShape),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            Icons.Rounded.Groups,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(size * AVATAR_ICON_RATIO)
        )
    }
}

private val GroupFilter.labelRes: Int
    get() = when (this) {
        GroupFilter.ACTIVE -> R.string.feature_groups_ui_filter_active
        GroupFilter.ARCHIVED -> R.string.feature_groups_ui_filter_archived
        GroupFilter.ALL -> R.string.feature_groups_ui_filter_all
    }

internal val GroupKind.labelRes: Int
    get() = when (this) {
        GroupKind.SOCIAL -> R.string.feature_groups_ui_kind_social
        GroupKind.COST_CENTER -> R.string.feature_groups_ui_kind_cost_center
        GroupKind.PROJECT -> R.string.feature_groups_ui_kind_project
        GroupKind.CLIENT -> R.string.feature_groups_ui_kind_client
        GroupKind.OTHER -> R.string.feature_groups_ui_kind_other
    }

internal val GroupsError.messageRes: Int
    get() = when (this) {
        GroupsError.OFFLINE -> R.string.feature_groups_ui_error_offline
        GroupsError.UNTRUSTED_CERTIFICATE -> R.string.feature_groups_ui_error_certificate
        GroupsError.READ_ONLY -> R.string.feature_groups_ui_error_read_only
        GroupsError.REJECTED, GroupsError.NOT_FOUND, GroupsError.SERVER_ERROR -> R.string.feature_groups_ui_error_server
    }

/** This file's fixed list rows, by key. */
private enum class GroupsScreenItem(val key: String) {
    LOADING("loading"),
    EMPTY("empty"),
}
