package com.usesecuro.feature.recurring.ui

import androidx.compose.ui.res.painterResource
import com.usesecuro.core.designsystem.icon.SecuroIcons
import com.usesecuro.core.designsystem.component.SecuroCard
import com.usesecuro.core.ui.money.AmountSign
import com.usesecuro.core.ui.transition.ContainerTransform
import com.usesecuro.core.ui.transition.containerTransformSource
import com.usesecuro.core.ui.money.signedAmount
import com.usesecuro.core.ui.sheet.SheetChipGroup
import com.usesecuro.core.ui.sheet.SheetBody
import com.usesecuro.core.ui.sheet.SheetTitle
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import com.usesecuro.core.ui.sheet.SecuroBottomSheet
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.material.icons.rounded.Tune
import com.usesecuro.core.ui.layout.SectionHeading
import androidx.compose.foundation.layout.FlowRow
import com.usesecuro.core.designsystem.theme.contentWidth
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.material3.Icon
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material3.FilterChip
import com.usesecuro.core.ui.workspace.LocalWorkspaceAccess
import com.usesecuro.core.designsystem.theme.dims
import com.usesecuro.core.ui.state.EmptyState
import com.usesecuro.core.ui.badge.StatusBadge
import com.usesecuro.core.common.unit.DAYS_PER_WEEK
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import com.usesecuro.core.designsystem.theme.SecuroTheme
import com.usesecuro.core.model.SyncState
import com.usesecuro.core.ui.category.CategoryAvatar
import com.usesecuro.core.ui.money.MoneyText
import com.usesecuro.feature.recurring.repositoryapi.RecurringError
import com.usesecuro.feature.recurring.repositoryapi.RecurringFrequency
import com.usesecuro.feature.recurring.repositoryapi.RecurringTransaction
import com.usesecuro.feature.recurring.repositoryapi.RecurringType
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import kotlinx.datetime.LocalDate
import kotlinx.datetime.daysUntil
import kotlinx.datetime.toJavaLocalDate
import kotlinx.datetime.toKotlinLocalDate

