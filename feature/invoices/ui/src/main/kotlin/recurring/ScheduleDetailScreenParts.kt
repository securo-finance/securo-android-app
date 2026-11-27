package com.usesecuro.feature.invoices.ui.recurring

import com.usesecuro.core.designsystem.component.SecuroCard
import com.usesecuro.core.ui.sheet.SheetBody
import com.usesecuro.core.ui.sheet.SheetTitle
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import com.usesecuro.core.designsystem.component.ShimmerLines
import com.usesecuro.core.designsystem.theme.dims
import com.usesecuro.core.ui.badge.StatusBadge
import com.usesecuro.core.ui.dialog.SecuroAlertDialog
import com.usesecuro.core.ui.form.DatePickerField
import com.usesecuro.core.ui.form.SheetOption
import com.usesecuro.core.ui.form.SheetSelectField
import com.usesecuro.core.ui.sheet.SecuroBottomSheet
import com.usesecuro.feature.invoices.repositoryapi.Invoice
import com.usesecuro.feature.invoices.repositoryapi.InvoiceSchedule
import com.usesecuro.feature.invoices.repositoryapi.ScheduleEndReason
import com.usesecuro.feature.invoices.repositoryapi.ScheduleEndType
import com.usesecuro.feature.invoices.repositoryapi.ScheduleStatus
import com.usesecuro.feature.invoices.repositoryapi.ScheduleTerm
import com.usesecuro.feature.invoices.ui.R
import com.usesecuro.feature.invoices.ui.color
import com.usesecuro.feature.invoices.ui.invoicesErrorText
import com.usesecuro.feature.invoices.ui.labelRes
import com.usesecuro.feature.invoices.ui.list.Amount
import com.usesecuro.feature.invoices.ui.list.StateBadge
import com.usesecuro.feature.invoices.ui.list.formatDate
import com.usesecuro.feature.invoices.ui.numberText
import kotlinx.datetime.LocalDate
import java.math.BigDecimal

@Composable
private fun DetailCard(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    val dims = MaterialTheme.dims
    SecuroCard(modifier.fillMaxWidth()) {
        Column(
            Modifier.padding(dims.spacing.l),
            verticalArrangement = Arrangement.spacedBy(dims.spacing.s),
            content = content
        )
    }
}

@Composable
private fun CardTitle(text: String, modifier: Modifier = Modifier) {
    Text(
        text,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
        modifier = modifier
    )
}

@Composable
private fun InfoRow(label: String, value: String, modifier: Modifier = Modifier) {
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(
            label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f)
        )
        Text(value, style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
private fun MoneyRow(
    label: String,
    amount: BigDecimal,
    currency: String,
    modifier: Modifier = Modifier
) {
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(
            label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f)
        )
        Amount(amount, currency)
    }
}

/** Status, client, cadence, dates, how it ends and its figures. */
@Composable
internal fun ScheduleHeaderCard(schedule: InvoiceSchedule, modifier: Modifier = Modifier) {
    DetailCard(modifier) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(MaterialTheme.dims.spacing.s)
        ) {
            StatusBadge(stringResource(schedule.status.labelRes), schedule.status.color())
            Text(
                stringResource(schedule.frequency.labelRes),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        if (schedule.pausedByFailures) Hint(stringResource(R.string.feature_invoices_ui_schedule_paused_failures))
        if (schedule.status == ScheduleStatus.ENDED) {
            val reason = schedule.endReason?.let { stringResource(it.labelRes) }
            val date = schedule.endedAt?.let { formatDate(it) }
            if (reason != null || date != null) {
                Hint(
                    stringResource(
                        R.string.feature_invoices_ui_schedule_ended_line,
                        date.orEmpty(),
                        reason.orEmpty()
                    ).trim()
                )
            }
        }
        MoneyRow(
            stringResource(R.string.feature_invoices_ui_schedule_monthly_amount),
            schedule.monthlyAmount,
            schedule.currency
        )
        InfoRow(
            stringResource(R.string.feature_invoices_ui_client),
            schedule.payeeName ?: stringResource(R.string.feature_invoices_ui_no_client)
        )
        InfoRow(
            stringResource(R.string.feature_invoices_ui_schedule_start),
            formatDate(schedule.startDate)
        )
        if (schedule.status != ScheduleStatus.ENDED) {
            schedule.nextPeriodStart?.let {
                InfoRow(
                    stringResource(R.string.feature_invoices_ui_schedule_next_period),
                    formatDate(it)
                )
            }
        }
        InfoRow(
            stringResource(R.string.feature_invoices_ui_schedule_ends),
            when (schedule.endType) {
                ScheduleEndType.NEVER -> stringResource(R.string.feature_invoices_ui_end_never)
                ScheduleEndType.ON_DATE -> schedule.endDate?.let { formatDate(it) }
                    ?: stringResource(R.string.feature_invoices_ui_end_on_date)

                ScheduleEndType.AFTER_COUNT -> pluralStringResource(
                    R.plurals.feature_invoices_ui_schedule_end_after,
                    schedule.endCount ?: 0,
                    schedule.endCount ?: 0
                )
            },
        )
        InfoRow(
            stringResource(R.string.feature_invoices_ui_schedule_terms_days),
            schedule.paymentTermsDays?.let {
                pluralStringResource(
                    R.plurals.feature_invoices_ui_schedule_days,
                    it,
                    it
                )
            }
                ?: stringResource(R.string.feature_invoices_ui_schedule_terms_workspace),
        )
        HorizontalDivider()
        InfoRow(
            stringResource(R.string.feature_invoices_ui_schedule_invoice_count),
            schedule.invoiceCount.toString()
        )
        MoneyRow(
            stringResource(R.string.feature_invoices_ui_schedule_invoiced),
            schedule.amountInvoiced,
            schedule.currency
        )
        MoneyRow(
            stringResource(R.string.feature_invoices_ui_schedule_paid),
            schedule.amountPaid,
            schedule.currency
        )
        if (schedule.pastDueCount > 0) {
            Text(
                pluralStringResource(
                    R.plurals.feature_invoices_ui_schedules_past_due,
                    schedule.pastDueCount,
                    schedule.pastDueCount
                ),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
            )
        }
        schedule.notes?.takeIf { it.isNotBlank() }?.let { Hint(it) }
    }
}

