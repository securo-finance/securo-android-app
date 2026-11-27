package com.usesecuro.feature.invoices.ui.list

import com.usesecuro.core.designsystem.theme.CappedFontScale
import com.usesecuro.core.designsystem.component.SecuroCard
import com.usesecuro.core.ui.form.SegmentedLabel
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowDropDown
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import kotlinx.datetime.LocalDate
import kotlinx.datetime.toJavaLocalDate
import com.usesecuro.core.designsystem.theme.SecuroTheme
import com.usesecuro.core.designsystem.theme.dims
import com.usesecuro.core.ui.badge.StatusBadge
import com.usesecuro.core.ui.money.LocalHideAmounts
import com.usesecuro.core.ui.money.MASKED_AMOUNT
import com.usesecuro.core.ui.money.MoneyText
import com.usesecuro.feature.invoices.repositoryapi.AgingBuckets
import com.usesecuro.feature.invoices.repositoryapi.Invoice
import com.usesecuro.feature.invoices.repositoryapi.InvoiceDirection
import com.usesecuro.feature.invoices.repositoryapi.InvoiceFilter
import com.usesecuro.feature.invoices.repositoryapi.InvoiceState
import com.usesecuro.feature.invoices.repositoryapi.InvoiceSummary
import com.usesecuro.feature.invoices.ui.R
import com.usesecuro.feature.invoices.ui.color
import com.usesecuro.feature.invoices.ui.labelRes
import com.usesecuro.feature.invoices.ui.moneyOrNull
import com.usesecuro.feature.invoices.ui.numberText
import java.math.BigDecimal
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

/** Money to collect, or bills to pay: the list, the summary and the filters all follow it. */
@Composable
internal fun DirectionToggle(
    direction: InvoiceDirection,
    onSelect: (InvoiceDirection) -> Unit,
    modifier: Modifier = Modifier
) {
    SingleChoiceSegmentedButtonRow(modifier.fillMaxWidth()) {
        InvoiceDirection.entries.forEachIndexed { index, option ->
            SegmentedButton(
                selected = direction == option,
                onClick = { onSelect(option) },
                shape = SegmentedButtonDefaults.itemShape(index, InvoiceDirection.entries.size),
            ) {
                SegmentedLabel(stringResource(if (option == InvoiceDirection.RECEIVABLE) R.string.feature_invoices_ui_receivable else R.string.feature_invoices_ui_payable))
            }
        }
    }
}