@Composable
internal fun SummaryCard(
    p: RecurringPresentation,
    // The whole width instead of the content width cap (the wide grid).
    fillWidth: Boolean = false,
) {
    val dims = MaterialTheme.dims
    SecuroCard(
        (if (fillWidth) Modifier.fillMaxWidth() else Modifier.contentWidth())
            .padding(horizontal = dims.spacing.l, vertical = dims.spacing.s)
    ) {
        Column(
            Modifier.padding(dims.spacing.l),
            verticalArrangement = Arrangement.spacedBy(dims.spacing.s)
        ) {
            val thisMonth = p.totalsBasis == TotalsBasis.THIS_MONTH
            Text(
                stringResource(
                    if (thisMonth) R.string.feature_recurring_ui_this_month_total else R.string.feature_recurring_ui_per_month,
                ),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Row(horizontalArrangement = Arrangement.spacedBy(dims.spacing.xl)) {
                Column(Modifier.weight(1f)) {
                    Text(
                        stringResource(R.string.feature_recurring_ui_bills),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    MoneyText(
                        p.monthlyExpenses,
                        style = MaterialTheme.typography.titleLarge,
                        color = SecuroTheme.extendedColors.expense
                    )
                }
                Column(Modifier.weight(1f)) {
                    Text(
                        stringResource(R.string.feature_recurring_ui_income),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    MoneyText(
                        p.monthlyIncome,
                        style = MaterialTheme.typography.titleLarge,
                        color = SecuroTheme.extendedColors.income
                    )
                }
            }
            Text(
                stringResource(
                    if (thisMonth) R.string.feature_recurring_ui_this_month_hint else R.string.feature_recurring_ui_per_month_hint,
                ),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (p.unconvertedCount > 0) {
                Text(
                    pluralStringResource(
                        R.plurals.feature_recurring_ui_unconverted,
                        p.unconvertedCount,
                        p.unconvertedCount,
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = SecuroTheme.extendedColors.warning,
                )
            }
        }
    }
}

@Composable
internal fun RecurringRow(rule: RecurringTransaction, onClick: () -> Unit, onDiscard: () -> Unit) {
    val dims = MaterialTheme.dims
    // The rule's editor grows out of this row.
    Column(Modifier.contentWidth().then(containerTransformSource(ContainerTransform.recurring(rule.id)))) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onClick)
                .padding(horizontal = dims.spacing.l, vertical = dims.spacing.m),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(dims.spacing.m),
        ) {
            CategoryAvatar(icon = rule.categoryIcon, color = rule.categoryColor ?: RULE_COLOR)
            Column(
                Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(dims.spacing.xxs)
            ) {
                Text(
                    rule.description,
                    style = MaterialTheme.typography.bodyLarge,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    listOfNotNull(
                        stringResource(rule.frequency.labelRes),
                        rule.accountName
                    ).joinToString(" · "),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Badges(rule)
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    amountLabel(rule),
                    style = MaterialTheme.typography.titleSmall,
                    color = when {
                        !rule.isActive -> MaterialTheme.colorScheme.outline
                        rule.type == RecurringType.INCOME -> SecuroTheme.extendedColors.income
                        else -> SecuroTheme.extendedColors.expense
                    },
                )
                if (rule.isActive) NextOccurrence(rule)
            }
        }
        SyncNote(rule, onDiscard)
        HorizontalDivider(
            Modifier.padding(start = dims.layout.dividerInset),
            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
        )
    }
}

@Composable
internal fun NextOccurrence(rule: RecurringTransaction) {
    val next = rule.nextOccurrence ?: return
    val today = remember { java.time.LocalDate.now().toKotlinLocalDate() }
    val days = today.daysUntil(next)
    // Only the date beside the amount (a long trailing text squeezed the title onto two lines);
    // how soon it's due is a badge under the title (`Badges`).
    val text = when {
        days < 0 && !rule.autoGenerate -> stringResource(R.string.feature_recurring_ui_waiting_charge)
        days < 0 -> stringResource(R.string.feature_recurring_ui_due_past, formatDate(next))
        else -> formatDate(next)
    }
    Text(
        text,
        style = MaterialTheme.typography.labelSmall,
        color = if (days in 0..3) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

@Composable
internal fun Badges(rule: RecurringTransaction) {
    val dims = MaterialTheme.dims
    val today = remember { java.time.LocalDate.now().toKotlinLocalDate() }
    val days = rule.nextOccurrence?.takeIf { rule.isActive }?.let { today.daysUntil(it) }
    val badges = buildList {
        // Due within a week: how soon, in the accent color.
        when {
            days == null || days < 0 || days > DAYS_PER_WEEK -> Unit
            days == 0 -> add(stringResource(R.string.feature_recurring_ui_due_today) to MaterialTheme.colorScheme.primary)
            days == 1 -> add(stringResource(R.string.feature_recurring_ui_due_tomorrow) to MaterialTheme.colorScheme.primary)
            else -> add(
                pluralStringResource(
                    R.plurals.feature_recurring_ui_due_in_days,
                    days,
                    days
                ) to MaterialTheme.colorScheme.primary
            )
        }
        if (!rule.isActive) add(stringResource(R.string.feature_recurring_ui_badge_inactive) to MaterialTheme.colorScheme.onSurfaceVariant)
        if (!rule.autoGenerate) add(stringResource(R.string.feature_recurring_ui_badge_waits) to SecuroTheme.extendedColors.warning)
        rule.endDate?.let {
            add(
                stringResource(
                    R.string.feature_recurring_ui_badge_ends,
                    formatDate(it)
                ) to MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
    if (badges.isEmpty()) return
    // Wraps: "Due in 7 days" and "Ends Nov 30, 2026" don't always fit side by side.
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(dims.spacing.xs),
        verticalArrangement = Arrangement.spacedBy(dims.spacing.xs),
    ) {
        badges.forEach { (text, color) ->
            StatusBadge(text, color)
        }
    }
}

@Composable
internal fun SyncNote(rule: RecurringTransaction, onDiscard: () -> Unit, inset: Boolean = true) {
    val dims = MaterialTheme.dims
    // Lined up with a row's text, or none in a tile.
    val start = if (inset) dims.spacing.huge else 0.dp
    when (rule.syncState) {
        SyncState.PENDING_CREATE, SyncState.PENDING_UPDATE -> Text(
            stringResource(R.string.feature_recurring_ui_waiting_sync),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(start = start, bottom = dims.spacing.xsPlus),
        )

        SyncState.CONFLICT -> Row(
            Modifier.padding(start = start, end = dims.spacing.s),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                stringResource(R.string.feature_recurring_ui_conflict, rule.syncError.orEmpty()),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.weight(1f),
            )
            TextButton(onClick = onDiscard) { Text(stringResource(R.string.feature_recurring_ui_discard)) }
        }

        else -> Unit
    }
}

@Composable
internal fun SectionHeader(text: Int) {
    val dims = MaterialTheme.dims
    SectionHeading(
        stringResource(text),
        modifier = Modifier.contentWidth()
            .padding(
                start = dims.spacing.l,
                top = dims.spacing.l,
                end = dims.spacing.l,
                bottom = dims.spacing.xs
            ),
    )
}

@Composable
internal fun RecurringEmptyState(onAdd: () -> Unit) {
    val dims = MaterialTheme.dims
    EmptyState(
        message = stringResource(R.string.feature_recurring_ui_empty_body),
        title = stringResource(R.string.feature_recurring_ui_empty_title),
        actionText = if (LocalWorkspaceAccess.current.canWrite) stringResource(R.string.feature_recurring_ui_add) else null,
        onAction = onAdd,
        modifier = Modifier.contentWidth()
            .padding(horizontal = dims.spacing.l, vertical = dims.spacing.huge),
        icon = painterResource(SecuroIcons.Repeat),
    )
}

@Composable
internal fun formatDate(date: LocalDate): String {
    val locale = LocalLocale.current.platformLocale
    val formatter = remember(locale) {
        DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(locale)
    }
    return date.toJavaLocalDate().format(formatter)
}

@Composable
@ReadOnlyComposable
internal fun amountLabel(rule: RecurringTransaction): String =
    signedAmount(
        rule.amount,
        if (rule.type == RecurringType.INCOME) AmountSign.IN else AmountSign.OUT
    )


internal val RecurringFrequency.labelRes: Int
    get() = when (this) {
        RecurringFrequency.WEEKLY -> R.string.feature_recurring_ui_weekly
        RecurringFrequency.BIWEEKLY -> R.string.feature_recurring_ui_biweekly
        RecurringFrequency.MONTHLY -> R.string.feature_recurring_ui_monthly
        RecurringFrequency.QUARTERLY -> R.string.feature_recurring_ui_quarterly
        RecurringFrequency.SEMIANNUAL -> R.string.feature_recurring_ui_semiannual
        RecurringFrequency.YEARLY -> R.string.feature_recurring_ui_yearly
    }

internal val RecurringError.messageRes: Int
    get() = when (this) {
        RecurringError.OFFLINE -> R.string.feature_recurring_ui_error_offline
        RecurringError.UNTRUSTED_CERTIFICATE -> R.string.feature_recurring_ui_error_certificate
        RecurringError.READ_ONLY -> R.string.feature_recurring_ui_error_read_only
        RecurringError.DUPLICATE -> R.string.feature_recurring_ui_error_duplicate
        RecurringError.NOT_FOUND, RecurringError.REJECTED, RecurringError.SERVER_ERROR -> R.string.feature_recurring_ui_error_server
    }

/**
 * The list's filter, like the Transactions view's and the Calendar's: a filter-icon chip (selected
 * while a type is chosen) opening a sheet with All types / Income / Expenses.
 */
@Composable
internal fun TypeFilterChips(
    selected: RecurringType?,
    onSelect: (RecurringType) -> Unit,
    modifier: Modifier = Modifier
) {
    val dims = MaterialTheme.dims
    var open by rememberSaveable { mutableStateOf(false) }
    val label = stringResource(R.string.feature_recurring_ui_filters)
    Row(
        modifier = modifier.contentWidth()
            .padding(horizontal = dims.spacing.l, vertical = dims.spacing.xs),
        horizontalArrangement = Arrangement.spacedBy(dims.spacing.s),
    ) {
        FilterChip(
            selected = selected != null,
            onClick = { open = true },
            label = {
                Icon(
                    Icons.Rounded.Tune,
                    contentDescription = null,
                    modifier = Modifier.size(dims.icon.medium)
                )
            },
            modifier = Modifier.semantics { contentDescription = label },
        )
    }
    if (open) {
        SecuroBottomSheet(onDismiss = { open = false }) {
            SheetTitle(label)
            SheetBody {
                SheetChipGroup(stringResource(R.string.feature_recurring_ui_filter_type)) {
                    // "All types" clears the type: choosing the selected one again turns it off.
                    FilterChip(
                        selected = selected == null,
                        onClick = { selected?.let(onSelect) },
                        label = { Text(stringResource(R.string.feature_recurring_ui_filter_all_types)) },
                    )
                    TypeFilterChipOrder.forEach { type ->
                        FilterChip(
                            selected = type == selected,
                            onClick = { if (type != selected) onSelect(type) },
                            label = {
                                Text(
                                    stringResource(
                                        if (type == RecurringType.INCOME) R.string.feature_recurring_ui_filter_income else R.string.feature_recurring_ui_filter_expenses,
                                    ),
                                )
                            },
                        )
                    }
                }
            }
        }
    }
}

/** Income first, as asked: [Income | Expenses]. */
private val TypeFilterChipOrder = listOf(RecurringType.INCOME, RecurringType.EXPENSE)

/** A rule without a category's avatar color. */
internal const val RULE_COLOR = "#6366F1"
