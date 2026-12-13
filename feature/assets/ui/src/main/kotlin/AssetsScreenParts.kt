package com.usesecuro.feature.assets.ui

import com.usesecuro.core.designsystem.theme.MovingItem
import com.usesecuro.core.ui.transition.containerTransformSource
import com.usesecuro.core.ui.transition.ContainerTransform
import androidx.compose.ui.res.painterResource
import com.usesecuro.core.designsystem.icon.SecuroIcons
import com.usesecuro.core.ui.fab.FabAction
import com.usesecuro.core.ui.fab.ExpandableFabState
import com.usesecuro.core.ui.fab.ExpandableFab
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.AddChart
import com.usesecuro.feature.assets.ui.shared.TesouroDireto
import com.usesecuro.feature.assets.ui.shared.displayName
import com.usesecuro.feature.assets.ui.shared.isTesouroBond

import com.usesecuro.core.designsystem.component.SecuroCard
import com.usesecuro.core.ui.layout.SectionHeading
import com.usesecuro.core.designsystem.theme.contentWidth
import com.usesecuro.core.ui.workspace.LocalWorkspaceAccess
import com.usesecuro.core.designsystem.theme.dims
import com.usesecuro.core.ui.state.EmptyState
import com.usesecuro.core.ui.badge.StatusBadge
import com.usesecuro.core.ui.sheet.SecuroBottomSheet
import com.usesecuro.core.ui.sheet.SheetItems
import com.usesecuro.core.ui.money.MASKED_AMOUNT
import com.usesecuro.core.ui.money.MASKED_QUANTITY
import com.usesecuro.core.designsystem.theme.BadgeSky
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import com.usesecuro.core.ui.layout.ExpandChevron
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.remember
import androidx.compose.foundation.shape.CircleShape
import com.usesecuro.core.ui.progress.ProgressBar
import androidx.compose.material3.FilterChip
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.navigation3.runtime.NavKey
import com.usesecuro.core.designsystem.theme.SecuroTheme
import com.usesecuro.core.model.SyncState
import com.usesecuro.core.ui.category.parseCategoryColor
import com.usesecuro.core.ui.format.formatChange
import com.usesecuro.core.ui.format.formatPercent
import com.usesecuro.core.ui.money.LocalHideAmounts
import com.usesecuro.core.ui.money.MoneyText
import com.usesecuro.core.ui.money.formatUnitPrice
import com.usesecuro.feature.assets.navigation.AssetDetailKey
import com.usesecuro.feature.assets.repositoryapi.Asset
import kotlinx.datetime.LocalDate
import com.usesecuro.feature.assets.repositoryapi.AssetGroup
import com.usesecuro.feature.assets.repositoryapi.AssetsError
import com.usesecuro.feature.assets.repositoryapi.ValuationMethod
import com.usesecuro.core.ui.sheet.SheetTitle
import com.usesecuro.core.ui.sheet.SheetAction
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.graphics.vector.ImageVector

internal fun LazyListScope.assetRows(
    assets: List<Asset>,
    shares: Map<String, Double>,
    onNavigate: (NavKey) -> Unit,
    onDiscard: (String) -> Unit,
    today: LocalDate? = null,
    onLongClick: ((Asset) -> Unit)? = null,
) {
    items(assets, key = { it.id }) { asset ->
        // Rows glide when a wallet folds, sold or archived holdings show, or a holding leaves.
        MovingItem {
            AssetRow(
                asset,
                shares[asset.id],
                onClick = { onNavigate(AssetDetailKey(asset.id)) },
                onDiscard = { onDiscard(asset.id) },
                today = today,
                onLongClick = onLongClick?.let { { it(asset) } },
            )
        }
    }
}

/**
 * The holdings' total value and count. [fillWidth] (the wide grid) takes the width it's given, with
 * no cap and no margins of its own: the grid spaces it.
 */
