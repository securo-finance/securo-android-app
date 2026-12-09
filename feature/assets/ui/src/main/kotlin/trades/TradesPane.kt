package com.usesecuro.feature.assets.ui.trades

import com.usesecuro.core.ui.transition.ContainerTransform
import com.usesecuro.core.ui.transition.containerTransformSource
import com.usesecuro.core.designsystem.component.ShimmerTiles
import com.usesecuro.core.designsystem.component.fullLineItem
import com.usesecuro.core.designsystem.component.emptyStateItem
import com.usesecuro.core.designsystem.component.atLeastSquare
import com.usesecuro.core.designsystem.component.TileCard
import androidx.compose.ui.unit.dp
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.layout.wrapContentWidth
import com.usesecuro.core.designsystem.theme.listItemMotion
import androidx.compose.foundation.layout.BoxWithConstraints
import com.usesecuro.feature.assets.ui.shared.displaySymbol

import androidx.compose.foundation.layout.FlowRow
import com.usesecuro.core.designsystem.component.filterRowArrangement
import com.usesecuro.core.ui.format.forwardArrow
import com.usesecuro.core.ui.format.readAs
import com.usesecuro.core.ui.format.spokenArrows
import com.usesecuro.core.designsystem.theme.contentWidth
import com.usesecuro.core.ui.workspace.LocalWorkspaceAccess
import com.usesecuro.core.designsystem.theme.dims
import com.usesecuro.core.ui.badge.StatusBadge
import com.usesecuro.core.ui.money.MASKED_AMOUNT
import com.usesecuro.core.ui.money.MASKED_QUANTITY
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import com.usesecuro.core.ui.refresh.SecuroPullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import com.usesecuro.core.designsystem.component.ShimmerList
import com.usesecuro.core.designsystem.theme.SecuroTheme
import com.usesecuro.core.ui.money.LocalHideAmounts
import com.usesecuro.core.ui.money.MoneyText
import com.usesecuro.core.ui.money.formatUnitPrice
import com.usesecuro.feature.assets.repositoryapi.AssetTrade
import com.usesecuro.feature.assets.repositoryapi.AssetType
import com.usesecuro.feature.assets.repositoryapi.TradeKind
import com.usesecuro.feature.assets.ui.AssetLogo
import com.usesecuro.feature.assets.ui.R
import com.usesecuro.feature.assets.ui.detail.formatDate
import com.usesecuro.feature.assets.ui.shared.labelRes

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun TradesPane(
    uiState: TradesUiState,
    onOpenTrade: (AssetTrade) -> Unit,
    onSelectKind: (TradeKind?) -> Unit,
    onRefresh: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val dims = MaterialTheme.dims
    val canWrite = LocalWorkspaceAccess.current.canWrite
    SecuroPullToRefreshBox(
        isRefreshing = uiState.isRefreshing,
        onRefresh = onRefresh,
        modifier = modifier.fillMaxSize()
    ) {
        BoxWithConstraints(Modifier.fillMaxSize()) {
        // Rows on phones; square-like tiles in as many columns as fit on wide windows.
        val tiles = maxWidth >= dims.layout.twoColumnMinWidth
        val side = if (tiles) dims.spacing.l else 0.dp
        LazyVerticalGrid(
            columns = if (tiles) GridCells.Adaptive(dims.layout.tileMinWidth) else GridCells.Fixed(1),
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = side, end = side, bottom = dims.layout.fabClearance),
            horizontalArrangement = Arrangement.spacedBy(if (tiles) dims.spacing.m else 0.dp),
            verticalArrangement = Arrangement.spacedBy(if (tiles) dims.spacing.m else 0.dp),
        ) {
            fullLineItem(key = TradesPaneItem.FILTERS.key) {
                FlowRow(
                    // The full width on wide windows, so the chips center on the screen.
                    modifier = (if (tiles) Modifier.fillMaxWidth() else Modifier.contentWidth()).padding(
                        horizontal = dims.spacing.l,
                        vertical = dims.spacing.s
                    ),

                    horizontalArrangement = filterRowArrangement(dims.spacing.s),
                    verticalArrangement = Arrangement.spacedBy(MaterialTheme.dims.spacing.xs),
                ) {
                    val options = listOf(null, TradeKind.BUY, TradeKind.SELL)
                    options.forEach { option ->
                        FilterChip(
                            selected = uiState.kind == option,
                            onClick = { onSelectKind(option) },
                            label = {
                                Text(
                                    stringResource(
                                        when (option) {
                                            null -> R.string.feature_assets_ui_all
                                            TradeKind.BUY -> R.string.feature_assets_ui_buys
                                            TradeKind.SELL -> R.string.feature_assets_ui_sells
                                            TradeKind.SPLIT -> R.string.feature_assets_ui_split
                                        }
                                    )
                                )
                            },
                        )
                    }

                }
            }
            val trades = uiState.trades
            when {
                trades == null -> fullLineItem(key = TradesPaneItem.LOADING.key) {
                    if (tiles) ShimmerTiles(Modifier.padding(top = dims.spacing.s), headings = false) else ShimmerList()
                }
                trades.isEmpty() -> emptyStateItem(key = TradesPaneItem.EMPTY.key, pageHeight = maxHeight) {
                    Column(
                        Modifier.contentWidth().padding(
                            horizontal = dims.spacing.l,
                            vertical = dims.spacing.xxxl
                        ),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(dims.spacing.s)
                    ) {
                        Text(
                            stringResource(R.string.feature_assets_ui_trades_empty_title),
                            style = MaterialTheme.typography.titleMedium
                        )
                        Text(
                            stringResource(R.string.feature_assets_ui_trades_empty_body),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                else -> items(trades, key = { it.id }) { trade ->
                    val onClick = if (canWrite) {
                        { onOpenTrade(trade) }
                    } else null
                    // Rows that a filter adds or removes fade in and the others glide to their new
                    // place. The movement goes on the row itself, inside the bounds its editor grows
                    // out of (TradeRow/TradeTile): a wrapper moving the row hid it during the change,
                    // and the movement outside the bounds made Back land the row with a jump.
                    if (tiles) {
                        TradeTile(trade, onClick, listItemMotion())
                    } else {
                        TradeRow(
                            trade,
                            showAsset = true,
                            onClick = onClick,
                            // Centered at the content width, like the list it replaced.
                            modifier = listItemMotion().fillMaxWidth().wrapContentWidth(Alignment.CenterHorizontally),
                        )
                    }
                }
            }
        }
        }
    }
}

/** What a trade did: "10 × $150.00", or a split's "1 → 100". */
@Composable
private fun tradeDetail(trade: AssetTrade): String {
    val locale = LocalLocale.current.platformLocale
    val hide = LocalHideAmounts.current
    if (trade.kind == TradeKind.SPLIT) return "${trade.oldUnits ?: 1} ${forwardArrow()} ${trade.newUnits ?: 1}"
    val quantity = if (hide) MASKED_QUANTITY else trade.quantity.stripTrailingZeros().toPlainString()
    return "$quantity × " + if (hide) MASKED_AMOUNT else formatUnitPrice(trade.price.amount, trade.price.currency, locale)
}

/** [tradeDetail] in small secondary text; a split's "1 → 100" is heard "1 to 100", not "right arrow". */
@Composable
private fun TradeDetail(trade: AssetTrade) {
    val detail = tradeDetail(trade)
    Text(
        detail,
        modifier = Modifier.readAs(spokenArrows(detail)),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

private val TradeKind.color: Color
    @Composable get() = when (this) {
        TradeKind.BUY -> SecuroTheme.extendedColors.income
        TradeKind.SELL -> SecuroTheme.extendedColors.expense
        TradeKind.SPLIT -> MaterialTheme.colorScheme.onSurfaceVariant
    }

/**
 * One buy, sell or split as a square-like card (wide windows): the logo, the symbol, its kind and
 * what it did, the date, and the total at the bottom (a split has none); viewers can't tap it.
 */
@Composable
private fun TradeTile(trade: AssetTrade, onClick: (() -> Unit)?, modifier: Modifier = Modifier) {
    val dims = MaterialTheme.dims
    // The trade's editor grows out of this tile (wide windows open it beside the list, so this is off there).
    TileCard(containerTransformSource(ContainerTransform.trade(trade.id), enabled = onClick != null).then(modifier)) {
        Column(
            Modifier
                .fillMaxWidth()
                .atLeastSquare()
                .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
                .padding(dims.spacing.l),
            verticalArrangement = Arrangement.spacedBy(dims.spacing.xs),
        ) {
            AssetLogo(trade.logoUrl, AssetType.STOCK, size = dims.avatar.medium)
            Spacer(Modifier.size(dims.spacing.xs))
            Text(
                trade.ticker?.let { displaySymbol(it, trade.assetName) } ?: trade.assetName.orEmpty(),
                style = MaterialTheme.typography.titleSmall,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            StatusBadge(stringResource(trade.kind.labelRes), trade.kind.color)
            TradeDetail(trade)
            Text(formatDate(trade.date), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            // The total sits at the bottom, however much text there is above it.
            Spacer(Modifier.weight(1f))
            if (trade.kind != TradeKind.SPLIT) {
                MoneyText(trade.total, style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.SemiBold))
            }
        }
    }
}

/**
 * One buy or sell: logo, ticker, "Buy · 10 × $150.00", date, and the total; without [onClick] (viewers) it can't be tapped.
 * A split shows "Split · 1 → 100" without a total; tapping it opens it like any trade.
 */
@Composable
internal fun TradeRow(trade: AssetTrade, showAsset: Boolean, onClick: (() -> Unit)?, modifier: Modifier = Modifier) {
    val isSplit = trade.kind == TradeKind.SPLIT
    val tap = onClick
    val dims = MaterialTheme.dims
    // The trade's editor grows out of this row; a row nobody can open grows nothing.
    Column(containerTransformSource(ContainerTransform.trade(trade.id), enabled = tap != null).then(modifier).contentWidth()) {
        Row(
            Modifier.fillMaxWidth()
                .then(if (tap != null) Modifier.clickable(onClick = tap) else Modifier)
                .padding(horizontal = dims.spacing.l, vertical = dims.spacing.m),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(dims.spacing.m),
        ) {
            if (showAsset) AssetLogo(
                trade.logoUrl,
                AssetType.STOCK,
                size = MaterialTheme.dims.avatar.medium
            )
            Column(
                Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(dims.spacing.xxs)
            ) {
                if (showAsset) {
                    Text(
                        trade.ticker?.let { displaySymbol(it, trade.assetName) } ?: trade.assetName.orEmpty(),
                        style = MaterialTheme.typography.bodyLarge,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Row(
                    horizontalArrangement = Arrangement.spacedBy(dims.spacing.xsPlus),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    StatusBadge(stringResource(trade.kind.labelRes), trade.kind.color)
                    TradeDetail(trade)
                }
                Text(
                    formatDate(trade.date),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (!isSplit) MoneyText(trade.total, style = MaterialTheme.typography.titleSmall)
        }
        HorizontalDivider(
            Modifier.padding(start = if (showAsset) dims.layout.dividerInset else dims.spacing.l),
            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
        )
    }
}

/** This file's fixed list rows, by key. */
private enum class TradesPaneItem(val key: String) {
    FILTERS("filters"),
    LOADING("loading"),
    EMPTY("empty"),
}
