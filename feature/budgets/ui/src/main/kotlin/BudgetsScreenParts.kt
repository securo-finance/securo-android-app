package com.usesecuro.feature.budgets.ui

import com.usesecuro.core.designsystem.component.SecuroCard
import com.usesecuro.core.ui.layout.SectionHeading
import com.usesecuro.core.ui.transition.ContainerTransform
import com.usesecuro.core.ui.transition.containerTransformSource
import com.usesecuro.core.designsystem.theme.contentWidth
import androidx.compose.runtime.ReadOnlyComposable
import com.usesecuro.core.ui.workspace.LocalWorkspaceAccess
import com.usesecuro.core.designsystem.theme.dims
import com.usesecuro.core.ui.state.EmptyState
import com.usesecuro.core.ui.money.MASKED_AMOUNT
import com.usesecuro.core.ui.time.UpdatedAgo
import com.usesecuro.core.ui.time.rememberUpdatedAgo
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import com.usesecuro.core.designsystem.icon.SecuroIcons
import com.usesecuro.core.designsystem.theme.SecuroTheme
import com.usesecuro.core.model.Money
import com.usesecuro.core.model.SyncState
import com.usesecuro.core.ui.category.CategoryAvatar
import com.usesecuro.core.ui.format.formatPercent
import com.usesecuro.core.ui.money.LocalHideAmounts
import com.usesecuro.core.ui.money.MoneyText
import com.usesecuro.core.ui.money.format
import com.usesecuro.core.ui.progress.LimitProgressBar
import com.usesecuro.feature.budgets.repositoryapi.BudgetLine
import com.usesecuro.feature.budgets.repositoryapi.BudgetStatus
import com.usesecuro.feature.budgets.repositoryapi.BudgetSyncError
import com.usesecuro.feature.budgets.repositoryapi.BudgetsError