@Composable
internal fun SummaryCard(holdings: Holdings, modifier: Modifier = Modifier, fillWidth: Boolean = false) {
    val dims = MaterialTheme.dims
    SecuroCard(
        if (fillWidth) {
            modifier.fillMaxWidth()
        } else {
            modifier.contentWidth().padding(horizontal = dims.spacing.l, vertical = dims.spacing.s)
        },
    ) {
        Column(
            Modifier.padding(dims.spacing.l),
            verticalArrangement = Arrangement.spacedBy(dims.spacing.xs)
        ) {
            Text(
                stringResource(R.string.feature_assets_ui_total),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            // A price refresh, a sync or a trade saved elsewhere rolls the digits that moved.
            MoneyText(holdings.total, style = MaterialTheme.typography.headlineMedium, rollOnChange = true)
            Text(
                pluralStringResource(
                    R.plurals.feature_assets_ui_holdings_count,
                    holdings.activeCount,
                    holdings.activeCount
                ),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            // Beside the chart on wide windows: how the total splits across the wallets.
            if (fillWidth) Allocation(holdings)
        }
    }
}

@Composable
internal fun WalletHeader(
    section: WalletSection,
    collapsed: Boolean,
    onToggle: () -> Unit,
    onMore: () -> Unit,
    /** The whole width instead of the content width cap (the wide grid). */
    fillWidth: Boolean = false,
) {
    val dims = MaterialTheme.dims
    val color = parseCategoryColor(section.group.color) ?: MaterialTheme.colorScheme.primary
    val expandLabel =
        stringResource(if (collapsed) R.string.feature_assets_ui_expand else R.string.feature_assets_ui_collapse)
    Row(
        modifier = (if (fillWidth) Modifier.fillMaxWidth() else Modifier.contentWidth())
            .padding(top = dims.spacing.m)
            .clickable(onClickLabel = expandLabel, onClick = onToggle)
            .padding(start = dims.spacing.l, top = dims.spacing.xs, bottom = dims.spacing.xs)
            .semantics { heading() },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(dims.spacing.m),
    ) {
        // List-sized, so the wallet's name starts where its holdings' names do.
        Box(
            Modifier.size(dims.avatar.medium)
                .background(color.copy(alpha = 0.18f), RoundedCornerShape(dims.corner.medium)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                Icons.Rounded.AccountBalanceWallet,
                contentDescription = null,
                tint = color,
                modifier = Modifier.size(dims.icon.medium)
            )
        }
        Column(Modifier.weight(1f)) {
            Text(
                section.group.name,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            val subtitle = listOfNotNull(
                pluralStringResource(
                    R.plurals.feature_assets_ui_holdings_count,
                    section.assets.size,
                    section.assets.size
                ),
                section.group.institutionName?.takeIf { it != section.group.name },
            ).joinToString(" · ")
            Text(
                subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        MoneyText(section.total, style = MaterialTheme.typography.titleSmall)
        ExpandChevron(!collapsed, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        if (LocalWorkspaceAccess.current.canWrite) {
            IconButton(onClick = onMore) {
                Icon(
                    Icons.Rounded.MoreVert,
                    contentDescription = stringResource(
                        R.string.feature_assets_ui_wallet_actions,
                        section.group.name
                    )
                )
            }
        }
    }
}

@Composable
internal fun AssetRow(
    asset: Asset,
    share: Double?,
    onClick: () -> Unit,
    onDiscard: () -> Unit,
    today: LocalDate? = null,
    onLongClick: (() -> Unit)? = null,
) {
    val dims = MaterialTheme.dims
    val locale = LocalLocale.current.platformLocale
    val hide = LocalHideAmounts.current
    // The asset's detail grows out of this row.
    Column(Modifier.contentWidth().then(containerTransformSource(ContainerTransform.asset(asset.id)))) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .combinedClickable(
                    onClick = onClick,
                    onLongClick = onLongClick,
                    onLongClickLabel = onLongClick?.let { stringResource(R.string.feature_assets_ui_wallet_actions, asset.displayName) },
                )
                .padding(horizontal = dims.spacing.l, vertical = dims.spacing.m),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(dims.spacing.m),
        ) {
            AssetLogo(asset.logoUrl, asset.type, size = dims.avatar.medium)
            Column(
                Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(dims.spacing.xxs)
            ) {
                Text(
                    asset.displayName,
                    style = MaterialTheme.typography.bodyLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    assetDetails(asset),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Badges(asset, stale = today?.let { asset.isPriceStale(it) } == true)
            }
            Column(horizontalAlignment = Alignment.End) {
                asset.currentValue?.let {
                    MoneyText(
                        it,
                        style = MaterialTheme.typography.titleSmall
                    )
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
                        stringResource(
                            R.string.feature_assets_ui_portfolio_share,
                            formatPercent(it, locale)
                        ),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
        SyncNote(asset, onDiscard)
        HorizontalDivider(
            Modifier.padding(start = dims.layout.dividerInset),
            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
        )
    }
}

/** What a holding is and how much of it: its type, then units × price (market prices) or its own name. */
@Composable
internal fun assetDetails(asset: Asset): String {
    val locale = LocalLocale.current.platformLocale
    val hide = LocalHideAmounts.current
    val units = asset.units?.takeIf { asset.valuationMethod == ValuationMethod.MARKET_PRICE }
    val position = units?.let { quantity ->
        (if (hide) MASKED_QUANTITY else quantity.stripTrailingZeros().toPlainString()) + (
            asset.lastPrice?.let {
                " × " + if (hide) MASKED_AMOUNT else formatUnitPrice(it.amount, it.currency, locale)
            } ?: ""
            )
    }
    return listOfNotNull(
        if (asset.isTesouroBond) TesouroDireto.LABEL else stringResource(asset.type.labelRes),
        position ?: asset.name.takeIf { asset.displayName != asset.name },
    ).joinToString(" · ")
}

@Composable
internal fun Badges(asset: Asset, stale: Boolean = false) {
    val dims = MaterialTheme.dims
    val badges = buildList {
        if (asset.valuationMethod == ValuationMethod.MARKET_PRICE && asset.transactionCount == 0) {
            add(stringResource(R.string.feature_assets_ui_badge_no_buys) to SecuroTheme.extendedColors.warning)
        }
        if (asset.isSold) add(stringResource(R.string.feature_assets_ui_badge_sold) to SecuroTheme.extendedColors.expense)
        if (asset.isSynced && asset.valuationMethod != ValuationMethod.MARKET_PRICE) add(
            stringResource(R.string.feature_assets_ui_badge_synced) to BadgeSky
        )
        // Securo 0.22: the sync provider stopped updating this holding's value.
        if (stale) add(stringResource(R.string.feature_assets_ui_badge_stale) to SecuroTheme.extendedColors.warning)
        if (asset.isArchived) add(stringResource(R.string.feature_assets_ui_badge_archived) to MaterialTheme.colorScheme.onSurfaceVariant)
    }
    if (badges.isEmpty()) return
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(dims.spacing.xs),
        verticalArrangement = Arrangement.spacedBy(dims.spacing.xs)
    ) {
        badges.forEach { (text, color) ->
            StatusBadge(text, color)
        }
    }
}

@Composable
internal fun SyncNote(asset: Asset, onDiscard: () -> Unit) {
    val dims = MaterialTheme.dims
    when (asset.syncState) {
        SyncState.PENDING_CREATE, SyncState.PENDING_UPDATE -> Text(
            stringResource(R.string.feature_assets_ui_waiting_sync),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(
                start = dims.layout.dividerInset,
                bottom = dims.spacing.xsPlus
            ),
        )

        SyncState.CONFLICT -> Row(
            Modifier.padding(
                start = dims.layout.dividerInset,
                end = dims.spacing.s
            ), verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                stringResource(R.string.feature_assets_ui_conflict, asset.syncError.orEmpty()),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.weight(1f),
            )
            TextButton(onClick = onDiscard) { Text(stringResource(R.string.feature_assets_ui_discard)) }
        }

        else -> Unit
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun WalletActionsSheet(
    group: AssetGroup,
    onAddAsset: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onDismiss: () -> Unit,
    /** `null` when it can't move that way (first or last wallet). */
    onMoveUp: (() -> Unit)? = null,
    onMoveDown: (() -> Unit)? = null,
) {
    val dims = MaterialTheme.dims
    SecuroBottomSheet(onDismiss = onDismiss) {
        SheetTitle(group.name)
        SheetItems {
            onMoveUp?.let { SheetAction(Icons.Rounded.ArrowUpward, stringResource(R.string.feature_assets_ui_wallet_move_up), onClick = it) }
            onMoveDown?.let { SheetAction(Icons.Rounded.ArrowDownward, stringResource(R.string.feature_assets_ui_wallet_move_down), onClick = it) }
            SheetAction(
                Icons.Rounded.Add,
                stringResource(R.string.feature_assets_ui_add_to_wallet),
                onClick = onAddAsset
            )
            SheetAction(
                Icons.Rounded.Edit,
                stringResource(R.string.feature_assets_ui_edit_wallet),
                onClick = onEdit
            )
            // Wallets synced from an institution can't be deleted.
            if (!group.isSynced) SheetAction(
                Icons.Rounded.Delete,
                stringResource(R.string.feature_assets_ui_delete_wallet),
                destructive = true,
                onClick = onDelete
            )
        }
    }
}


@Composable
internal fun SectionHeader(text: Int) {
    val dims = MaterialTheme.dims
    SectionHeading(
        stringResource(text),
        modifier = Modifier.contentWidth().padding(
            start = dims.spacing.l,
            top = dims.spacing.lPlus,
            end = dims.spacing.l,
            bottom = dims.spacing.xs
        ),
    )
}

@Composable
internal fun Hint(text: Int) {
    val dims = MaterialTheme.dims
    Text(
        stringResource(text),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.contentWidth().padding(
            start = dims.layout.nestedInset,
            top = dims.spacing.xs,
            bottom = dims.spacing.s
        ),
    )
}

@Composable
internal fun AssetsEmptyState(onAdd: () -> Unit) {
    val dims = MaterialTheme.dims
    EmptyState(
        message = stringResource(R.string.feature_assets_ui_empty_body),
        title = stringResource(R.string.feature_assets_ui_empty_title),
        actionText = if (LocalWorkspaceAccess.current.canWrite) stringResource(R.string.feature_assets_ui_add) else null,
        onAction = onAdd,
        modifier = Modifier.contentWidth()
            .padding(horizontal = dims.spacing.l, vertical = dims.spacing.xxxl),
        icon = painterResource(SecuroIcons.Assets),
    )
}

internal val AssetsError.messageRes: Int
    get() = when (this) {
        AssetsError.OFFLINE -> R.string.feature_assets_ui_error_offline
        AssetsError.UNTRUSTED_CERTIFICATE -> R.string.feature_assets_ui_error_certificate
        AssetsError.READ_ONLY -> R.string.feature_assets_ui_error_read_only
        AssetsError.NOT_FOUND, AssetsError.REJECTED, AssetsError.SERVER_ERROR -> R.string.feature_assets_ui_error_server
        AssetsError.TOO_LARGE -> R.string.feature_assets_ui_error_too_large
        AssetsError.RATE_LIMITED -> R.string.feature_assets_ui_error_rate_limited
        AssetsError.UNSUPPORTED -> R.string.feature_assets_ui_error_unsupported
    }

/**
 * The Holdings tab's FAB menu: import buys and sells, refresh every market price at once (Securo
 * 0.21), or add an asset. Writers only; viewers reach the past imports from the top bar.
 */
@Composable
internal fun HoldingsFabMenu(
    state: ExpandableFabState,
    onAddAsset: () -> Unit,
    onRefreshAllPrices: () -> Unit,
    onImport: () -> Unit,
    modifier: Modifier = Modifier,
) {
    ExpandableFab(
        state = state,
        modifier = modifier,
        actions = listOf(
            // Top to bottom: the main action, Add asset, sits next to the button.
            FabAction(ImageVector.vectorResource(SecuroIcons.Import), stringResource(R.string.feature_assets_ui_import), onImport),
            FabAction(Icons.Rounded.Refresh, stringResource(R.string.feature_assets_ui_refresh_all), onRefreshAllPrices),
            FabAction(Icons.Rounded.AddChart, stringResource(R.string.feature_assets_ui_add), onAddAsset),
        ),
    )
}

/** Above the wallets: "Show archived" (when there's anything archived) and "New wallet" (writers). */
@Composable
internal fun HoldingsControls(
    showArchivedChip: Boolean,
    showArchived: Boolean,
    onShowArchived: (Boolean) -> Unit,
    onNewWallet: (() -> Unit)?,
    /** The whole width (the wide grid), so "New wallet" lines up with the wallets' menus. */
    fillWidth: Boolean = false,
) {
    val dims = MaterialTheme.dims
    Row(
        (if (fillWidth) Modifier.fillMaxWidth() else Modifier.contentWidth()).padding(horizontal = dims.spacing.l),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(dims.spacing.s),
    ) {
        if (showArchivedChip) {
            FilterChip(
                selected = showArchived,
                onClick = { onShowArchived(!showArchived) },
                label = { Text(stringResource(R.string.feature_assets_ui_show_archived)) },
            )
        }
        Box(Modifier.weight(1f))
        if (onNewWallet != null) {
            TextButton(onClick = onNewWallet) {
                Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(dims.icon.medium))
                Text(stringResource(R.string.feature_assets_ui_new_wallet), modifier = Modifier.padding(start = dims.spacing.xs))
            }
        }
    }
}

/** The total value split by wallet, largest first: a bar per wallet in its color, with its amount and share. */
@Composable
private fun Allocation(holdings: Holdings) {
    val lines = remember(holdings) { holdings.allocation() }
    if (lines.size < 2) return
    val dims = MaterialTheme.dims
    val locale = LocalLocale.current.platformLocale
    val ungroupedName = stringResource(R.string.feature_assets_ui_ungrouped)
    Column(
        Modifier.padding(top = dims.spacing.m),
        verticalArrangement = Arrangement.spacedBy(dims.spacing.s),
    ) {
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        Text(
            stringResource(R.string.feature_assets_ui_by_wallet),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = dims.spacing.xs),
        )
        lines.forEach { line ->
            val color = parseCategoryColor(line.color) ?: MaterialTheme.colorScheme.primary
            Column(verticalArrangement = Arrangement.spacedBy(dims.spacing.xs)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(dims.spacing.s)) {
                    Box(Modifier.size(dims.chart.legendDot).background(color, CircleShape))
                    Text(
                        line.name ?: ungroupedName,
                        style = MaterialTheme.typography.bodyMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    MoneyText(line.amount, style = MaterialTheme.typography.bodyMedium)
                    Text(
                        formatPercent(line.share, locale),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                ProgressBar(
                    fraction = line.share.toFloat(),
                    color = color,
                    trackColor = MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier.fillMaxWidth().height(dims.bar.regular),
                )
            }
        }
    }
}
