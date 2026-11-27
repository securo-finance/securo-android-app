package com.usesecuro.feature.invoices.ui.editor

import com.usesecuro.core.designsystem.component.SecuroCard
import com.usesecuro.core.ui.form.SegmentedLabel
import com.usesecuro.core.ui.form.NoLeadingZeros
import com.usesecuro.core.ui.form.SecuroTextField
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import com.usesecuro.core.designsystem.component.SecuroSwitch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import com.usesecuro.core.designsystem.theme.dims
import com.usesecuro.core.ui.currency.CurrencyPicker
import com.usesecuro.core.ui.form.CreateFromSearch
import com.usesecuro.core.ui.form.DatePickerField
import com.usesecuro.core.ui.form.SheetOption
import com.usesecuro.core.ui.form.SheetSelectField
import com.usesecuro.core.ui.form.rememberAutoFocus
import com.usesecuro.feature.invoices.repositoryapi.InvoiceDirection
import com.usesecuro.feature.invoices.repositoryapi.TaxFields
import com.usesecuro.feature.invoices.repositoryapi.defaultDueDate
import com.usesecuro.feature.invoices.ui.R
import com.usesecuro.feature.invoices.ui.list.Amount
import com.usesecuro.feature.invoices.ui.list.formatDate
import java.math.BigDecimal

@get:StringRes
internal val InvoiceFormError.messageRes: Int
    get() = when (this) {
        InvoiceFormError.TOTAL_INVALID -> R.string.feature_invoices_ui_form_total_invalid
        InvoiceFormError.TOTAL_EMPTY -> R.string.feature_invoices_ui_code_empty_total
        InvoiceFormError.LINES_REQUIRED -> R.string.feature_invoices_ui_code_lines_required
        InvoiceFormError.LINE_DESCRIPTION_MISSING -> R.string.feature_invoices_ui_form_line_description
        InvoiceFormError.LINE_NUMBER_INVALID -> R.string.feature_invoices_ui_form_line_number
        InvoiceFormError.TAX_RATE_INVALID -> R.string.feature_invoices_ui_form_tax_invalid
        InvoiceFormError.TAX_RATE_REQUIRED -> R.string.feature_invoices_ui_form_tax_required
        InvoiceFormError.DISCOUNT_INVALID -> R.string.feature_invoices_ui_form_discount_invalid
        InvoiceFormError.DISCOUNT_EXCEEDS_TOTAL -> R.string.feature_invoices_ui_code_discount_exceeds_total
        InvoiceFormError.DUE_BEFORE_ISSUE -> R.string.feature_invoices_ui_code_due_before_issue
        InvoiceFormError.INSTALLMENTS_TOO_FEW -> R.string.feature_invoices_ui_code_installments_too_few
        InvoiceFormError.INSTALLMENT_DATE_MISSING -> R.string.feature_invoices_ui_code_installment_due
        InvoiceFormError.INSTALLMENT_AMOUNT_INVALID -> R.string.feature_invoices_ui_code_installment_amount
        InvoiceFormError.INSTALLMENT_BEFORE_ISSUE -> R.string.feature_invoices_ui_form_installment_before_issue
        InvoiceFormError.INSTALLMENTS_MISMATCH -> R.string.feature_invoices_ui_code_installments_mismatch
    }

private const val NO_PAYEE = "none"

/** One total, or line items. */
private val AmountModes = listOf(false, true)

