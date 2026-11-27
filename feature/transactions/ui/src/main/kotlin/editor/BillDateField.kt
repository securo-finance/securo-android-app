package com.usesecuro.feature.transactions.ui.editor

import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.res.stringResource
import com.usesecuro.core.ui.form.DatePickerField
import com.usesecuro.feature.transactions.ui.R
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import kotlinx.datetime.LocalDate
import kotlinx.datetime.toJavaLocalDate

/**
 * Credit cards: the bill this purchase counts on (Securo's `effective_bill_date`, a bill's due
 * date). Empty is automatic, from the card's cycle, and says which bill that is when the card has
 * both days; a date picked by hand can be cleared back to automatic.
 */
@Composable
internal fun BillDateField(
    uiState: TransactionEditorUiState,
    onChange: (LocalDate?) -> Unit,
    modifier: Modifier = Modifier
) {
    val locale = LocalLocale.current.platformLocale
    val formatter = remember(locale) {
        DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(locale)
    }
    val billDate = uiState.form.billDate
    val automatic = uiState.automaticBillDate
    val hint = when {
        billDate != null -> stringResource(R.string.feature_transactions_ui_bill_date_manual)
        automatic != null -> stringResource(
            R.string.feature_transactions_ui_bill_date_auto,
            automatic.toJavaLocalDate().format(formatter)
        )

        else -> stringResource(R.string.feature_transactions_ui_bill_date_auto_unknown)
    }
    val editable = !uiState.isReadOnly
    DatePickerField(
        label = stringResource(R.string.feature_transactions_ui_bill_date),
        value = billDate,
        onChange = onChange,
        enabled = editable,
        onClear = if (editable && billDate != null) ({ onChange(null) }) else null,
        supportingText = { Text(hint) },
        modifier = modifier,
    )
}

/**
 * Securo 0.19's reporting date: the period the row counts in across totals and reports, while the
 * bank date stays as it is. Empty counts it on its own date; a date can be cleared back.
 */
@Composable
internal fun ReportingDateField(
    value: LocalDate?,
    onChange: (LocalDate?) -> Unit,
    modifier: Modifier = Modifier
) {
    DatePickerField(
        label = stringResource(R.string.feature_transactions_ui_reporting_date),
        value = value,
        onChange = onChange,
        onClear = if (value != null) ({ onChange(null) }) else null,
        supportingText = { Text(stringResource(R.string.feature_transactions_ui_reporting_date_hint)) },
        modifier = modifier,
    )
}
