package com.usesecuro.feature.assets.ui

import com.usesecuro.core.ui.transition.containerTransformSource
import com.usesecuro.core.ui.transition.ContainerTransform
import com.usesecuro.core.designsystem.component.ShimmerTiles
import com.usesecuro.core.designsystem.component.ShimmerColumns
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.navigation3.runtime.NavKey
import com.usesecuro.core.designsystem.component.FullLineSpan
import com.usesecuro.core.designsystem.component.edgeToEdgeItem
import com.usesecuro.core.designsystem.component.TileCard
import com.usesecuro.core.designsystem.component.atLeastSquare
import com.usesecuro.core.designsystem.theme.SecuroTheme
import com.usesecuro.core.designsystem.theme.dims
import com.usesecuro.core.ui.money.MoneyText
import com.usesecuro.feature.assets.navigation.AssetDetailKey
import com.usesecuro.feature.assets.repositoryapi.Asset
import com.usesecuro.feature.assets.ui.portfolio.PortfolioChartCard
import com.usesecuro.feature.assets.ui.portfolio.PortfolioChartPlaceholder
import com.usesecuro.feature.assets.ui.shared.displayName
import com.usesecuro.core.ui.format.formatChange
import com.usesecuro.core.ui.format.formatPercent
import kotlinx.datetime.LocalDate

/** What the wide Holdings grid does when its headers and tiles are used. */
internal class HoldingsGridActions(
    val onNavigate: (NavKey) -> Unit,
    val onDiscard: (String) -> Unit,
    val onToggleWallet: (String) -> Unit,
    val onWalletMore: (String) -> Unit,
    val onToggleSold: () -> Unit,
    /** A long press on a holding (its menu); `null` for viewers. */
    val onLongClick: ((Asset) -> Unit)?,
)

/**
 * The Holdings tab on wide windows (a tablet in landscape): the total value and the portfolio chart
 * across the width, then each wallet's heading and its holdings as square-like cards, the holdings
 * without a wallet last; then the sold and archived ones, like the list. [controls] are the list's
 * (Show archived, New wallet).
 */
@Composable
internal fun HoldingsGrid(
    uiState: AssetsUiState,
    /** `null` while they load: their place shimmers. */
    holdings: Holdings?,
    collapsed: List<String>,
    soldOpen: Boolean,
    actions: HoldingsGridActions,
    controls: @Composable (fillWidth: Boolean) -> Unit,
) {
    val dims = MaterialTheme.dims
    val side = dims.spacing.l
    LazyVerticalGrid(
        columns = GridCells.Adaptive(dims.layout.tileMinWidth),
        modifier = Modifier.fillMaxSize(),
        // Room above the total value, under the tabs.
        contentPadding = PaddingValues(start = side, top = dims.spacing.l, end = side, bottom = dims.layout.fabClearance),
        horizontalArrangement = Arrangement.spacedBy(dims.spacing.m),
        verticalArrangement = Arrangement.spacedBy(dims.spacing.m),
    ) {
        // The cards and headings pad themselves like the list's: drawn out over the grid's own side
        // padding, their edges line up with the tiles'.
        if (holdings == null) {
            // The chart beside the total, then a wallet's tiles, like the page once it loads.
            wide("loading", side) {
                Column(Modifier.padding(horizontal = side), verticalArrangement = Arrangement.spacedBy(dims.spacing.m)) {
                    ShimmerColumns(listOf(listOf(dims.skeleton.chartCard), listOf(dims.skeleton.chartFull)))
                    ShimmerTiles(sections = 2, rows = 1)
                }
            }
            return@LazyVerticalGrid
        }
        // The portfolio chart on the left, the total value beside it at its own height.
        item(key = "cards", span = FullLineSpan) {
            ChartBesideTotal(
                gap = dims.spacing.m,
                chart = {
                    val trend = uiState.portfolio
                    when {
                        trend != null -> PortfolioChartCard(
                            trend,
                            uiState.groups,
                            total = holdings.total,
                            invested = uiState.invested,
                            fillWidth = true,
                        )
                        // Its place held until the first download is tried, so nothing jumps.
                        !uiState.portfolioTried -> PortfolioChartPlaceholder(fillWidth = true)
                    }
                },
                total = { SummaryCard(holdings, fillWidth = true) },
            )
        }
        wide("controls", side) { controls(true) }
        holdings.wallets.forEach { section ->
            val isCollapsed = section.group.id in collapsed
            wide("wallet-${section.group.id}", side) {
                WalletHeader(
                    section = section,
                    collapsed = isCollapsed,
                    onToggle = { actions.onToggleWallet(section.group.id) },
                    onMore = { actions.onWalletMore(section.group.id) },
                    fillWidth = true,
                )
            }
            if (!isCollapsed) {
                if (section.assets.isEmpty()) wide("wallet-empty-${section.group.id}", side) { Hint(R.string.feature_assets_ui_wallet_empty) }
                holdingTiles(section.assets, holdings.shares, actions, uiState.today)
            }
        }
        if (holdings.ungrouped.isNotEmpty()) {
            wide("ungrouped", side) { SectionHeader(R.string.feature_assets_ui_ungrouped) }
            holdingTiles(holdings.ungrouped, holdings.shares, actions, uiState.today)
        }
        if (holdings.sold.isNotEmpty()) {
            wide("sold", side) { SoldHeader(holdings.sold.size, holdings.soldRealized, soldOpen, actions.onToggleSold, fillWidth = true) }
            if (soldOpen) holdingTiles(holdings.sold, holdings.shares, actions, today = null)
        }
        if (holdings.archived.isNotEmpty()) {
            wide("archived", side) { SectionHeader(R.string.feature_assets_ui_archived) }
            holdingTiles(holdings.archived, holdings.shares, actions, today = null)
        }
    }
}