/** Who it's for (or from), searchable, with "Create “…”"; then the currency. */
@Composable
internal fun ColumnScope.ClientSection(
    uiState: InvoiceEditorUiState,
    onFormChange: (InvoiceForm) -> Unit,
    create: CreateFromSearch?
) {
    val form = uiState.form
    val payable = uiState.direction == InvoiceDirection.PAYABLE
    // A payee deleted since keeps showing by the name the invoice has.
    val missing = form.payeeId?.takeIf { id -> uiState.payees.none { it.id == id } }
        ?.let { SheetOption(it, uiState.invoice?.payeeName ?: it) }
    SheetSelectField(
        label = stringResource(if (payable) R.string.feature_invoices_ui_supplier else R.string.feature_invoices_ui_client),
        options = listOf(
            SheetOption(
                NO_PAYEE,
                stringResource(if (payable) R.string.feature_invoices_ui_no_supplier else R.string.feature_invoices_ui_no_client)
            )
        ) +
                listOfNotNull(missing) +
                uiState.payees.map { SheetOption(it.id, it.name) },
        selectedId = form.payeeId ?: NO_PAYEE,
        onSelect = { id -> onFormChange(form.copy(payeeId = id.takeIf { it != NO_PAYEE })) },
        modifier = Modifier.fillMaxWidth(),
        searchHint = stringResource(R.string.feature_invoices_ui_client_search),
        create = create,
    )
    CurrencyPicker(
        selectedCode = form.currency,
        currencies = uiState.currencies,
        onSelect = { onFormChange(form.copy(currency = it.code)) },
        modifier = Modifier.fillMaxWidth(),
    )
}

/** The issue date, and the due date unless installments set it (empty: the payment terms). */
@Composable
internal fun ColumnScope.DatesSection(
    uiState: InvoiceEditorUiState,
    onFormChange: (InvoiceForm) -> Unit
) {
    val form = uiState.form
    DatePickerField(
        label = stringResource(R.string.feature_invoices_ui_issue_date),
        value = form.issueDate,
        onChange = { onFormChange(form.copy(issueDate = it)) },
        modifier = Modifier.fillMaxWidth(),
    )
    if (form.installments == null) {
        val terms = uiState.settings.defaultDueDate(form.issueDate)
        DatePickerField(
            label = stringResource(R.string.feature_invoices_ui_due_date),
            value = form.dueDate,
            onChange = { onFormChange(form.copy(dueDate = it)) },
            modifier = Modifier.fillMaxWidth(),
            onClear = if (form.dueDate != null) ({ onFormChange(form.copy(dueDate = null)) }) else null,
            isError = form.dueDate?.let { it < form.issueDate } == true,
            supportingText = if (form.dueDate == null) {
                {
                    Text(
                        pluralStringResource(
                            R.plurals.feature_invoices_ui_due_from_terms,
                            uiState.settings.paymentTermsDays,
                            uiState.settings.paymentTermsDays,
                            formatDate(terms)
                        )
                    )
                }
            } else {
                null
            },
        )
    }
}

/** One total, or line items with a discount; the live subtotal, tax and total under them. */
@Composable
internal fun ColumnScope.AmountSection(
    uiState: InvoiceEditorUiState,
    onFormChange: (InvoiceForm) -> Unit
) {
    val dims = MaterialTheme.dims
    val form = uiState.form
    SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
        AmountModes.forEachIndexed { index, lines ->
            SegmentedButton(
                selected = form.useLines == lines,
                onClick = {
                    // Switching to lines starts one, so there is something to type into.
                    val rows =
                        if (lines && form.lines.isEmpty()) listOf(LineForm(form.nextKey)) else form.lines
                    onFormChange(form.copy(useLines = lines, lines = rows))
                },
                shape = SegmentedButtonDefaults.itemShape(index, AmountModes.size),
            ) { SegmentedLabel(stringResource(if (lines) R.string.feature_invoices_ui_mode_lines else R.string.feature_invoices_ui_mode_total)) }
        }
    }
    if (!form.useLines) {
        SecuroTextField(
            value = form.total,
            onValueChange = { onFormChange(form.copy(total = it)) },
            label = { Text(stringResource(R.string.feature_invoices_ui_total)) },
            suffix = { Text(form.currency) },
            singleLine = true,
            keyboardOptions = KeyboardOptions(
                keyboardType = KeyboardType.Decimal,
                imeAction = ImeAction.Next
            ),
            modifier = Modifier.fillMaxWidth().focusRequester(rememberAutoFocus()),
            inputTransformation = NoLeadingZeros,
        )
        return
    }
    LineItems(
        lines = form.lines,
        currency = form.currency,
        showTax = uiState.settings.taxFields != TaxFields.HIDDEN,
        catalog = uiState.catalog,
        nextKey = form.nextKey,
        onLinesChange = { onFormChange(form.copy(lines = it)) },
    )
    SecuroTextField(
        value = form.discount,
        onValueChange = { onFormChange(form.copy(discount = it)) },
        label = { Text(stringResource(R.string.feature_invoices_ui_discount)) },
        suffix = { Text(form.currency) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        modifier = Modifier.fillMaxWidth(),
        inputTransformation = NoLeadingZeros,
    )
    TotalsCard(form.totals(), form.currency)
}