@Composable
internal fun BudgetRow(line: BudgetLine, onClick: () -> Unit, onDiscard: () -> Unit) {
    val dims = MaterialTheme.dims
    val locale = LocalLocale.current.platformLocale
    val budget = line.budget ?: return
    val remaining = line.remaining ?: return
    val statusColor = when (line.status) {
        BudgetStatus.OVER -> SecuroTheme.extendedColors.expense
        BudgetStatus.WARNING -> SecuroTheme.extendedColors.warning
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    // The budget's editor grows out of this card.
    Card(
        modifier = Modifier
            .contentWidth()
            .then(containerTransformSource(ContainerTransform.budget(budget.id)))
            .clickable(onClick = onClick),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = CardDefaults.outlinedCardBorder(),
    ) {
        Column(
            Modifier.padding(dims.spacing.l),
            verticalArrangement = Arrangement.spacedBy(dims.spacing.s)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(dims.spacing.m)
            ) {
                CategoryAvatar(line.categoryIcon, line.categoryColor)
                Column(Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(dims.spacing.xs)
                    ) {
                        Text(
                            line.categoryName,
                            style = MaterialTheme.typography.titleSmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                        if (budget.isRecurring) {
                            Icon(
                                painterResource(SecuroIcons.Repeat),
                                contentDescription = stringResource(R.string.feature_budgets_ui_recurring),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(dims.icon.small),
                            )
                        }
                    }
                    // The group under the name, unless it only repeats it ("Transport / Transport").
                    line.groupName?.takeUnless { it.equals(line.categoryName, ignoreCase = true) }
                        ?.let {
                            Text(
                                it,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                }
                Column(horizontalAlignment = Alignment.End) {
                    MoneyText(line.spent, style = MaterialTheme.typography.titleSmall)
                    Text(
                        stringResource(
                            R.string.feature_budgets_ui_of_amount,
                            amountText(budget.amount)
                        ),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            LimitProgressBar(
                fraction = (line.usedFraction ?: 0.0).toFloat(),
                modifier = Modifier.fillMaxWidth().height(dims.bar.regular),
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = if (remaining.amount.signum() < 0) {
                        stringResource(
                            R.string.feature_budgets_ui_over,
                            amountText(remaining.abs())
                        )
                    } else {
                        stringResource(R.string.feature_budgets_ui_left, amountText(remaining))
                    },
                    style = MaterialTheme.typography.labelLarge,
                    color = statusColor,
                    modifier = Modifier.weight(1f),
                )
                line.usedFraction?.let {
                    Text(
                        // "50% used", like the month's summary.
                        stringResource(R.string.feature_budgets_ui_used, formatPercent(it, locale)),
                        style = MaterialTheme.typography.labelLarge,
                        color = statusColor
                    )
                }
            }
            SyncNote(budget.syncState, budget.syncError, onDiscard)
        }
    }
}

@Composable
internal fun SyncNote(state: SyncState, error: BudgetSyncError?, onDiscard: () -> Unit) {
    when (state) {
        SyncState.PENDING_CREATE, SyncState.PENDING_UPDATE -> Text(
            stringResource(R.string.feature_budgets_ui_pending),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.primary,
        )

        SyncState.CONFLICT -> Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                stringResource(
                    when (error) {
                        BudgetSyncError.DUPLICATE -> R.string.feature_budgets_ui_conflict_duplicate
                        BudgetSyncError.READ_ONLY -> R.string.feature_budgets_ui_conflict_read_only
                        else -> R.string.feature_budgets_ui_conflict
                    },
                ),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.weight(1f),
            )
            TextButton(onClick = onDiscard) { Text(stringResource(R.string.feature_budgets_ui_discard)) }
        }

        else -> Unit
    }
}

@Composable
internal fun UnbudgetedRow(line: BudgetLine, onSetBudget: () -> Unit) {
    val dims = MaterialTheme.dims
    SecuroCard(Modifier.contentWidth()) {
        Row(
            Modifier.padding(
                start = dims.spacing.l,
                top = dims.spacing.s,
                end = dims.spacing.s,
                bottom = dims.spacing.s
            ),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(dims.spacing.m),
        ) {
            CategoryAvatar(line.categoryIcon, line.categoryColor, size = dims.avatar.small)
            Column(Modifier.weight(1f)) {
                Text(
                    line.categoryName,
                    style = MaterialTheme.typography.bodyMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                MoneyText(
                    line.spent,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (LocalWorkspaceAccess.current.canWrite) TextButton(onClick = onSetBudget) {
                Text(
                    stringResource(R.string.feature_budgets_ui_set_budget)
                )
            }
        }
    }
}

/**
 * No budgets this month: the message centered across the width, with "Add budget" and, under it,
 * [options] (the budget options: suggestions, copying a month, the outlook), which the "Budgets"
 * heading carries when there are budgets.
 */
@Composable
internal fun BudgetsEmptyState(
    onAdd: () -> Unit,
    modifier: Modifier = Modifier,
    options: (@Composable () -> Unit)? = null,
) {
    val dims = MaterialTheme.dims
    Column(
        modifier.fillMaxWidth().padding(vertical = dims.spacing.xxxl),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(dims.spacing.s, Alignment.CenterVertically),
    ) {
        EmptyState(
            message = stringResource(R.string.feature_budgets_ui_empty_body),
            title = stringResource(R.string.feature_budgets_ui_empty_title),
            actionText = if (LocalWorkspaceAccess.current.canWrite) stringResource(R.string.feature_budgets_ui_add) else null,
            onAction = onAdd,
            modifier = Modifier.contentWidth(),
            icon = painterResource(SecuroIcons.Budgets),
        )
        options?.invoke()
    }
}

@Composable
internal fun SectionHeader(
    text: Int,
    modifier: Modifier = Modifier,
    action: (@Composable () -> Unit)? = null
) {
    val dims = MaterialTheme.dims
    Row(
        modifier.contentWidth().padding(top = dims.spacing.s),
        verticalAlignment = Alignment.CenterVertically
    ) {
        SectionHeading(stringResource(text), modifier = Modifier.weight(1f))
        // Securo's budget actions (suggest, copy forward, outlook) sit at the end of the "Budgets" heading.
        action?.invoke()
    }
}

@Composable
internal fun UpdatedLine(fetchedAt: Long) {
    val text = when (val ago = rememberUpdatedAgo(fetchedAt)) {
        UpdatedAgo.JustNow -> stringResource(R.string.feature_budgets_ui_updated_now)
        is UpdatedAgo.Minutes -> pluralStringResource(
            R.plurals.feature_budgets_ui_updated_minutes,
            ago.minutes,
            ago.minutes
        )

        UpdatedAgo.At -> stringResource(
            R.string.feature_budgets_ui_updated_at,
            java.time.Instant.ofEpochMilli(fetchedAt).atZone(java.time.ZoneId.systemDefault())
                .format(java.time.format.DateTimeFormatter.ofLocalizedDateTime(java.time.format.FormatStyle.SHORT)),
        )
    }
    Text(
        text,
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.contentWidth()
    )
}

/** An amount for use inside sentences; masked in privacy mode, like [MoneyText]. */
@Composable
@ReadOnlyComposable
internal fun amountText(money: Money): String {
    val locale = LocalLocale.current.platformLocale
    return if (LocalHideAmounts.current) MASKED_AMOUNT else money.format(locale)
}

internal fun Money.abs() = copy(amount = amount.abs())

internal val BudgetsError.messageRes: Int
    get() = when (this) {
        BudgetsError.OFFLINE -> R.string.feature_budgets_ui_error_offline
        BudgetsError.UNTRUSTED_CERTIFICATE -> R.string.feature_budgets_ui_error_certificate
        BudgetsError.READ_ONLY -> R.string.feature_budgets_ui_error_read_only
        BudgetsError.NOT_FOUND, BudgetsError.REJECTED, BudgetsError.SERVER_ERROR -> R.string.feature_budgets_ui_error_server
        BudgetsError.UNSUPPORTED -> R.string.feature_budgets_ui_error_unsupported
    }