/** A line across the grid, drawn out over its [side] padding on both sides. */
private fun LazyGridScope.wide(key: String, side: Dp, content: @Composable () -> Unit) = edgeToEdgeItem(key, side, content = content)

private fun LazyGridScope.holdingTiles(
    assets: List<Asset>,
    shares: Map<String, Double>,
    actions: HoldingsGridActions,
    today: LocalDate?,
) {
    items(assets, key = { it.id }) { asset ->
        HoldingTile(
            asset,
            shares[asset.id],
            onClick = { actions.onNavigate(AssetDetailKey(asset.id)) },
            onDiscard = { actions.onDiscard(asset.id) },
            today = today,
            onLongClick = actions.onLongClick?.let { { it(asset) } },
        )
    }
}

/**
 * One holding as a square-like card: its logo, name and what it is (type, units × price), its
 * badges, and its value at the bottom with the gain and its share of the portfolio.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun HoldingTile(
    asset: Asset,
    share: Double?,
    onClick: () -> Unit,
    onDiscard: () -> Unit,
    today: LocalDate?,
    onLongClick: (() -> Unit)?,
) {
    val dims = MaterialTheme.dims
    val locale = LocalLocale.current.platformLocale
    // The asset's detail grows out of this tile.
    TileCard(containerTransformSource(ContainerTransform.asset(asset.id))) {
        Column(
            Modifier
                .fillMaxWidth()
                .atLeastSquare()
                .combinedClickable(
                    onClick = onClick,
                    onLongClick = onLongClick,
                    onLongClickLabel = onLongClick?.let { stringResource(R.string.feature_assets_ui_wallet_actions, asset.displayName) },
                )
                .padding(dims.spacing.l),
            verticalArrangement = Arrangement.spacedBy(dims.spacing.xs),
        ) {
            AssetLogo(asset.logoUrl, asset.type, size = dims.avatar.medium)
            Spacer(Modifier.size(dims.spacing.xs))
            Text(asset.displayName, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(
                assetDetails(asset),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Badges(asset, stale = today?.let { asset.isPriceStale(it) } == true)
            // The value sits at the bottom, however much text there is above it.
            Spacer(Modifier.weight(1f))
            asset.currentValue?.let {
                MoneyText(it, style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.SemiBold))
            }
            asset.gainFraction?.let { fraction ->
                Text(
                    formatChange(fraction, locale),
                    style = MaterialTheme.typography.labelMedium,
                    color = if (fraction >= 0) SecuroTheme.extendedColors.income else SecuroTheme.extendedColors.expense,
                )
            }
            share?.let {
                Text(
                    stringResource(R.string.feature_assets_ui_portfolio_share, formatPercent(it, locale)),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            SyncNote(asset, onDiscard)
        }
    }
}

/** Two equal columns, [chart] on the left and [total] on the right, each at its own height, [gap] apart. */
@Composable
private fun ChartBesideTotal(gap: Dp, chart: @Composable () -> Unit, total: @Composable () -> Unit) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(gap), verticalAlignment = Alignment.Top) {
        Box(Modifier.weight(1f)) { chart() }
        Box(Modifier.weight(1f)) { total() }
    }
}