@Composable
internal fun NumberField(
    value: String,
    onChange: (String) -> Unit,
    @StringRes label: Int,
    modifier: Modifier = Modifier
) {
    SecuroTextField(
        value = value,
        onValueChange = onChange,
        label = { Text(stringResource(label)) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        modifier = modifier,
        inputTransformation = NoLeadingZeros,
    )
}

/** Subtotal, discount and tax (when there are some) and the total. */
@Composable
internal fun TotalsCard(totals: InvoiceTotals, currency: String, modifier: Modifier = Modifier) {
    val dims = MaterialTheme.dims
    Column(
        modifier.fillMaxWidth().padding(horizontal = dims.spacing.xs),
        verticalArrangement = Arrangement.spacedBy(dims.spacing.xs)
    ) {
        TotalRow(stringResource(R.string.feature_invoices_ui_subtotal), totals.subtotal, currency)
        if (totals.discount.signum() != 0) TotalRow(
            stringResource(R.string.feature_invoices_ui_discount),
            totals.discount.negate(),
            currency
        )
        if (totals.tax.signum() != 0) TotalRow(
            stringResource(R.string.feature_invoices_ui_tax),
            totals.tax,
            currency
        )
        HorizontalDivider()
        TotalRow(
            stringResource(R.string.feature_invoices_ui_total),
            totals.total,
            currency,
            strong = true
        )
    }
}

@Composable
private fun TotalRow(
    label: String,
    amount: BigDecimal,
    currency: String,
    modifier: Modifier = Modifier,
    strong: Boolean = false
) {
    val style =
        if (strong) MaterialTheme.typography.titleSmall else MaterialTheme.typography.bodyMedium
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(
            label,
            style = style,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f)
        )
        Amount(amount, currency, style = style)
    }
}

/** "Pay in installments": at least two, adding up to the total, none before the issue date. */
@Composable
internal fun ColumnScope.InstallmentsSection(
    uiState: InvoiceEditorUiState,
    onFormChange: (InvoiceForm) -> Unit
) {
    val dims = MaterialTheme.dims
    val form = uiState.form
    val rows = form.installments
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(
                stringResource(R.string.feature_invoices_ui_installments),
                style = MaterialTheme.typography.bodyLarge
            )
            Text(
                stringResource(R.string.feature_invoices_ui_installments_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        SecuroSwitch(
            modifier = Modifier.padding(start = MaterialTheme.dims.spacing.m),
            checked = rows != null,
            onCheckedChange = { on ->
                val schedule = if (on) {
                    splitInstallments(
                        form.totals().total,
                        MIN_INSTALLMENTS,
                        form.dueDate ?: uiState.settings.defaultDueDate(form.issueDate),
                        form.nextKey
                    )
                } else {
                    null
                }
                onFormChange(form.copy(installments = schedule))
            },
        )
    }
    if (rows == null) return
    rows.forEachIndexed { index, row ->
        InstallmentRow(
            row = row,
            number = index + 1,
            isBeforeIssue = row.dueDate?.let { it < form.issueDate } == true,
            canRemove = rows.size > MIN_INSTALLMENTS,
            onChange = { changed -> onFormChange(form.copy(installments = rows.map { if (it.key == changed.key) changed else it })) },
            onRemove = { onFormChange(form.copy(installments = rows.filterNot { it.key == row.key })) },
        )
    }
    TextButton(onClick = { onFormChange(form.copy(installments = rows + InstallmentForm(form.nextKey))) }) {
        Icon(Icons.Rounded.Add, contentDescription = null)
        Text(
            stringResource(R.string.feature_invoices_ui_add_installment),
            modifier = Modifier.padding(start = dims.spacing.s)
        )
    }
    val sum = form.installmentsSum()
    val total = form.totals().total
    val matches = sum.compareTo(total) == 0
    val color =
        if (matches) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.error
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
            stringResource(R.string.feature_invoices_ui_installments_sum),
            style = MaterialTheme.typography.bodySmall,
            color = color,
            modifier = Modifier.weight(1f)
        )
        Amount(sum, form.currency, style = MaterialTheme.typography.bodySmall, color = color)
    }
    if (!matches) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                stringResource(R.string.feature_invoices_ui_installments_total),
                style = MaterialTheme.typography.bodySmall,
                color = color,
                modifier = Modifier.weight(1f)
            )
            Amount(total, form.currency, style = MaterialTheme.typography.bodySmall, color = color)
        }
    }
}

