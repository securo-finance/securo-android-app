package com.usesecuro.feature.invoices.ui.detail

import com.usesecuro.core.designsystem.component.SecuroCard
import java.util.Locale
import java.text.NumberFormat
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.LinkOff
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import com.usesecuro.core.designsystem.theme.dims
import com.usesecuro.core.files.FileProblem
import com.usesecuro.core.ui.dialog.SecuroAlertDialog
import com.usesecuro.core.ui.file.fileProblemText
import com.usesecuro.feature.invoices.repositoryapi.DeductionKind
import com.usesecuro.feature.invoices.repositoryapi.INVOICE_DOCUMENT_LIMIT_BYTES
import com.usesecuro.feature.invoices.repositoryapi.Invoice
import com.usesecuro.feature.invoices.repositoryapi.InvoiceDirection
import com.usesecuro.feature.invoices.repositoryapi.InvoiceDocument
import com.usesecuro.feature.invoices.repositoryapi.InvoiceTransition
import com.usesecuro.feature.invoices.repositoryapi.InvoicesError
import com.usesecuro.feature.invoices.ui.InvoiceNotice
import com.usesecuro.feature.invoices.ui.R
import com.usesecuro.feature.invoices.ui.color
import com.usesecuro.feature.invoices.ui.invoicesErrorText
import com.usesecuro.feature.invoices.ui.labelRes
import com.usesecuro.feature.invoices.ui.list.Amount
import com.usesecuro.feature.invoices.ui.list.StateBadge
import com.usesecuro.feature.invoices.ui.list.formatDate
import com.usesecuro.core.ui.badge.StatusBadge
import java.math.BigDecimal
import java.time.Instant
import java.time.ZoneId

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

/** A label on the start, an amount (or text) on the end. */
@Composable
private fun AmountRow(
    label: String,
    amount: BigDecimal,
    currency: String,
    modifier: Modifier = Modifier,
    color: Color = Color.Unspecified,
    strong: Boolean = false
) {
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(
            label,
            style = if (strong) MaterialTheme.typography.titleSmall else MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f),
        )
        Amount(
            amount,
            currency,
            style = if (strong) MaterialTheme.typography.titleSmall else MaterialTheme.typography.bodyMedium,
            color = color
        )
    }
}

@Composable
private fun TextRow(label: String, value: String, modifier: Modifier = Modifier) {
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

/** Who, the state, the total and what's paid, deducted and left, and the dates. */
@Composable
internal fun HeaderCard(invoice: Invoice, modifier: Modifier = Modifier) {
    DetailCard(modifier) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(MaterialTheme.dims.spacing.s)
        ) {
            Text(
                invoice.payeeName ?: stringResource(
                    if (invoice.direction == InvoiceDirection.PAYABLE) R.string.feature_invoices_ui_no_supplier else R.string.feature_invoices_ui_no_client,
                ),
                style = MaterialTheme.typography.titleMedium,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            StateBadge(invoice.state, invoice.daysOverdue)
        }
        Amount(invoice.total, invoice.currency, style = MaterialTheme.typography.headlineSmall)
        if (invoice.amountPaid.signum() != 0) AmountRow(
            stringResource(R.string.feature_invoices_ui_paid),
            invoice.amountPaid,
            invoice.currency
        )
        if (invoice.amountDeducted.signum() != 0) AmountRow(
            stringResource(R.string.feature_invoices_ui_deducted),
            invoice.amountDeducted,
            invoice.currency
        )
        AmountRow(
            stringResource(R.string.feature_invoices_ui_balance),
            invoice.balance,
            invoice.currency,
            strong = true
        )
        HorizontalDivider()
        TextRow(
            stringResource(R.string.feature_invoices_ui_issue_date),
            formatDate(invoice.issueDate)
        )
        TextRow(stringResource(R.string.feature_invoices_ui_due_date), formatDate(invoice.dueDate))
        invoice.nextDueDate?.takeIf { it != invoice.dueDate }
            ?.let { TextRow(stringResource(R.string.feature_invoices_ui_next_due), formatDate(it)) }
    }
}

