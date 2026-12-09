package com.usesecuro.feature.accounts.ui.detail

import androidx.compose.foundation.background
import com.usesecuro.core.ui.category.TransferAvatar
import com.usesecuro.core.ui.category.CategoryAvatar
import com.usesecuro.core.ui.money.AmountSign
import com.usesecuro.core.ui.money.signedAmount
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import com.usesecuro.core.ui.transition.ContainerTransform
import com.usesecuro.core.ui.transition.containerTransformSource
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import kotlinx.datetime.toJavaLocalDate
import com.usesecuro.core.designsystem.theme.SecuroTheme
import com.usesecuro.core.designsystem.theme.dims
import com.usesecuro.feature.accounts.ui.R
import com.usesecuro.feature.transactions.repositoryapi.Transaction
import com.usesecuro.feature.transactions.repositoryapi.TransactionType
import androidx.compose.ui.platform.LocalLocale
import com.usesecuro.core.designsystem.icon.SecuroIcons
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.graphics.vector.ImageVector

/**
 * The account's latest transactions saved on the device, newest first; a tap opens one. With
 * none yet, [onImport] (when given) offers to bring the history in from a statement file.
 */
@Composable
internal fun LatestTransactionsCard(
    transactions: List<Transaction>,
    onOpen: (String) -> Unit,
    modifier: Modifier = Modifier,
    onImport: (() -> Unit)? = null,
) {
    val dims = MaterialTheme.dims
    val locale = LocalLocale.current.platformLocale
    val dates = remember(locale) {
        DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(locale)
    }
    DetailCard(title = stringResource(R.string.feature_accounts_ui_latest_transactions)) {
        if (transactions.isEmpty()) {
            Text(
                stringResource(R.string.feature_accounts_ui_latest_transactions_empty),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            // An account added by hand starts empty, and this is where people look for its
            // history: the import sits here at full width instead of only as a top-bar icon.
            onImport?.let { import ->
                OutlinedButton(onClick = import, modifier = Modifier.fillMaxWidth()) {
                    Icon(
                        ImageVector.vectorResource(SecuroIcons.Import),
                        contentDescription = null,
                        modifier = Modifier.size(ButtonDefaults.IconSize),
                    )
                    Spacer(Modifier.width(ButtonDefaults.IconSpacing))
                    Text(stringResource(R.string.feature_accounts_ui_import_statement))
                }
            }
        }
        transactions.forEach { transaction ->
            val sign = when {
                transaction.transfer != null -> AmountSign.NONE
                transaction.type == TransactionType.CREDIT -> AmountSign.IN
                else -> AmountSign.OUT
            }
            // The transaction's form grows out of this row, as it does from the Transactions list,
            // in the card's color so it covers what it passes over while it grows.
            Row(
                modifier
                    .then(containerTransformSource(ContainerTransform.transaction(transaction.id)))
                    .background(MaterialTheme.colorScheme.surfaceContainerLow)
                    .fillMaxWidth()
                    .clickable { onOpen(transaction.id) }
                    .padding(vertical = dims.spacing.xs),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(dims.spacing.m),
            ) {
                // The same avatar and amount as the Transactions list.
                if (transaction.transfer != null) {
                    TransferAvatar()
                } else {
                    CategoryAvatar(
                        icon = transaction.categoryIcon,
                        color = transaction.categoryColor ?: UNCATEGORIZED_COLOR,
                    )
                }
                Column(Modifier.weight(1f)) {
                    Text(
                        transaction.description,
                        style = MaterialTheme.typography.bodyLarge,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        transaction.date.toJavaLocalDate().format(dates),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Text(
                    signedAmount(transaction.amount, sign),
                    style = MaterialTheme.typography.titleSmall,
                    color = when {
                        transaction.isIgnored -> MaterialTheme.colorScheme.outline
                        sign == AmountSign.NONE -> MaterialTheme.colorScheme.onSurface
                        sign == AmountSign.IN -> SecuroTheme.extendedColors.income
                        else -> SecuroTheme.extendedColors.expense
                    },
                )
            }
        }
    }
}

/** A transaction without a category: slate, as in the Transactions list. */
private const val UNCATEGORIZED_COLOR = "#94A3B8"
