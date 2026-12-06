package com.usesecuro.feature.transactions.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import com.usesecuro.core.designsystem.component.TileCard
import com.usesecuro.core.designsystem.component.atLeastSquare
import com.usesecuro.core.designsystem.theme.dims
import com.usesecuro.core.ui.category.CategoryAvatar
import com.usesecuro.core.ui.category.TransferAvatar
import com.usesecuro.core.ui.format.readAs
import com.usesecuro.core.ui.format.spokenArrows
import com.usesecuro.feature.transactions.repositoryapi.Transaction

/**
 * One transaction as a square-like card, for the grid of tiles on wide windows: its category (or a
 * checkbox while [selecting]) at the top, then what it was and where, its badges, and the amount at
 * the bottom. At least as tall as it is wide; a long description or many badges make it taller.
 * Clicks and long presses work as on [TransactionRow].
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun TransactionTile(
    transaction: Transaction,
    onClick: () -> Unit,
    onDiscard: () -> Unit,
    modifier: Modifier = Modifier,
    selecting: Boolean = false,
    selected: Boolean = false,
    onLongClick: (() -> Unit)? = null,
) {
    val dims = MaterialTheme.dims
    TileCard(modifier, selected = selected) {
        // The whole card is the touch target, with its ripple: not only where the text reaches.
        Column(
            Modifier
                .fillMaxWidth()
                .atLeastSquare()
                .combinedClickable(
                    onClick = onClick,
                    onLongClick = onLongClick,
                    onLongClickLabel = onLongClick?.let { stringResource(R.string.feature_transactions_ui_select) },
                )
                .padding(dims.spacing.l),
            verticalArrangement = Arrangement.spacedBy(dims.spacing.xs),
        ) {
            when {
                selecting && !transaction.isShared -> Checkbox(
                    checked = selected,
                    onCheckedChange = { onClick() },
                    modifier = Modifier.size(dims.avatar.medium),
                )
                transaction.transfer != null -> TransferAvatar()
                else -> CategoryAvatar(icon = transaction.categoryIcon, color = transaction.categoryColor ?: UNCATEGORIZED_COLOR)
            }
            Spacer(Modifier.size(dims.spacing.xs))
            Text(
                transaction.description.ifBlank { stringResource(R.string.feature_transactions_ui_no_description) },
                style = MaterialTheme.typography.titleSmall,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            val subtitle = subtitle(transaction)
            Text(
                subtitle,
                Modifier.readAs(spokenArrows(subtitle)),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Badges(transaction)
            // The amount sits at the bottom, however much text there is above it.
            Spacer(Modifier.weight(1f))
            Text(
                amountLabel(transaction),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.SemiBold,
                color = amountColor(transaction),
                maxLines = 1,
            )
            transaction.amountInPrimaryCurrency?.let { primary -> PrimaryAmount(primary, transaction.isFxEstimate) }
            ReimbursementNote(transaction)
            SyncNote(transaction, onDiscard, inset = false)
        }
    }
}
