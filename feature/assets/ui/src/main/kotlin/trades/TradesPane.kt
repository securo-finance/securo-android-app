package com.usesecuro.feature.assets.ui.trades

import com.usesecuro.feature.assets.ui.shared.displaySymbol

import androidx.compose.foundation.layout.FlowRow
import com.usesecuro.core.designsystem.component.filterRowArrangement
import com.usesecuro.core.ui.format.forwardArrow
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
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
    PullToRefreshBox(
        isRefreshing = uiState.isRefreshing,
        onRefresh = onRefresh,
        modifier = modifier.fillMaxSize()
    ) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = dims.layout.fabClearance),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            item(key = TradesPaneItem.FILTERS.key) {
                FlowRow(
                    modifier = Modifier.contentWidth().padding(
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
                trades == null -> item(key = TradesPaneItem.LOADING.key) { ShimmerList() }
                trades.isEmpty() -> item(key = TradesPaneItem.EMPTY.key) {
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
                    TradeRow(
                        trade,
                        showAsset = true,
                        onClick = if (canWrite) {
                            { onOpenTrade(trade) }
                        } else null)
                }
            }
        }
    }
}

/**
 * One buy or sell: logo, ticker, "Buy · 10 × $150.00", date, and the total; without [onClick] (viewers) it can't be tapped.
 * A split shows "Split · 1 → 100" without a total; tapping it opens it like any trade.
 */
@Composable
internal fun TradeRow(trade: AssetTrade, showAsset: Boolean, onClick: (() -> Unit)?) {
    val isSplit = trade.kind == TradeKind.SPLIT
    val tap = onClick
    val dims = MaterialTheme.dims
    val locale = LocalLocale.current.platformLocale
    val hide = LocalHideAmounts.current
    Column(Modifier.contentWidth()) {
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
                    val color = when (trade.kind) {
                        TradeKind.BUY -> SecuroTheme.extendedColors.income
                        TradeKind.SELL -> SecuroTheme.extendedColors.expense
                        TradeKind.SPLIT -> MaterialTheme.colorScheme.onSurfaceVariant
                    }
                    StatusBadge(stringResource(trade.kind.labelRes), color)
                    val quantity =
                        if (hide) MASKED_QUANTITY else trade.quantity.stripTrailingZeros()
                            .toPlainString()
                    Text(
                        if (isSplit) {
                            "${trade.oldUnits ?: 1} ${forwardArrow()} ${trade.newUnits ?: 1}"
                        } else {
                            "$quantity × " + if (hide) MASKED_AMOUNT else formatUnitPrice(
                                trade.price.amount,
                                trade.price.currency,
                                locale
                            )
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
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
