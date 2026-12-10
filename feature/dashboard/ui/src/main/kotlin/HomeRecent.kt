package com.usesecuro.feature.dashboard.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.PreviewLightDark
import com.usesecuro.core.designsystem.theme.SecuroTheme
import com.usesecuro.core.designsystem.theme.dims
import com.usesecuro.core.ui.category.CategoryAvatar
import com.usesecuro.core.ui.money.AmountSign
import com.usesecuro.core.ui.money.signedAmount
import com.usesecuro.core.ui.transition.ContainerTransform
import com.usesecuro.core.ui.transition.containerTransformSource
import com.usesecuro.feature.transactions.repositoryapi.Transaction
import com.usesecuro.feature.transactions.repositoryapi.TransactionType
import java.time.format.DateTimeFormatter
import kotlinx.datetime.LocalDate
import kotlinx.datetime.toJavaLocalDate

/**
 * The month's latest transactions, newest first, up to [MAX_RECENT] (Securo's "Period Transactions"
 * widget): "did that payment go through?" answered on Home, without switching sections. A row
 * opens the transaction; "View all" opens the month's full list.
 */
@Composable
internal fun RecentTransactionsCard(
    transactions: List<Transaction>,
    onOpen: (String) -> Unit,
    onViewAll: () -> Unit,
) {
    DashboardCard(title = R.string.feature_dashboard_ui_recent, action = { ViewAllButton(onViewAll) }) {
        Column {
            transactions.forEach { RecentRow(it, onClick = { onOpen(it.id) }) }
        }
    }
}

/** A recent transaction: its category, the description over "date · category", the signed amount. */
@Composable
private fun RecentRow(transaction: Transaction, onClick: () -> Unit) {
    val dims = MaterialTheme.dims
    val locale = LocalLocale.current.platformLocale
    val dateFormat = remember(locale) { DateTimeFormatter.ofPattern("d MMM", locale) }
    val isIncome = transaction.type == TransactionType.CREDIT
    // A transfer moves money between the user's own accounts: no sign, no income or expense color,
    // as in an account's list.
    val isTransfer = transaction.transfer != null
    // The transaction's form grows out of this row, as it does from the Transactions list. The row
    // carries the card's color so, while it grows, it covers what it passes over instead of
    // drawing its text on top of the card's title.
    Row(
        Modifier
            .then(containerTransformSource(ContainerTransform.transaction(transaction.id)))
            .background(MaterialTheme.colorScheme.surface)
            .fillMaxWidth()
            .heightIn(min = dims.layout.minTouchTarget)
            .clip(MaterialTheme.shapes.small)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(vertical = dims.spacing.xs),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(dims.spacing.m),
    ) {
        CategoryAvatar(
            transaction.categoryIcon,
            transaction.categoryColor ?: NO_CATEGORY_HEX,
            size = dims.avatar.small,
        )
        Column(Modifier.weight(1f)) {
            Text(
                transaction.description.ifBlank { "—" },
                style = MaterialTheme.typography.bodyMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                listOfNotNull(transaction.date.toJavaLocalDate().format(dateFormat), transaction.categoryName)
                    .joinToString(" · "),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Text(
            signedAmount(
                transaction.amount,
                when {
                    isTransfer -> AmountSign.NONE
                    isIncome -> AmountSign.IN
                    else -> AmountSign.OUT
                },
            ),
            style = MaterialTheme.typography.bodyMedium,
            color = when {
                isTransfer -> MaterialTheme.colorScheme.onSurface
                isIncome -> SecuroTheme.extendedColors.income
                else -> SecuroTheme.extendedColors.expense
            },
        )
    }
}

/** A list card's way to the whole list, in its title row like the web's widgets. */
@Composable
internal fun ViewAllButton(onClick: () -> Unit) {
    // No end padding: the arrow lines up with the amounts' edge below it.
    TextButton(onClick = onClick, contentPadding = PaddingValues(start = MaterialTheme.dims.spacing.s)) {
        Text(stringResource(R.string.feature_dashboard_ui_view_all))
        Icon(
            Icons.AutoMirrored.Rounded.KeyboardArrowRight,
            contentDescription = null,
            modifier = Modifier.padding(start = MaterialTheme.dims.spacing.xs).size(MaterialTheme.dims.icon.medium),
        )
    }
}

/**
 * The month's transactions that already happened, newest first, at most [MAX_RECENT]. Those dated
 * after [today] are still to come: the Upcoming card has them. A transfer is one row, its
 * money-out side, as in the Transactions list: both sides would read as an expense and an income.
 */
internal fun recentTransactions(month: List<Transaction>, today: LocalDate): List<Transaction> {
    // Sides still to come are left out first, so a transfer whose money-out side is dated later
    // still shows its side that already happened.
    val happened = month.filter { it.date <= today }
    return happened.asSequence()
        .filter { transaction ->
            val pairId = transaction.transfer?.pairId ?: return@filter true
            val sides = happened.filter { it.transfer?.pairId == pairId }
            // A side whose counterpart isn't in the month stays.
            sides.size < 2 || (sides.firstOrNull { it.type == TransactionType.DEBIT } ?: sides.first()).id == transaction.id
        }
        .sortedByDescending { it.date }
        .take(MAX_RECENT)
        .toList()
}

/** Enough to recognize the last few days at a glance; the rest is one tap away. */
internal const val MAX_RECENT = 5

/** Slate 400, the web's color for a row without a category. */
private const val NO_CATEGORY_HEX = "#94A3B8"

@PreviewLightDark
@Composable
private fun RecentTransactionsCardPreview() {
    SecuroTheme {
        Surface(color = MaterialTheme.colorScheme.background) {
            Box(Modifier.padding(MaterialTheme.dims.spacing.l)) {
                RecentTransactionsCard(PreviewRecentTransactions, onOpen = {}, onViewAll = {})
            }
        }
    }
}
