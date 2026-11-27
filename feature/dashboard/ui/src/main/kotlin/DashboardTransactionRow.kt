package com.usesecuro.feature.dashboard.ui

import com.usesecuro.core.ui.money.AmountSign
import com.usesecuro.core.ui.money.signedAmount
import com.usesecuro.core.designsystem.theme.contentWidth
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Sell
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import kotlinx.datetime.toJavaLocalDate
import com.usesecuro.core.designsystem.theme.SecuroTheme
import com.usesecuro.core.designsystem.theme.dims
import com.usesecuro.core.ui.category.CategoryAvatar
import com.usesecuro.feature.transactions.repositoryapi.Transaction
import com.usesecuro.feature.transactions.repositoryapi.TransactionType
import java.time.format.DateTimeFormatter

/**
 * A transaction in the Dashboard's lists (the calendar's days, a donut slice): its category, the
 * description, "date · category · account" and the amount. [icon] and [color] override the row's
 * own category look when the caller knows it better. A long press ([onLongClick]) starts a selection;
 * [selected] rows are tinted.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun DashboardTransactionRow(
    transaction: Transaction,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: String? = null,
    color: String? = null,
    selected: Boolean = false,
    onLongClick: (() -> Unit)? = null,
    /** When set, a trailing button to give an uncategorized row a category (Securo 0.22 #1720). */
    onSetCategory: (() -> Unit)? = null,
) {
    val dims = MaterialTheme.dims
    val locale = LocalLocale.current.platformLocale
    val formatter = remember(locale) { DateTimeFormatter.ofPattern("d MMM", locale) }
    val isIncome = transaction.type == TransactionType.CREDIT
    Column(modifier.contentWidth()) {
        Row(
            Modifier
                .fillMaxWidth()
                .then(if (selected) Modifier.background(MaterialTheme.colorScheme.secondaryContainer) else Modifier)
                .combinedClickable(onClick = onClick, onLongClick = onLongClick)
                .padding(horizontal = dims.spacing.l, vertical = dims.spacing.sPlus),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(dims.spacing.m),
        ) {
            CategoryAvatar(
                icon ?: transaction.categoryIcon,
                color ?: transaction.categoryColor ?: NO_CATEGORY_COLOR
            )
            Column(Modifier.weight(1f)) {
                Text(
                    transaction.description.ifBlank { "—" },
                    style = MaterialTheme.typography.bodyLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    listOfNotNull(
                        transaction.date.toJavaLocalDate().format(formatter),
                        transaction.categoryName,
                        transaction.accountName
                    ).joinToString(" · "),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            // Signed like the Transactions list's rows.
            Text(
                signedAmount(transaction.amount, if (isIncome) AmountSign.IN else AmountSign.OUT),
                style = MaterialTheme.typography.titleSmall,
                color = if (isIncome) SecuroTheme.extendedColors.income else SecuroTheme.extendedColors.expense,
            )
            if (onSetCategory != null) {
                IconButton(onClick = onSetCategory) {
                    Icon(
                        Icons.Rounded.Sell,
                        contentDescription = stringResource(R.string.feature_dashboard_ui_set_category),
                    )
                }
            }
        }
        HorizontalDivider(
            Modifier.padding(start = dims.layout.dividerInset),
            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
        )
    }
}

/** Slate 400, the web's color for a row without a category. */
private const val NO_CATEGORY_COLOR = "#94A3B8"