/** What's still owed, how much of it is late, what came in this month, and the aging by days late. */
@Composable
internal fun SummaryCard(
    summary: InvoiceSummary,
    direction: InvoiceDirection,
    currency: String?,
    modifier: Modifier = Modifier
) {
    val dims = MaterialTheme.dims
    val receivable = direction == InvoiceDirection.RECEIVABLE
    SecuroCard(modifier.fillMaxWidth()) {
        Column(
            Modifier.padding(dims.spacing.l),
            verticalArrangement = Arrangement.spacedBy(dims.spacing.s)
        ) {
            Text(
                stringResource(if (receivable) R.string.feature_invoices_ui_outstanding_receivable else R.string.feature_invoices_ui_outstanding_payable),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Amount(summary.outstanding, currency, style = MaterialTheme.typography.headlineSmall)
            Row(horizontalArrangement = Arrangement.spacedBy(dims.spacing.l)) {
                Column(Modifier.weight(1f)) {
                    Text(
                        pluralStringResource(
                            R.plurals.feature_invoices_ui_overdue_count,
                            summary.overdueCount,
                            summary.overdueCount
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Amount(
                        summary.overdueAmount,
                        currency,
                        color = if (summary.overdueCount > 0) MaterialTheme.colorScheme.error else Color.Unspecified
                    )
                }
                Column(Modifier.weight(1f)) {
                    Text(
                        stringResource(if (receivable) R.string.feature_invoices_ui_received_month else R.string.feature_invoices_ui_paid_month),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Amount(summary.receivedThisMonth, currency)
                }
            }
            AgingBar(summary.buckets)
            AgingLegend(summary.buckets, currency)
        }
    }
}

/** The aging buckets, oldest last, as one bar whose parts are their shares of what's owed. */
@Composable
private fun AgingBar(buckets: AgingBuckets, modifier: Modifier = Modifier) {
    val dims = MaterialTheme.dims
    val parts = buckets.parts()
    val sum = parts.fold(BigDecimal.ZERO) { total, (_, amount) -> total + amount }
    Row(
        modifier
            .fillMaxWidth()
            .height(dims.bar.regular)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.surfaceVariant),
    ) {
        if (sum.signum() > 0) {
            parts.filter { it.second.signum() > 0 }.forEach { (bucket, amount) ->
                Box(
                    Modifier.weight(amount.toFloat() / sum.toFloat()).height(dims.bar.regular)
                        .background(bucket.color())
                )
            }
        }
    }
}

@Composable
private fun AgingLegend(buckets: AgingBuckets, currency: String?, modifier: Modifier = Modifier) {
    val dims = MaterialTheme.dims
    Column(modifier, verticalArrangement = Arrangement.spacedBy(dims.spacing.xxs)) {
        buckets.parts().forEach { (bucket, amount) ->
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(dims.spacing.s)
            ) {
                Box(Modifier.size(dims.chart.legendDot).background(bucket.color(), CircleShape))
                Text(
                    stringResource(bucket.labelRes),
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.weight(1f)
                )
                Amount(amount, currency, style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}

private enum class AgingBucket(val labelRes: Int) {
    CURRENT(R.string.feature_invoices_ui_aging_current),
    DAYS_1_30(R.string.feature_invoices_ui_aging_1_30),
    DAYS_31_60(R.string.feature_invoices_ui_aging_31_60),
    DAYS_61_90(R.string.feature_invoices_ui_aging_61_90),
    OVER_90(R.string.feature_invoices_ui_aging_over_90),
}

private fun AgingBuckets.parts(): List<Pair<AgingBucket, BigDecimal>> = listOf(
    AgingBucket.CURRENT to current,
    AgingBucket.DAYS_1_30 to days1To30,
    AgingBucket.DAYS_31_60 to days31To60,
    AgingBucket.DAYS_61_90 to days61To90,
    AgingBucket.OVER_90 to over90,
)

/** Quiet when on time, warmer as it gets older. */
@Composable
@ReadOnlyComposable
private fun AgingBucket.color(): Color = when (this) {
    AgingBucket.CURRENT -> SecuroTheme.extendedColors.income
    AgingBucket.DAYS_1_30 -> SecuroTheme.extendedColors.warning
    AgingBucket.DAYS_31_60 -> SecuroTheme.extendedColors.warning.copy(alpha = OLDER_ALPHA)
    AgingBucket.DAYS_61_90 -> MaterialTheme.colorScheme.error.copy(alpha = OLDER_ALPHA)
    AgingBucket.OVER_90 -> MaterialTheme.colorScheme.error
}

private const val OLDER_ALPHA = 0.7f

/** The year menu, then a chip per state with how many it lists. */
@Composable
internal fun FilterBar(
    uiState: InvoicesUiState,
    onFilter: (InvoiceFilter) -> Unit,
    onYear: (Int?) -> Unit,
    modifier: Modifier = Modifier
) {
    val dims = MaterialTheme.dims
    // Wraps instead of scrolling sideways: a horizontal scroll inside the screen took swipes
    // meant for the tabs (and hid the chips past the edge).
    FlowRow(
        modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(dims.spacing.s),
        verticalArrangement = Arrangement.spacedBy(dims.spacing.xs),
        itemVerticalAlignment = Alignment.CenterVertically,
    ) {
        YearChip(uiState.year, uiState.years, onYear)
        InvoiceFilter.entries.forEach { filter ->
            val count = uiState.counts[filter]
            FilterChip(
                selected = uiState.filter == filter,
                onClick = { onFilter(filter) },
                label = {
                    Text(
                        count?.let {
                            stringResource(
                                R.string.feature_invoices_ui_filter_count,
                                stringResource(filter.labelRes),
                                it
                            )
                        }
                            ?: stringResource(filter.labelRes),
                    )
                },
            )
        }
    }
}

@Composable
private fun YearChip(
    year: Int?,
    years: List<Int>,
    onYear: (Int?) -> Unit,
    modifier: Modifier = Modifier
) {
    var open by rememberSaveable { mutableStateOf(false) }
    Box(modifier) {
        FilterChip(
            selected = year != null,
            onClick = { open = true },
            label = {
                Text(
                    year?.toString() ?: stringResource(R.string.feature_invoices_ui_all_years)
                )
            },
            trailingIcon = { Icon(Icons.Rounded.ArrowDropDown, contentDescription = null) },
        )
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            // A window of its own: cap the text like the main window (MainActivity's CappedFontScale).
            CappedFontScale {
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.feature_invoices_ui_all_years)) },
                    onClick = {
                        open = false
                        onYear(null)
                    },
                )
                years.forEach { option ->
                    DropdownMenuItem(
                        text = { Text(option.toString()) },
                        onClick = {
                            open = false
                            onYear(option)
                        },
                    )
                }
            }
        }
    }
}

/** One invoice: client, number and dates, then total, balance and state. */
@Composable
internal fun InvoiceRow(
    invoice: Invoice,
    settingsPrefix: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val dims = MaterialTheme.dims
    Card(
        modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(dims.corner.largePlus))
            .clickable(onClick = onClick),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
    ) {
        Column(
            Modifier.padding(dims.spacing.l),
            verticalArrangement = Arrangement.spacedBy(dims.spacing.xs)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(dims.spacing.s)
            ) {
                Text(
                    invoice.payeeName ?: stringResource(
                        if (invoice.direction == InvoiceDirection.PAYABLE) R.string.feature_invoices_ui_no_supplier else R.string.feature_invoices_ui_no_client,
                    ),
                    style = MaterialTheme.typography.titleSmall,
                    color = if (invoice.payeeName == null) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Amount(invoice.total, invoice.currency, style = MaterialTheme.typography.titleSmall)
            }
            Text(
                stringResource(
                    R.string.feature_invoices_ui_row_dates,
                    invoice.numberText(settingsPrefix),
                    formatDate(invoice.issueDate),
                    formatDate(invoice.nextDueDate ?: invoice.dueDate),
                ),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(dims.spacing.s)
            ) {
                StateBadge(invoice.state, invoice.daysOverdue)
                Spacer(Modifier.weight(1f))
                if (invoice.state.isOutstanding && invoice.balance.compareTo(invoice.total) != 0) {
                    Text(
                        stringResource(R.string.feature_invoices_ui_balance),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Amount(
                        invoice.balance,
                        invoice.currency,
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
        }
    }
}

/** The state, with how many days late when overdue. */
@Composable
internal fun StateBadge(state: InvoiceState, daysOverdue: Int, modifier: Modifier = Modifier) {
    val label = if (state == InvoiceState.OVERDUE && daysOverdue > 0) {
        pluralStringResource(R.plurals.feature_invoices_ui_days_overdue, daysOverdue, daysOverdue)
    } else {
        stringResource(state.labelRes)
    }
    StatusBadge(label, state.color(), modifier)
}

/** An amount in its currency; plain digits when the code isn't an ISO one (masked all the same). */
@Composable
internal fun Amount(
    amount: BigDecimal,
    currency: String?,
    modifier: Modifier = Modifier,
    style: TextStyle = MaterialTheme.typography.bodyMedium,
    color: Color = Color.Unspecified,
) {
    val money = moneyOrNull(amount, currency)
    when {
        money != null -> MoneyText(money, modifier = modifier, style = style, color = color)
        LocalHideAmounts.current -> Text(
            MASKED_AMOUNT,
            modifier = modifier,
            style = style,
            color = color
        )

        else -> Text(amount.toPlainString(), modifier = modifier, style = style, color = color)
    }
}

@Composable
internal fun formatDate(date: LocalDate): String {
    val locale = LocalLocale.current.platformLocale
    val formatter = remember(locale) {
        DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(locale)
    }
    return formatter.format(date.toJavaLocalDate())
}
