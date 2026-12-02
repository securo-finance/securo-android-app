package com.usesecuro.feature.groups.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import com.usesecuro.core.designsystem.component.COMPACT_TILE_RATIO
import com.usesecuro.core.designsystem.component.TileCard
import com.usesecuro.core.designsystem.component.atLeastSquare
import com.usesecuro.core.designsystem.component.emptyStateItem
import com.usesecuro.core.designsystem.theme.SecuroTheme
import com.usesecuro.core.designsystem.theme.dims
import com.usesecuro.core.ui.badge.StatusBadge
import com.usesecuro.feature.groups.repositoryapi.SplitGroup

/**
 * The groups on wide windows (a tablet in landscape): square-like cards in as many columns as fit,
 * or [empty] centered in the page when there are none.
 */
@Composable
internal fun GroupsGrid(
    groups: List<SplitGroup>,
    pageHeight: Dp,
    onOpen: (SplitGroup) -> Unit,
    empty: @Composable () -> Unit,
) {
    val dims = MaterialTheme.dims
    LazyVerticalGrid(
        columns = GridCells.Adaptive(dims.layout.tileMinWidth),
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = dims.spacing.l, top = dims.spacing.l, end = dims.spacing.l, bottom = dims.layout.fabClearance),
        horizontalArrangement = Arrangement.spacedBy(dims.spacing.m),
        verticalArrangement = Arrangement.spacedBy(dims.spacing.m),
    ) {
        if (groups.isEmpty()) {
            emptyStateItem(key = "empty", pageHeight = pageHeight, content = empty)
        } else {
            items(groups, key = { it.id }) { group -> GroupTile(group, onClick = { onOpen(group) }) }
        }
    }
}

/** One group as a square-like card: its icon, name and badges, and its members and currency at the bottom. */
@Composable
private fun GroupTile(group: SplitGroup, onClick: () -> Unit) {
    val dims = MaterialTheme.dims
    TileCard {
        Column(
            Modifier
                .fillMaxWidth()
                .atLeastSquare(COMPACT_TILE_RATIO)
                .clickable(onClick = onClick)
                .padding(dims.spacing.l),
            verticalArrangement = Arrangement.spacedBy(dims.spacing.xs),
        ) {
            GroupAvatar(group.color)
            Spacer(Modifier.size(dims.spacing.xs))
            Text(group.name, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(dims.spacing.xs),
                verticalArrangement = Arrangement.spacedBy(dims.spacing.xs),
            ) {
                StatusBadge(stringResource(group.kind.labelRes), MaterialTheme.colorScheme.onSurfaceVariant)
                if (group.isArchived) StatusBadge(stringResource(R.string.feature_groups_ui_badge_archived), SecuroTheme.extendedColors.warning)
                if (!group.isOwner) StatusBadge(stringResource(R.string.feature_groups_ui_badge_shared), MaterialTheme.colorScheme.primary)
            }
            // The members sit at the bottom, however much text there is above them.
            Spacer(Modifier.weight(1f))
            Text(
                pluralStringResource(R.plurals.feature_groups_ui_members, group.members.size, group.members.size) +
                    " · " + group.defaultCurrency.value,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
