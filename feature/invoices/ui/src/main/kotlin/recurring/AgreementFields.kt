package com.usesecuro.feature.invoices.ui.recurring

import com.usesecuro.core.ui.form.SegmentedLabel
import com.usesecuro.core.ui.form.NoLeadingZeros
import com.usesecuro.core.ui.form.SecuroTextField
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import com.usesecuro.core.designsystem.theme.dims
import com.usesecuro.core.ui.form.DatePickerField
import com.usesecuro.core.ui.form.DropdownField
import com.usesecuro.core.ui.form.DropdownOption
import com.usesecuro.feature.invoices.repositoryapi.ScheduleEndType
import com.usesecuro.feature.invoices.repositoryapi.ScheduleFrequency
import com.usesecuro.feature.invoices.ui.R
import com.usesecuro.feature.invoices.ui.editor.CatalogChoice
import com.usesecuro.feature.invoices.ui.editor.LineItems
import com.usesecuro.feature.invoices.ui.editor.TotalsCard
import com.usesecuro.feature.invoices.ui.editor.linesTotals
import com.usesecuro.feature.invoices.ui.editor.messageRes
import com.usesecuro.feature.invoices.ui.labelRes

/**
 * How often and how long: the cadence, the start date ([startHint] under it; [onClearStart] when
 * it may be left empty), the end and the payment terms ([termsHint] says what blank means).
 * [cadenceLocked]: Securo fixes the cadence and start once an invoice exists under the agreement.
 */
@Composable
internal fun ColumnScope.AgreementFields(
    form: AgreementForm,
    onChange: (AgreementForm) -> Unit,
    startHint: String?,
    termsHint: String,
    cadenceLocked: Boolean = false,
    onClearStart: (() -> Unit)? = null,
) {
    DropdownField(
        label = stringResource(R.string.feature_invoices_ui_schedule_frequency),
        selectedId = form.frequency.wireName,
        options = ScheduleFrequency.entries.map {
            DropdownOption(
                it.wireName,
                stringResource(it.labelRes)
            )
        },
        onSelect = { id -> onChange(form.copy(frequency = ScheduleFrequency.fromWire(id))) },
        enabled = !cadenceLocked,
        modifier = Modifier.fillMaxWidth(),
    )
    DatePickerField(
        label = stringResource(R.string.feature_invoices_ui_schedule_start),
        value = form.startDate,
        onChange = { onChange(form.copy(startDate = it)) },
        enabled = !cadenceLocked,
        onClear = onClearStart?.takeIf { form.startDate != null },
        supportingText = startHint?.let { { Text(it) } },
        modifier = Modifier.fillMaxWidth(),
    )
    Text(
        stringResource(R.string.feature_invoices_ui_schedule_ends),
        style = MaterialTheme.typography.labelLarge
    )
    SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
        ScheduleEndType.entries.forEachIndexed { index, type ->
            SegmentedButton(
                selected = form.endType == type,
                onClick = { onChange(form.copy(endType = type)) },
                shape = SegmentedButtonDefaults.itemShape(index, ScheduleEndType.entries.size),
            ) { SegmentedLabel(stringResource(type.labelRes)) }
        }
    }
    when (form.endType) {
        ScheduleEndType.ON_DATE -> DatePickerField(
            label = stringResource(R.string.feature_invoices_ui_schedule_end_date),
            value = form.endDate,
            onChange = { onChange(form.copy(endDate = it)) },
            isError = form.endDate != null && form.startDate != null && form.endDate < form.startDate,
            modifier = Modifier.fillMaxWidth(),
        )

        ScheduleEndType.AFTER_COUNT -> SecuroTextField(
            value = form.endCount,
            onValueChange = { text -> onChange(form.copy(endCount = text.filter(Char::isDigit))) },
            label = { Text(stringResource(R.string.feature_invoices_ui_schedule_end_count)) },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            modifier = Modifier.fillMaxWidth(),
            inputTransformation = NoLeadingZeros,
        )

        ScheduleEndType.NEVER -> Unit
    }
    SecuroTextField(
        value = form.paymentTerms,
        onValueChange = { text -> onChange(form.copy(paymentTerms = text.filter(Char::isDigit))) },
        label = { Text(stringResource(R.string.feature_invoices_ui_schedule_terms_days)) },
        supportingText = { Text(termsHint) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        modifier = Modifier.fillMaxWidth(),
        inputTransformation = NoLeadingZeros,
    )
}

/** A price term: from when ([showDate]), its lines with the catalog, a discount and the totals. */
@Composable
internal fun ColumnScope.TermFields(
    term: TermForm,
    onChange: (TermForm) -> Unit,
    currency: String,
    showTax: Boolean,
    catalog: List<CatalogChoice>,
    showDate: Boolean,
    focusFirstLine: Boolean,
) {
    if (showDate) {
        DatePickerField(
            label = stringResource(R.string.feature_invoices_ui_term_from),
            value = term.effectiveFrom,
            onChange = { onChange(term.copy(effectiveFrom = it)) },
            supportingText = { Text(stringResource(R.string.feature_invoices_ui_term_from_hint)) },
            modifier = Modifier.fillMaxWidth(),
        )
    }
    LineItems(
        lines = term.lines,
        currency = currency,
        showTax = showTax,
        catalog = catalog,
        nextKey = term.nextKey,
        onLinesChange = { onChange(term.copy(lines = it)) },
        focusFirst = focusFirstLine,
    )
    SecuroTextField(
        value = term.discount,
        onValueChange = { onChange(term.copy(discount = it)) },
        label = { Text(stringResource(R.string.feature_invoices_ui_discount)) },
        suffix = { Text(currency) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        modifier = Modifier.fillMaxWidth(),
        inputTransformation = NoLeadingZeros,
    )
    TotalsCard(linesTotals(term.lines, term.discount), currency)
}

/** What's wrong with an agreement or term form, in words. */
@Composable
@ReadOnlyComposable
internal fun scheduleFormErrorText(error: ScheduleFormError): String = when (error) {
    is ScheduleFormError.Line -> stringResource(error.error.messageRes)
    ScheduleFormError.Field.NAME_MISSING -> stringResource(R.string.feature_invoices_ui_code_name_required)
    ScheduleFormError.Field.END_DATE_MISSING -> stringResource(R.string.feature_invoices_ui_code_end_date_required)
    ScheduleFormError.Field.END_BEFORE_START -> stringResource(R.string.feature_invoices_ui_code_end_before_start)
    ScheduleFormError.Field.END_COUNT_INVALID -> stringResource(R.string.feature_invoices_ui_code_end_count_required)
    ScheduleFormError.Field.PAYMENT_TERMS_INVALID -> stringResource(R.string.feature_invoices_ui_schedule_terms_invalid)
    ScheduleFormError.Field.TERM_EMPTY -> stringResource(R.string.feature_invoices_ui_code_term_empty)
    ScheduleFormError.Field.TERM_BEFORE_START -> stringResource(R.string.feature_invoices_ui_code_term_before_start)
}

/** A problem above the save button. */
@Composable
internal fun ProblemCard(text: String, modifier: Modifier = Modifier) {
    Card(
        modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer)
    ) {
        Text(
            text,
            color = MaterialTheme.colorScheme.onErrorContainer,
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.padding(MaterialTheme.dims.spacing.m)
        )
    }
}
