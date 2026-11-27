package com.usesecuro.feature.accounts.ui.editor

import com.usesecuro.core.ui.form.SegmentedLabel
import com.usesecuro.core.ui.form.FormSectionTitle
import com.usesecuro.core.ui.form.NoLeadingZeros
import com.usesecuro.core.ui.form.SecuroTextField
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import com.usesecuro.core.designsystem.theme.dims
import com.usesecuro.core.ui.form.DatePickerField
import com.usesecuro.core.ui.form.DropdownField
import com.usesecuro.core.ui.form.DropdownOption
import com.usesecuro.feature.accounts.repositoryapi.LoanTerms
import com.usesecuro.feature.accounts.ui.R

/** Securo 0.17's loan contract: every term optional; the schedule shows once they are all set. */
@Composable
internal fun LoanFields(
    form: AccountForm,
    errors: Set<AccountFormError>,
    onFormChange: (AccountForm) -> Unit,
    modifier: Modifier = Modifier
) {
    val dims = MaterialTheme.dims
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(dims.spacing.m)) {
        FormSectionTitle(stringResource(R.string.feature_accounts_ui_loan_section))
        DropdownField(
            label = stringResource(R.string.feature_accounts_ui_loan_kind),
            selectedId = form.loanKind,
            options = LoanTerms.KINDS.map { DropdownOption(it, stringResource(loanKindLabel(it))) },
            onSelect = { onFormChange(form.copy(loanKind = it)) },
            modifier = Modifier.fillMaxWidth(),
        )
        DecimalField(
            form.loanAmount,
            { onFormChange(form.copy(loanAmount = it)) },
            R.string.feature_accounts_ui_loan_amount,
            AccountFormError.INVALID_LOAN in errors
        )
        Row(horizontalArrangement = Arrangement.spacedBy(dims.spacing.m)) {
            DecimalField(
                form.loanRate,
                { onFormChange(form.copy(loanRate = it)) },
                R.string.feature_accounts_ui_loan_rate,
                AccountFormError.INVALID_LOAN in errors,
                Modifier.weight(1f)
            )
            DropdownField(
                label = stringResource(R.string.feature_accounts_ui_loan_rate_period),
                selectedId = form.loanRatePeriod,
                options = LoanTerms.RATE_PERIODS.map {
                    DropdownOption(
                        it,
                        stringResource(ratePeriodLabel(it))
                    )
                },
                onSelect = { onFormChange(form.copy(loanRatePeriod = it)) },
                modifier = Modifier.weight(1f),
            )
        }
        SecuroTextField(
            value = form.loanTermMonths,
            onValueChange = { text -> onFormChange(form.copy(loanTermMonths = text.filter(Char::isDigit))) },
            label = { Text(stringResource(R.string.feature_accounts_ui_loan_term)) },
            isError = AccountFormError.INVALID_LOAN in errors,
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            modifier = Modifier.fillMaxWidth(),
            inputTransformation = NoLeadingZeros,
        )
        DatePickerField(
            label = stringResource(R.string.feature_accounts_ui_loan_first_payment),
            value = form.loanFirstPayment,
            onChange = { onFormChange(form.copy(loanFirstPayment = it)) },
            onClear = if (form.loanFirstPayment != null) ({ onFormChange(form.copy(loanFirstPayment = null)) }) else null,
            modifier = Modifier.fillMaxWidth(),
        )
        Text(
            stringResource(R.string.feature_accounts_ui_loan_amortization),
            style = MaterialTheme.typography.labelLarge
        )
        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
            LoanTerms.AMORTIZATIONS.forEachIndexed { index, method ->
                SegmentedButton(
                    selected = form.loanAmortization == method,
                    onClick = { onFormChange(form.copy(loanAmortization = method)) },
                    shape = SegmentedButtonDefaults.itemShape(index, LoanTerms.AMORTIZATIONS.size),
                ) { SegmentedLabel(stringResource(amortizationLabel(method))) }
            }
        }
    }
}

@Composable
private fun DecimalField(
    value: String,
    onValueChange: (String) -> Unit,
    label: Int,
    isError: Boolean,
    modifier: Modifier = Modifier
) {
    SecuroTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(stringResource(label)) },
        isError = isError,
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        modifier = modifier.fillMaxWidth(),
        inputTransformation = NoLeadingZeros,
    )
}

internal fun loanKindLabel(kind: String): Int = when (kind) {
    "mortgage" -> R.string.feature_accounts_ui_loan_kind_mortgage
    "auto" -> R.string.feature_accounts_ui_loan_kind_auto
    "personal" -> R.string.feature_accounts_ui_loan_kind_personal
    "student" -> R.string.feature_accounts_ui_loan_kind_student
    else -> R.string.feature_accounts_ui_loan_kind_other
}

private fun ratePeriodLabel(period: String): Int = when (period) {
    "monthly" -> R.string.feature_accounts_ui_loan_rate_monthly
    "yearly_nominal" -> R.string.feature_accounts_ui_loan_rate_yearly_nominal
    else -> R.string.feature_accounts_ui_loan_rate_yearly_effective
}

private fun amortizationLabel(method: String): Int =
    if (method == "sac") R.string.feature_accounts_ui_loan_sac else R.string.feature_accounts_ui_loan_price