@Composable
private fun InstallmentRow(
    row: InstallmentForm,
    number: Int,
    isBeforeIssue: Boolean,
    canRemove: Boolean,
    onChange: (InstallmentForm) -> Unit,
    onRemove: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val dims = MaterialTheme.dims
    SecuroCard(modifier.fillMaxWidth()) {
        Column(
            Modifier.padding(dims.spacing.m),
            verticalArrangement = Arrangement.spacedBy(dims.spacing.s)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    stringResource(R.string.feature_invoices_ui_installment_number, number),
                    style = MaterialTheme.typography.titleSmall,
                    modifier = Modifier.weight(1f)
                )
                if (canRemove) {
                    IconButton(onClick = onRemove) {
                        Icon(
                            Icons.Rounded.Close,
                            contentDescription = stringResource(R.string.feature_invoices_ui_remove_installment)
                        )
                    }
                }
            }
            DatePickerField(
                label = stringResource(R.string.feature_invoices_ui_due_date),
                value = row.dueDate,
                onChange = { onChange(row.copy(dueDate = it)) },
                isError = isBeforeIssue,
                modifier = Modifier.fillMaxWidth(),
            )
            Row(horizontalArrangement = Arrangement.spacedBy(dims.spacing.s)) {
                NumberField(
                    row.amount,
                    { onChange(row.copy(amount = it)) },
                    R.string.feature_invoices_ui_amount,
                    Modifier.weight(1f)
                )
                SecuroTextField(
                    value = row.label,
                    onValueChange = { onChange(row.copy(label = it.take(MAX_INSTALLMENT_LABEL))) },
                    label = { Text(stringResource(R.string.feature_invoices_ui_installment_label)) },
                    singleLine = true,
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

/** Notes printed on the invoice, and internal ones only the workspace sees. */
@Composable
internal fun ColumnScope.NotesSection(
    form: InvoiceForm,
    onFormChange: (InvoiceForm) -> Unit,
    enabled: Boolean,
    focusFirst: Boolean
) {
    SecuroTextField(
        value = form.notes,
        onValueChange = { onFormChange(form.copy(notes = it)) },
        label = { Text(stringResource(R.string.feature_invoices_ui_notes)) },
        supportingText = { Text(stringResource(R.string.feature_invoices_ui_notes_hint)) },
        enabled = enabled,
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
        modifier = Modifier.fillMaxWidth()
            .focusRequester(rememberAutoFocus(enabled = focusFirst && enabled)),
    )
    SecuroTextField(
        value = form.internalNotes,
        onValueChange = { onFormChange(form.copy(internalNotes = it)) },
        label = { Text(stringResource(R.string.feature_invoices_ui_internal_notes)) },
        supportingText = { Text(stringResource(R.string.feature_invoices_ui_internal_notes_hint)) },
        enabled = enabled,
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
        modifier = Modifier.fillMaxWidth(),
    )
}