/** The invoice's PDF (or the document filed for it) and, for ours, the statement: preview or save. */
@Composable
internal fun DocumentsCard(
    invoice: Invoice,
    title: String,
    hasStatement: Boolean,
    busy: InvoiceDocument?,
    callbacks: DetailCallbacks,
    modifier: Modifier = Modifier
) {
    DetailCard(modifier) {
        CardTitle(stringResource(R.string.feature_invoices_ui_documents))
        val base = if (invoice.isDraft) DRAFT_FILE_NAME else title
        DocumentRow(
            label = stringResource(if (invoice.isImported) R.string.feature_invoices_ui_document_filed else R.string.feature_invoices_ui_document_pdf),
            busy = busy == InvoiceDocument.INVOICE,
            onPreview = { callbacks.onPreview(InvoiceDocument.INVOICE, title) },
            onSave = { callbacks.onSave(InvoiceDocument.INVOICE, base) },
        )
        if (hasStatement) {
            val statementTitle = stringResource(R.string.feature_invoices_ui_statement_title, title)
            DocumentRow(
                label = stringResource(R.string.feature_invoices_ui_document_statement),
                busy = busy == InvoiceDocument.STATEMENT,
                onPreview = { callbacks.onPreview(InvoiceDocument.STATEMENT, statementTitle) },
                onSave = { callbacks.onSave(InvoiceDocument.STATEMENT, "$title$STATEMENT_SUFFIX") },
            )
        }
    }
}

@Composable
private fun DocumentRow(
    label: String,
    busy: Boolean,
    onPreview: () -> Unit,
    onSave: () -> Unit,
    modifier: Modifier = Modifier
) {
    val dims = MaterialTheme.dims
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
        if (busy) {
            CircularProgressIndicator(
                Modifier.padding(dims.spacing.m).size(dims.progress.medium),
                strokeWidth = dims.progress.stroke
            )
        } else {
            IconButton(onClick = onPreview) {
                Icon(
                    Icons.Rounded.Visibility,
                    contentDescription = stringResource(R.string.feature_invoices_ui_preview, label)
                )
            }
            IconButton(onClick = onSave) {
                Icon(
                    Icons.Rounded.Download,
                    contentDescription = stringResource(R.string.feature_invoices_ui_save, label)
                )
            }
        }
    }
}