/** The prices over time, oldest first, the one in force marked; tap one to change it, or add a raise. */
@Composable
internal fun TermsCard(
    schedule: InvoiceSchedule,
    canChange: Boolean,
    onEditTerm: (String?) -> Unit,
    modifier: Modifier = Modifier
) {
    DetailCard(modifier) {
        CardTitle(stringResource(R.string.feature_invoices_ui_schedule_prices))
        schedule.terms.forEachIndexed { index, term ->
            if (index > 0) HorizontalDivider()
            TermRow(term, schedule, onClick = { onEditTerm(term.id) }.takeIf { canChange })
        }
        if (canChange) {
            TextButton(onClick = { onEditTerm(null) }) { Text(stringResource(R.string.feature_invoices_ui_term_new)) }
        }
    }
}

@Composable
private fun TermRow(
    term: ScheduleTerm,
    schedule: InvoiceSchedule,
    onClick: (() -> Unit)?,
    modifier: Modifier = Modifier
) {
    val dims = MaterialTheme.dims
    val clickable = if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier
    Column(
        modifier.fillMaxWidth().then(clickable).padding(vertical = dims.spacing.xs),
        verticalArrangement = Arrangement.spacedBy(dims.spacing.xxs)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(dims.spacing.s)
        ) {
            Text(
                stringResource(
                    R.string.feature_invoices_ui_term_from_date,
                    formatDate(term.effectiveFrom)
                ), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f)
            )
            when (term.id) {
                schedule.currentTerm?.id -> StatusBadge(
                    stringResource(R.string.feature_invoices_ui_term_current),
                    MaterialTheme.colorScheme.primary
                )

                schedule.nextTerm?.id -> StatusBadge(
                    stringResource(R.string.feature_invoices_ui_term_upcoming),
                    MaterialTheme.colorScheme.tertiary
                )
            }
            Amount(term.total, schedule.currency, style = MaterialTheme.typography.titleSmall)
        }
        Text(
            term.lines.joinToString(" · ") { it.description },
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** The invoices it emitted or was linked to, newest period first; "Link an invoice" for one issued by hand. */
@Composable
internal fun ScheduleInvoicesCard(
    invoices: List<Invoice>?,
    numberPrefix: String?,
    canLink: Boolean,
    onOpen: (String) -> Unit,
    onLink: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val dims = MaterialTheme.dims
    DetailCard(modifier) {
        CardTitle(stringResource(R.string.feature_invoices_ui_schedule_invoices))
        when {
            invoices == null -> ShimmerLines(lines = 2)
            invoices.isEmpty() -> Hint(stringResource(R.string.feature_invoices_ui_schedule_no_invoices))
            else -> invoices.forEach { invoice ->
                Row(
                    Modifier.fillMaxWidth().clickable { onOpen(invoice.id) }
                        .padding(vertical = dims.spacing.xs),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(dims.spacing.s),
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            invoice.numberText(numberPrefix),
                            style = MaterialTheme.typography.bodyLarge
                        )
                        val start = invoice.periodStart
                        val end = invoice.periodEnd
                        Text(
                            if (start != null && end != null) {
                                stringResource(
                                    R.string.feature_invoices_ui_schedule_period,
                                    formatDate(start),
                                    formatDate(end)
                                )
                            } else {
                                formatDate(invoice.issueDate)
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    StateBadge(invoice.state, invoice.daysOverdue)
                    Amount(invoice.total, invoice.currency)
                }
            }
        }
        if (canLink) TextButton(onClick = onLink) { Text(stringResource(R.string.feature_invoices_ui_schedule_link)) }
    }
}

/** Ends the agreement for good: why, and since when (empty: today). */
@Composable
internal fun EndScheduleDialog(
    onEnd: (ScheduleEndReason, LocalDate?) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    val dims = MaterialTheme.dims
    var reason by rememberSaveable { mutableStateOf(ScheduleEndReason.OTHER) }
    var date by rememberSaveable { mutableStateOf<String?>(null) }
    SecuroAlertDialog(
        title = stringResource(R.string.feature_invoices_ui_schedule_end_title),
        text = stringResource(R.string.feature_invoices_ui_schedule_end_body),
        confirmText = stringResource(R.string.feature_invoices_ui_schedule_end),
        onConfirm = { onEnd(reason, date?.let(LocalDate::parse)) },
        onDismiss = onDismiss,
        destructive = true,
        modifier = modifier,
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(dims.spacing.xs)) {
            ScheduleEndReason.entries.forEach { option ->
                Row(
                    Modifier.fillMaxWidth().selectable(
                        selected = reason == option,
                        onClick = { reason = option },
                        role = Role.RadioButton
                    ),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    RadioButton(selected = reason == option, onClick = null)
                    Text(
                        stringResource(option.labelRes),
                        modifier = Modifier.padding(start = dims.spacing.s)
                    )
                }
            }
            DatePickerField(
                label = stringResource(R.string.feature_invoices_ui_schedule_ended_on),
                value = date?.let(LocalDate::parse),
                onChange = { date = it.toString() },
                onClear = if (date != null) ({ date = null }) else null,
                supportingText = { Text(stringResource(R.string.feature_invoices_ui_schedule_ended_on_hint)) },
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

/** Picks an invoice issued by hand and the period it bills; Securo checks the client, currency and dates. */
@Composable
internal fun LinkInvoiceSheet(
    link: LinkUiState,
    callbacks: ScheduleCallbacks,
    modifier: Modifier = Modifier
) {
    val dims = MaterialTheme.dims
    SecuroBottomSheet(onDismiss = callbacks.onCloseLink, modifier = modifier) {
        SheetTitle(
            stringResource(R.string.feature_invoices_ui_schedule_link),
            supportingText = stringResource(R.string.feature_invoices_ui_schedule_link_hint),
        )
        SheetBody {
            when {
                link.isLoading -> ShimmerLines(lines = 2)
                link.candidates.isEmpty() && link.error == null -> Hint(stringResource(R.string.feature_invoices_ui_schedule_link_no_invoices))
                link.periods.isEmpty() && link.error == null -> Hint(stringResource(R.string.feature_invoices_ui_schedule_link_no_periods))
                link.candidates.isNotEmpty() && link.periods.isNotEmpty() -> {
                    SheetSelectField(
                        label = stringResource(R.string.feature_invoices_ui_invoice),
                        options = link.candidates.map { invoice ->
                            SheetOption(
                                invoice.id,
                                stringResource(
                                    R.string.feature_invoices_ui_schedule_link_option,
                                    invoice.numberText(null),
                                    formatDate(invoice.issueDate)
                                )
                            )
                        },
                        selectedId = link.invoiceId.orEmpty(),
                        onSelect = callbacks.onLinkInvoice,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    SheetSelectField(
                        label = stringResource(R.string.feature_invoices_ui_schedule_link_period),
                        options = link.periods.map { period ->
                            SheetOption(
                                period.start.toString(),
                                stringResource(
                                    R.string.feature_invoices_ui_schedule_period,
                                    formatDate(period.start),
                                    formatDate(period.end)
                                )
                            )
                        },
                        selectedId = link.periodStart?.toString().orEmpty(),
                        onSelect = { callbacks.onLinkPeriod(LocalDate.parse(it)) },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
            link.error?.let { ProblemCard(invoicesErrorText(it, link.code, link.detail)) }
            Button(
                onClick = callbacks.onLink,
                enabled = !link.isLinking && link.invoiceId != null && link.periodStart != null,
                modifier = Modifier.fillMaxWidth(),
            ) { Text(stringResource(R.string.feature_invoices_ui_schedule_link_action)) }
        }
    }
}
