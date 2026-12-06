package com.usesecuro.feature.accounts.ui.list

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import com.usesecuro.core.ui.layout.ScrollToTopOnReselect
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import com.usesecuro.core.designsystem.component.FullLineSpan
import com.usesecuro.core.designsystem.component.TileCard
import com.usesecuro.core.designsystem.component.atLeastSquare
import com.usesecuro.core.designsystem.theme.SecuroTheme
import com.usesecuro.core.designsystem.theme.dims
import com.usesecuro.core.designsystem.theme.MovingCell
import com.usesecuro.core.designsystem.theme.listItemMotion
import com.usesecuro.core.ui.transition.ContainerTransform
import com.usesecuro.core.ui.transition.containerTransformSource
import com.usesecuro.core.model.SyncState
import com.usesecuro.core.ui.layout.SectionHeading
import com.usesecuro.core.ui.money.MoneyText
import com.usesecuro.feature.accounts.ui.R
import com.usesecuro.feature.accounts.ui.component.AccountAvatar
import com.usesecuro.feature.accounts.ui.component.SyncBadge
import com.usesecuro.feature.accounts.ui.component.balanceColor
import com.usesecuro.feature.accounts.ui.component.dueText
import com.usesecuro.feature.accounts.ui.component.labelRes

/**
 * The accounts on wide windows (a tablet in landscape): the net worth across the width, then each
 * section's heading at the start and its accounts as square-like tiles, in as many columns as fit;
 * the closed ones the same way behind their toggle.
 */
@Composable
internal fun AccountsGrid(
    uiState: AccountsUiState,
    showClosed: Boolean,
    onToggleClosed: () -> Unit,
    onOpenAccount: (String) -> Unit,
    bottom: Dp,
    header: (@Composable () -> Unit)? = null,
    onOpenConnections: (() -> Unit)? = null,
) {
    val dims = MaterialTheme.dims
    val gridState = rememberLazyGridState()
    ScrollToTopOnReselect(gridState)
    LazyVerticalGrid(
        columns = GridCells.Adaptive(dims.layout.tileMinWidth),
        modifier = Modifier.fillMaxSize(),
        state = gridState,
        contentPadding = PaddingValues(start = dims.spacing.l, top = dims.spacing.s, end = dims.spacing.l, bottom = bottom),
        horizontalArrangement = Arrangement.spacedBy(dims.spacing.m),
        verticalArrangement = Arrangement.spacedBy(dims.spacing.m),
    ) {
        uiState.netWorth?.let { figures ->
            item(key = "net-worth", span = FullLineSpan) { NetWorthCard(figures, listItemMotion()) }
        }
        header?.let { content -> item(key = "header", span = FullLineSpan) { MovingCell { content() } } }
        uiState.sections.forEach { section ->
            when (section) {
                is AccountSection.Manual -> heading(section.key()) { stringResource(R.string.feature_accounts_ui_manual_accounts) }
                is AccountSection.Institution -> item(key = section.key(), span = FullLineSpan) {
                    InstitutionHeading(
                        title = section.name ?: stringResource(R.string.feature_accounts_ui_connected_accounts),
                        health = section.health,
                        onOpenConnections = onOpenConnections,
                        modifier = listItemMotion().fillMaxWidth().padding(top = MaterialTheme.dims.spacing.m),
                        buttonAtEnd = false,
                    )
                }
            }
            items(section.rows, key = { it.account.id }) { row -> AccountTile(row, onOpenAccount, listItemMotion()) }
        }
        if (uiState.closed.isNotEmpty()) {
            item(key = "closed-header", span = FullLineSpan) {
                Row(listItemMotion()) {
                    TextButton(onClick = onToggleClosed) {
                        Text(
                            stringResource(
                                if (showClosed) R.string.feature_accounts_ui_hide_closed else R.string.feature_accounts_ui_show_closed,
                                uiState.closed.size,
                            ),
                        )
                    }
                }
            }
            if (showClosed) {
                items(uiState.closed, key = { it.account.id }) { row -> AccountTile(row, onOpenAccount, listItemMotion()) }
            }
        }
    }
}

/** A section's heading across the grid, at its start edge (in line with the first tile). */
private fun LazyGridScope.heading(key: String, title: @Composable () -> String) {
    item(key = key, span = FullLineSpan) {
        SectionHeading(title(), listItemMotion().fillMaxWidth().padding(top = MaterialTheme.dims.spacing.m))
    }
}

/**
 * One account as a square-like card: its avatar at the top, the name and what it is (type, last
 * digits, when a bill is due), a sync badge if it hasn't synced, and the balance at the bottom with
 * the open bill, available credit or primary-currency balance under it.
 */
@Composable
private fun AccountTile(row: AccountRow, onOpenAccount: (String) -> Unit, modifier: Modifier = Modifier) {
    val dims = MaterialTheme.dims
    val account = row.account
    // The account's detail grows out of this tile.
    TileCard(modifier.then(containerTransformSource(ContainerTransform.account(account.id)))) {
        Column(
            Modifier
                .fillMaxWidth()
                .atLeastSquare()
                .clickable { onOpenAccount(account.id) }
                .padding(dims.spacing.l),
            verticalArrangement = Arrangement.spacedBy(dims.spacing.xs),
        ) {
            AccountAvatar(account)
            Spacer(Modifier.size(dims.spacing.xs))
            Text(account.name, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(
                listOfNotNull(stringResource(account.type.labelRes), account.maskedNumber?.let { "•••• $it" }, dueText(row.dueInDays))
                    .joinToString(" · "),
                style = MaterialTheme.typography.bodySmall,
                color = if (row.dueInDays != null && row.dueInDays <= DUE_SOON_DAYS) {
                    SecuroTheme.extendedColors.warning
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            if (account.syncState != SyncState.SYNCED) SyncBadge(account.syncState)
            // The balance sits at the bottom, however much text there is above it.
            Spacer(Modifier.weight(1f))
            MoneyText(
                money = account.currentBalance,
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.SemiBold),
                color = balanceColor(account),
            )
            val secondary = account.openBill
                ?.let { stringResource(R.string.feature_accounts_ui_open_bill) to it }
                ?: account.creditCard?.availableCredit?.let { stringResource(R.string.feature_accounts_ui_available_short) to it }
                ?: account.balanceInPrimaryCurrency?.let { null to it }
            if (secondary != null) {
                Row(horizontalArrangement = Arrangement.spacedBy(dims.spacing.xs)) {
                    secondary.first?.let {
                        Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    MoneyText(
                        money = secondary.second,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}