/** The public link: copy and share it, or make one; writers can also turn it off. */
@Composable
internal fun ShareCard(
    url: String?,
    canWrite: Boolean,
    working: DetailWork?,
    callbacks: DetailCallbacks,
    modifier: Modifier = Modifier
) {
    var confirmRevoke by rememberSaveable { mutableStateOf(false) }
    if (url == null && !canWrite) return
    DetailCard(modifier) {
        CardTitle(stringResource(R.string.feature_invoices_ui_share_title))
        if (url != null) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    url,
                    style = MaterialTheme.typography.bodySmall,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                IconButton(onClick = { callbacks.onCopyLink(url) }) {
                    Icon(
                        Icons.Rounded.ContentCopy,
                        contentDescription = stringResource(R.string.feature_invoices_ui_share_copy)
                    )
                }
                IconButton(onClick = { callbacks.onShareLink(url) }) {
                    Icon(
                        Icons.Rounded.Share,
                        contentDescription = stringResource(R.string.feature_invoices_ui_share_send)
                    )
                }
            }
            if (canWrite) {
                TextButton(onClick = { confirmRevoke = true }, enabled = working == null) {
                    Text(
                        stringResource(R.string.feature_invoices_ui_share_revoke),
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
        } else {
            Text(
                stringResource(R.string.feature_invoices_ui_share_body),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            OutlinedButton(onClick = callbacks.onCreateLink, enabled = working == null) {
                Text(
                    stringResource(R.string.feature_invoices_ui_share_create)
                )
            }
        }
    }
    if (confirmRevoke) {
        SecuroAlertDialog(
            title = stringResource(R.string.feature_invoices_ui_share_revoke_title),
            text = stringResource(R.string.feature_invoices_ui_share_revoke_body),
            confirmText = stringResource(R.string.feature_invoices_ui_share_revoke),
            onConfirm = {
                confirmRevoke = false
                callbacks.onRevokeLink()
            },
            onDismiss = { confirmRevoke = false },
            destructive = true,
        )
    }
}

/** A unit price grouped like the amounts ("1,500.00"), keeping up to four decimals. */
private fun unitPriceText(price: BigDecimal, locale: Locale): String =
    NumberFormat.getNumberInstance(locale).apply {
        minimumFractionDigits = UNIT_PRICE_MIN_DECIMALS
        maximumFractionDigits = UNIT_PRICE_MAX_DECIMALS
    }.format(price)

private const val UNIT_PRICE_MIN_DECIMALS = 2
private const val UNIT_PRICE_MAX_DECIMALS = 4

/** Each line (quantity × price, its tax), then subtotal, discount, tax and total. */
@Composable
internal fun LinesCard(invoice: Invoice, modifier: Modifier = Modifier) {
    val locale = LocalLocale.current.platformLocale
    DetailCard(modifier) {
        CardTitle(stringResource(R.string.feature_invoices_ui_lines))
        invoice.lines.forEach { line ->
            Row(verticalAlignment = Alignment.Top) {
                Column(Modifier.weight(1f)) {
                    Text(line.description, style = MaterialTheme.typography.bodyMedium)
                    val quantity = listOfNotNull(
                        line.quantity.stripTrailingZeros().toPlainString(),
                        line.unit
                    ).joinToString(" ")
                    val tax = line.taxRate?.let {
                        stringResource(
                            R.string.feature_invoices_ui_line_tax,
                            it.stripTrailingZeros().toPlainString()
                        )
                    }
                    Text(
                        listOfNotNull(
                            stringResource(
                                R.string.feature_invoices_ui_line_times,
                                quantity,
                                unitPriceText(line.unitPrice, locale)
                            ), tax
                        ).joinToString(" · "),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Amount(line.total, invoice.currency)
            }
        }
        HorizontalDivider()
        AmountRow(
            stringResource(R.string.feature_invoices_ui_subtotal),
            invoice.subtotal,
            invoice.currency
        )
        if (invoice.discount.signum() != 0) AmountRow(
            stringResource(R.string.feature_invoices_ui_discount),
            invoice.discount.negate(),
            invoice.currency
        )
        if (invoice.taxTotal.signum() != 0) AmountRow(
            stringResource(R.string.feature_invoices_ui_tax),
            invoice.taxTotal,
            invoice.currency
        )
        AmountRow(
            stringResource(R.string.feature_invoices_ui_total),
            invoice.total,
            invoice.currency,
            strong = true
        )
    }
}

@Composable
internal fun InstallmentsCard(invoice: Invoice, modifier: Modifier = Modifier) {
    val dims = MaterialTheme.dims
    DetailCard(modifier) {
        CardTitle(stringResource(R.string.feature_invoices_ui_installments))
        invoice.installments.forEachIndexed { index, installment ->
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(dims.spacing.s)
            ) {
                Column(Modifier.weight(1f)) {
                    Text(
                        installment.label ?: stringResource(
                            R.string.feature_invoices_ui_installment_number,
                            index + 1
                        ), style = MaterialTheme.typography.bodyMedium
                    )
                    Text(
                        formatDate(installment.dueDate),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                StatusBadge(stringResource(installment.state.labelRes), installment.state.color())
                Amount(installment.amount, invoice.currency)
            }
        }
    }
}

@Composable
internal fun PaymentsCard(
    invoice: Invoice,
    canUnlink: Boolean,
    onUnlink: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    var confirm by rememberSaveable { mutableStateOf<String?>(null) }
    DetailCard(modifier) {
        CardTitle(stringResource(if (invoice.direction == InvoiceDirection.PAYABLE) R.string.feature_invoices_ui_payments_made else R.string.feature_invoices_ui_payments))
        invoice.allocations.forEach { allocation ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(
                        allocation.transactionDescription
                            ?: stringResource(R.string.feature_invoices_ui_payment),
                        style = MaterialTheme.typography.bodyMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    val date = allocation.transactionDate?.let { formatDate(it) }
                        ?: allocation.allocatedAt.takeIf { it > 0 }
                            ?.let { formatDate(epochDay(it)) }
                    date?.let {
                        Text(
                            it,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Amount(allocation.amount, invoice.currency)
                if (canUnlink) {
                    IconButton(onClick = { confirm = allocation.id }) {
                        Icon(
                            Icons.Rounded.LinkOff,
                            contentDescription = stringResource(R.string.feature_invoices_ui_unlink_payment)
                        )
                    }
                }
            }
        }
    }
    confirm?.let { id ->
        SecuroAlertDialog(
            title = stringResource(R.string.feature_invoices_ui_unlink_payment_title),
            text = stringResource(R.string.feature_invoices_ui_unlink_payment_body),
            confirmText = stringResource(R.string.feature_invoices_ui_unlink_payment),
            onConfirm = {
                confirm = null
                onUnlink(id)
            },
            onDismiss = { confirm = null },
            destructive = true,
        )
    }
}

@Composable
internal fun DeductionsCard(
    invoice: Invoice,
    canRemove: Boolean,
    onRemove: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    var confirm by rememberSaveable { mutableStateOf<String?>(null) }
    DetailCard(modifier) {
        CardTitle(stringResource(R.string.feature_invoices_ui_deductions))
        invoice.deductions.forEach { deduction ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(
                        stringResource(deductionKindRes(deduction.kind)),
                        style = MaterialTheme.typography.bodyMedium
                    )
                    val details = listOfNotNull(
                        deduction.taxKind,
                        deduction.note,
                        deduction.deductedAt.takeIf { it > 0 }?.let { formatDate(epochDay(it)) })
                    if (details.isNotEmpty()) {
                        Text(
                            details.joinToString(" · "),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Amount(deduction.amount, invoice.currency)
                if (canRemove) {
                    IconButton(onClick = { confirm = deduction.id }) {
                        Icon(
                            Icons.Rounded.Close,
                            contentDescription = stringResource(R.string.feature_invoices_ui_remove_deduction)
                        )
                    }
                }
            }
        }
    }
    confirm?.let { id ->
        SecuroAlertDialog(
            title = stringResource(R.string.feature_invoices_ui_remove_deduction_title),
            text = stringResource(R.string.feature_invoices_ui_remove_deduction_body),
            confirmText = stringResource(R.string.feature_invoices_ui_remove_deduction),
            onConfirm = {
                confirm = null
                onRemove(id)
            },
            onDismiss = { confirm = null },
            destructive = true,
        )
    }
}

private fun deductionKindRes(kind: String): Int = DeductionKind.fromWire(kind).labelRes

private fun epochDay(millis: Long): kotlinx.datetime.LocalDate {
    val date = Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault()).toLocalDate()
    return kotlinx.datetime.LocalDate(date.year, date.monthValue, date.dayOfMonth)
}

@Composable
internal fun NotesCard(invoice: Invoice, modifier: Modifier = Modifier) {
    val notes = invoice.notes?.takeIf { it.isNotBlank() }
    val internal = invoice.internalNotes?.takeIf { it.isNotBlank() }
    if (notes == null && internal == null) return
    DetailCard(modifier) {
        notes?.let {
            CardTitle(stringResource(R.string.feature_invoices_ui_notes))
            Text(it, style = MaterialTheme.typography.bodyMedium)
        }
        internal?.let {
            CardTitle(stringResource(R.string.feature_invoices_ui_internal_notes))
            Text(it, style = MaterialTheme.typography.bodyMedium)
        }
    }
}

/** What can be done next, for the status; the irreversible ones ask first. */
@Composable
internal fun StatusActions(
    actions: InvoiceActions,
    working: DetailWork?,
    callbacks: DetailCallbacks,
    modifier: Modifier = Modifier
) {
    val dims = MaterialTheme.dims
    var confirm by rememberSaveable { mutableStateOf<ConfirmAction?>(null) }
    val enabled = working == null
    Column(modifier, verticalArrangement = Arrangement.spacedBy(dims.spacing.s)) {
        if (actions.canSettle) {
            Button(
                onClick = callbacks.onRecordPayment,
                enabled = enabled,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(stringResource(R.string.feature_invoices_ui_record_payment))
            }
            OutlinedButton(
                onClick = callbacks.onRecordDeduction,
                enabled = enabled,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(stringResource(R.string.feature_invoices_ui_record_deduction))
            }
        }
        if (actions.canIssue) {
            Button(
                onClick = { confirm = ConfirmAction.ISSUE },
                enabled = enabled,
                modifier = Modifier.fillMaxWidth()
            ) { Text(stringResource(R.string.feature_invoices_ui_issue)) }
        }
        if (actions.canReopen) {
            Button(
                onClick = { callbacks.onTransition(InvoiceTransition.REOPEN) },
                enabled = enabled,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(stringResource(R.string.feature_invoices_ui_reopen))
            }
        }
        if (actions.canEdit || actions.canEditNotes) {
            OutlinedButton(
                onClick = callbacks.onEdit,
                enabled = enabled,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(stringResource(if (actions.canEdit) R.string.feature_invoices_ui_edit else R.string.feature_invoices_ui_edit_notes))
            }
        }
        if (actions.canWriteOff) {
            OutlinedButton(
                onClick = { confirm = ConfirmAction.WRITE_OFF },
                enabled = enabled,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(stringResource(R.string.feature_invoices_ui_write_off))
            }
        }
        val danger =
            ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error)
        if (actions.canVoid) {
            OutlinedButton(
                onClick = { confirm = ConfirmAction.VOID },
                enabled = enabled,
                colors = danger,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(stringResource(R.string.feature_invoices_ui_void))
            }
        }
        if (actions.canDelete) {
            OutlinedButton(
                onClick = { confirm = ConfirmAction.DELETE },
                enabled = enabled,
                colors = danger,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(stringResource(R.string.feature_invoices_ui_delete))
            }
        }
    }
    confirm?.let { action ->
        SecuroAlertDialog(
            title = stringResource(action.title),
            text = stringResource(action.body),
            confirmText = stringResource(action.confirm),
            onConfirm = {
                confirm = null
                when (action) {
                    ConfirmAction.ISSUE -> callbacks.onTransition(InvoiceTransition.ISSUE)
                    ConfirmAction.VOID -> callbacks.onTransition(InvoiceTransition.VOID)
                    ConfirmAction.WRITE_OFF -> callbacks.onTransition(InvoiceTransition.UNCOLLECTIBLE)
                    ConfirmAction.DELETE -> callbacks.onDelete()
                }
            },
            onDismiss = { confirm = null },
            destructive = action != ConfirmAction.ISSUE,
        )
    }
}

private enum class ConfirmAction(val title: Int, val body: Int, val confirm: Int) {
    ISSUE(
        R.string.feature_invoices_ui_issue_title,
        R.string.feature_invoices_ui_issue_body,
        R.string.feature_invoices_ui_issue
    ),
    VOID(
        R.string.feature_invoices_ui_void_title,
        R.string.feature_invoices_ui_void_body,
        R.string.feature_invoices_ui_void
    ),
    WRITE_OFF(
        R.string.feature_invoices_ui_write_off_title,
        R.string.feature_invoices_ui_write_off_body,
        R.string.feature_invoices_ui_write_off
    ),
    DELETE(
        R.string.feature_invoices_ui_delete_title,
        R.string.feature_invoices_ui_delete_body,
        R.string.feature_invoices_ui_delete
    ),
}

@Composable
@ReadOnlyComposable
internal fun detailMessageText(message: DetailMessage): String = when (message) {
    is DetailMessage.Done -> stringResource(
        when (message.transition) {
            InvoiceTransition.ISSUE -> R.string.feature_invoices_ui_done_issued
            InvoiceTransition.VOID -> R.string.feature_invoices_ui_done_voided
            InvoiceTransition.UNCOLLECTIBLE -> R.string.feature_invoices_ui_done_written_off
            InvoiceTransition.REOPEN -> R.string.feature_invoices_ui_done_reopened
        },
    )

    DetailMessage.LinkCreated -> stringResource(R.string.feature_invoices_ui_share_created)
    DetailMessage.LinkRevoked -> stringResource(R.string.feature_invoices_ui_share_revoked)
    DetailMessage.PaymentUnlinked -> stringResource(R.string.feature_invoices_ui_done_unlinked)
    DetailMessage.DeductionRemoved -> stringResource(R.string.feature_invoices_ui_done_deduction_removed)
    DetailMessage.ScheduleUnlinked -> stringResource(R.string.feature_invoices_ui_done_schedule_unlinked)
    is DetailMessage.Notice -> when (val notice = message.notice) {
        is InvoiceNotice.PaymentRecorded -> stringResource(
            if (notice.withDeduction) R.string.feature_invoices_ui_done_payment_and_difference else R.string.feature_invoices_ui_done_payment,
        )

        is InvoiceNotice.DifferenceFailed -> stringResource(
            R.string.feature_invoices_ui_done_payment_difference_failed,
            invoicesErrorText(notice.error, notice.code, notice.detail),
        )

        InvoiceNotice.DeductionRecorded -> stringResource(R.string.feature_invoices_ui_done_deduction)
    }

    is DetailMessage.Failed -> invoicesErrorText(message.error, message.code, message.detail)
}

@Composable
@ReadOnlyComposable
internal fun fileMessageText(message: FileMessage): String = when (message) {
    is FileMessage.Saved -> stringResource(R.string.feature_invoices_ui_saved, message.fileName)
    is FileMessage.Failed -> if (message.error == InvoicesError.TOO_LARGE) {
        fileProblemText(FileProblem.TOO_LARGE, INVOICE_DOCUMENT_LIMIT_BYTES)
    } else {
        invoicesErrorText(message.error, message.code, message.detail)
    }

    is FileMessage.Problem -> when (message.problem) {
        FileProblem.WRONG_CONTENT -> stringResource(R.string.feature_invoices_ui_wrong_document)
        else -> fileProblemText(message.problem)
    }
}

/** The suggested name of a draft's PDF, like Securo's. */
private const val DRAFT_FILE_NAME = "draft"

/** Added to the invoice's name for its statement, like Securo's. */
private const val STATEMENT_SUFFIX = "-statement"
