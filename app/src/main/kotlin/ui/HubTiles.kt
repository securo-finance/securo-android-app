package com.usesecuro.securoapp.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.navigation3.runtime.NavKey
import com.usesecuro.core.designsystem.component.FullLineSpan
import com.usesecuro.core.designsystem.component.TileCard
import com.usesecuro.core.designsystem.component.SHORT_TILE_RATIO
import com.usesecuro.core.designsystem.component.atLeastSquare
import com.usesecuro.core.designsystem.theme.SECTION_TILE_TINT_ALPHA
import com.usesecuro.core.designsystem.theme.dims
import com.usesecuro.core.ui.badge.BadgeSize
import com.usesecuro.core.ui.badge.StatusBadge
import com.usesecuro.securoapp.R

/**
 * A hub's sections on wide windows (a tablet in landscape), like the Transactions and Accounts
 * tiles: each section's heading at the start, then its modules as square-like cards in as many
 * columns as fit. [groups] are already narrowed to what the workspace shows.
 */
@Composable
internal fun HubTiles(groups: List<HubGroup>, onOpen: (NavKey) -> Unit, bottom: Dp) {
    val dims = MaterialTheme.dims
    LazyVerticalGrid(
        columns = GridCells.Adaptive(dims.layout.tileMinWidth),
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = dims.spacing.l, top = dims.spacing.s, end = dims.spacing.l, bottom = bottom),
        horizontalArrangement = Arrangement.spacedBy(dims.spacing.m),
        verticalArrangement = Arrangement.spacedBy(dims.spacing.m),
    ) {
        groups.forEachIndexed { index, group ->
            group.title?.let { title ->
                item(key = "group-$index", span = FullLineSpan) {
                    Text(
                        stringResource(title),
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = if (index > 0) dims.spacing.m else 0.dp)
                            .semantics { heading() },
                    )
                }
            }
            items(group.items, key = { it.title }) { item -> HubTile(item, onOpen) }
        }
    }
}

/** One module: its icon at the top, its name and what it's for, and "Coming soon" when it isn't in the app yet. */
@Composable
private fun HubTile(item: HubItem, onOpen: (NavKey) -> Unit) {
    val dims = MaterialTheme.dims
    val key = item.key
    val enabled = key != null
    TileCard {
        Column(
            Modifier
                .fillMaxWidth()
                .atLeastSquare(SHORT_TILE_RATIO)
                .then(if (key != null) Modifier.clickable { onOpen(key) } else Modifier)
                .padding(dims.spacing.l),
            verticalArrangement = Arrangement.spacedBy(dims.spacing.xs),
        ) {
            val tint = if (enabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline
            Box(
                Modifier
                    .size(dims.avatar.large)
                    .background(tint.copy(alpha = HUB_ICON_TINT_ALPHA), RoundedCornerShape(dims.corner.mediumLarge)),
                contentAlignment = Alignment.Center,
            ) { Icon(painterResource(item.icon), contentDescription = null, tint = tint) }
            Spacer(Modifier.size(dims.spacing.xs))
            Text(
                stringResource(item.title),
                style = MaterialTheme.typography.titleSmall,
                color = if (enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                stringResource(item.body),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (!enabled) {
                Spacer(Modifier.weight(1f))
                StatusBadge(
                    stringResource(R.string.app_hub_coming_soon),
                    MaterialTheme.colorScheme.onSurfaceVariant,
                    containerColor = MaterialTheme.colorScheme.surfaceVariant,
                    size = BadgeSize.Regular,
                )
            }
        }
    }
}

/** How strongly a module's icon tile takes its tint (the list rows' and the tiles'). */
internal const val HUB_ICON_TINT_ALPHA = SECTION_TILE_TINT_ALPHA
