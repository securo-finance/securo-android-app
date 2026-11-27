package com.usesecuro.feature.transactions.ui.editor

import androidx.compose.foundation.layout.Column
import com.usesecuro.core.ui.money.format
import com.usesecuro.core.ui.money.LocalHideAmounts
import com.usesecuro.core.model.Money
import com.usesecuro.core.model.CurrencyCode
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.material3.TextButton
import com.usesecuro.core.ui.form.AmountInput
import com.usesecuro.core.ui.form.SecuroTextField
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import com.usesecuro.core.common.money.parseAmount
import com.usesecuro.core.ui.calculator.CalculatorButton
import com.usesecuro.core.ui.calculator.CalculatorSheet
import com.usesecuro.core.ui.calculator.toFieldText
import com.usesecuro.feature.transactions.repositoryapi.TransactionType
import com.usesecuro.feature.transactions.ui.R

/**
 * A transfer between accounts in different currencies (Securo 0.14.2): what reached the destination
 * account, in its currency, with the calculator. Under it, the rate both amounts imply.
 */
@Composable
internal fun AmountReceivedField(
    uiState: TransactionEditorUiState,
    onFormChange: (TransactionForm) -> Unit,
    modifier: Modifier = Modifier
) {
    val form = uiState.form
    val invalid = TransactionFormError.INVALID_AMOUNT_RECEIVED in uiState.errors
    val toCurrency = uiState.toCurrency.orEmpty()
    val fromCurrency = uiState.accounts.firstOrNull { it.id == form.accountId }?.currency
        ?: uiState.currency.orEmpty()
    val rate = impliedRate(form.amount, form.amountReceived)
    var showCalculator by rememberSaveable { mutableStateOf(false) }
    val supporting = when {
        invalid -> stringResource(R.string.feature_transactions_ui_error_amount_received)
        rate != null -> stringResource(
            R.string.feature_transactions_ui_transfer_rate,
            fromCurrency,
            rate.toPlainString(),
            toCurrency
        )

        else -> stringResource(R.string.feature_transactions_ui_amount_received_hint, toCurrency)
    }
    // Nothing typed yet: offer the amount the accounts' exchange rates suggest.
    val from = uiState.accounts.firstOrNull { it.id == form.accountId }
    val to = uiState.accounts.firstOrNull { it.id == form.toAccountId }
    val estimate = parseAmount(form.amount)?.let { amount ->
        if (form.amountReceived.isBlank() && from != null && to != null) {
            estimatedAmountReceived(amount, from, to, uiState.primaryCurrency)
        } else {
            null
        }
    }
    Column(modifier.fillMaxWidth()) {
        SecuroTextField(
            value = form.amountReceived,
            onValueChange = { onFormChange(form.copy(amountReceived = it)) },
            label = { Text(stringResource(R.string.feature_transactions_ui_amount_received)) },
            suffix = { Text(toCurrency) },
            trailingIcon = { CalculatorButton(onClick = { showCalculator = true }) },
            isError = invalid,
            supportingText = { Text(supporting) },
            singleLine = true,
            keyboardOptions = KeyboardOptions(
                keyboardType = KeyboardType.Decimal,
                imeAction = ImeAction.Next
            ),
            modifier = Modifier.fillMaxWidth(),
            inputTransformation = AmountInput,
        )
        if (estimate != null && !LocalHideAmounts.current) {
            val text =
                Money(estimate, CurrencyCode(toCurrency)).format(LocalLocale.current.platformLocale)
            TextButton(onClick = { onFormChange(form.copy(amountReceived = estimate.toFieldText())) }) {
                Text(stringResource(R.string.feature_transactions_ui_use_estimate, text))
            }
        }
    }
    if (showCalculator) {
        CalculatorSheet(
            initial = parseAmount(form.amountReceived),
            onResult = { result ->
                showCalculator = false
                onFormChange(form.copy(amountReceived = result.abs().toFieldText()))
            },
            onDismiss = { showCalculator = false },
        )
    }
}

/**
 * A synced cross-currency transfer: the other side's amount, read-only. Each side's amount is
 * edited on that side, as in Securo, which keeps a typed amount on the other one.
 */
@Composable
internal fun OtherSideAmountField(
    uiState: TransactionEditorUiState,
    modifier: Modifier = Modifier
) {
    val transaction = uiState.transaction ?: return
    val other = transaction.transfer?.counterpartAmount ?: return
    // Opened on the side the money reached, the other one is what was sent.
    val incoming = transaction.type == TransactionType.CREDIT
    val sent = if (incoming) other else transaction.amount
    val received = if (incoming) transaction.amount else other
    val rate = impliedRate(sent.amount.toPlainString(), received.amount.toPlainString())
    val hint = stringResource(R.string.feature_transactions_ui_other_side_amount_hint)
    val supporting = rate?.let {
        val rateText = stringResource(
            R.string.feature_transactions_ui_transfer_rate,
            sent.currency.value,
            it.toPlainString(),
            received.currency.value
        )
        stringResource(R.string.feature_transactions_ui_rate_and_hint, rateText, hint)
    } ?: hint
    SecuroTextField(
        value = other.amount.toPlainString(),
        onValueChange = {},
        label = { Text(stringResource(if (incoming) R.string.feature_transactions_ui_amount_sent else R.string.feature_transactions_ui_amount_received)) },
        suffix = { Text(other.currency.value) },
        enabled = false,
        supportingText = { Text(supporting) },
        singleLine = true,
        modifier = modifier.fillMaxWidth(),
    )
}
