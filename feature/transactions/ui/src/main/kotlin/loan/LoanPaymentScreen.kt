package com.usesecuro.feature.transactions.ui.loan

import com.usesecuro.core.ui.state.centeredState
import androidx.compose.foundation.layout.Arrangement
import com.usesecuro.core.designsystem.theme.centeredScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import com.usesecuro.core.ui.snackbar.SecuroSnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.usesecuro.core.common.money.parseAmount
import com.usesecuro.core.designsystem.component.SecuroCard
import com.usesecuro.core.designsystem.component.ShimmerLines
import com.usesecuro.core.designsystem.theme.dims
import com.usesecuro.core.model.Money
import com.usesecuro.core.ui.form.AmountInput
import com.usesecuro.core.ui.form.DiscardChangesGuard
import com.usesecuro.core.ui.form.rememberAutoFocus
import com.usesecuro.core.ui.form.rememberDiscardChangesState
import com.usesecuro.core.ui.form.SecuroTextField
import com.usesecuro.core.ui.money.LocalHideAmounts
import com.usesecuro.core.ui.money.MASKED_AMOUNT
import com.usesecuro.core.ui.money.format
import com.usesecuro.core.ui.state.ErrorState
import com.usesecuro.core.ui.topbar.SecuroTopAppBar
import com.usesecuro.feature.transactions.repositoryapi.TransactionsError
import com.usesecuro.feature.transactions.ui.R
import com.usesecuro.feature.transactions.ui.messageRes
import java.math.BigDecimal
import java.math.RoundingMode

@Composable
internal fun LoanPaymentRoute(
    transactionId: String,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: LoanPaymentViewModel = hiltViewModel<LoanPaymentViewModel, LoanPaymentViewModel.Factory>(
        key = transactionId,
        creationCallback = { factory -> factory.create(transactionId) },
    ),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    // Back with something typed asks first, instead of losing it.
    val discard = rememberDiscardChangesState()
    DiscardChangesGuard(discard, uiState.hasChanges, onDiscard = onBack)
    LoanPaymentScreen(
        uiState = uiState,
        actions = LoanPaymentActions(
            onPrincipalChange = viewModel::onPrincipalChange,
            onInterestChange = viewModel::onInterestChange,
            onSave = viewModel::save,
            onRemove = viewModel::remove,
            onRetry = viewModel::load,
            onDismissMessage = viewModel::dismissMessage,
        ),
        onBack = { discard.leave(uiState.hasChanges, onBack) },
        modifier = modifier,
    )
}

internal data class LoanPaymentActions(
    val onPrincipalChange: (id: String, text: String) -> Unit = { _, _ -> },
    val onInterestChange: (id: String, text: String) -> Unit = { _, _ -> },
    val onSave: () -> Unit = {},
    val onRemove: () -> Unit = {},
    val onRetry: () -> Unit = {},
    val onDismissMessage: () -> Unit = {},
)

/** The web's "Loan payment breakdown": principal and interest per loan, adding up to the payment. */
@Composable
internal fun LoanPaymentScreen(
    uiState: LoanPaymentUiState,
    actions: LoanPaymentActions,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val dims = MaterialTheme.dims
    val snackbar = remember { SnackbarHostState() }
    val message = uiState.message?.let { messageText(it) }
    LaunchedEffect(message) {
        if (message != null) {
            snackbar.showSnackbar(message)
            actions.onDismissMessage()
        }
    }
    Scaffold(
        modifier = modifier,
        topBar = { SecuroTopAppBar(title = stringResource(R.string.feature_transactions_ui_loan_title), onBack = onBack) },
        snackbarHost = { SecuroSnackbarHost(snackbar) },
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.TopCenter) {
            val payment = uiState.payment
            when {
                uiState.isLoading -> ShimmerLines(Modifier.padding(dims.spacing.l))
                uiState.loadError != null || payment == null -> ErrorState(
                    message = stringResource((uiState.loadError ?: TransactionsError.SERVER_ERROR).messageRes),
                    onRetry = actions.onRetry,
                    modifier = Modifier.padding(dims.spacing.xl).centeredState(),
                )

                else -> Column(
                    Modifier.fillMaxSize().centeredScroll(rememberScrollState(), dims.layout.formMaxWidth).imePadding().padding(dims.spacing.l),
                    verticalArrangement = Arrangement.spacedBy(dims.spacing.m),
                ) {
                    BreakdownForm(uiState, payment, actions)
                }
            }
        }
    }
}

@Composable
private fun ColumnScope.BreakdownForm(uiState: LoanPaymentUiState, payment: Money, actions: LoanPaymentActions) {
    val dims = MaterialTheme.dims
    val secondary = MaterialTheme.colorScheme.onSurfaceVariant
    Text(
        stringResource(R.string.feature_transactions_ui_loan_currency_hint, payment.currency.value),
        style = MaterialTheme.typography.bodyMedium,
        color = secondary,
    )
    // The first loan's principal takes the keyboard, like every form's first field.
    val autoFocus = rememberAutoFocus()
    for ((index, row) in uiState.rows.withIndex()) {
        SecuroCard(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(dims.spacing.l), verticalArrangement = Arrangement.spacedBy(dims.spacing.s)) {
                Text(row.name, style = MaterialTheme.typography.titleMedium)
                // One above the other: each gets the width an amount needs.
                PartField(
                    R.string.feature_transactions_ui_loan_principal,
                    row.principal,
                    { actions.onPrincipalChange(row.id, it) },
                    if (index == 0) Modifier.focusRequester(autoFocus).fillMaxWidth() else Modifier.fillMaxWidth(),
                )
                PartField(R.string.feature_transactions_ui_loan_interest, row.interest, { actions.onInterestChange(row.id, it) }, Modifier.fillMaxWidth())
                Text(
                    stringResource(R.string.feature_transactions_ui_loan_split, percent(row.principal, payment), percent(row.interest, payment)),
                    style = MaterialTheme.typography.bodySmall,
                    color = secondary,
                )
            }
        }
    }
    val locale = LocalLocale.current.platformLocale
    val hide = LocalHideAmounts.current
    val total = uiState.partsTotal?.let { Money(it.setScale(Money.SCALE, RoundingMode.HALF_EVEN), payment.currency) }
    Text(
        stringResource(
            R.string.feature_transactions_ui_loan_total,
            if (hide) MASKED_AMOUNT else total?.format(locale) ?: "—",
            if (hide) MASKED_AMOUNT else payment.format(locale),
        ),
        style = MaterialTheme.typography.bodyMedium,
    )
    if (uiState.saved.any { it.historical }) Note(R.string.feature_transactions_ui_loan_historical)
    if (uiState.saved.any { it.bankManaged }) Note(R.string.feature_transactions_ui_loan_bank_managed)
    Button(onClick = actions.onSave, enabled = uiState.canSave, modifier = Modifier.fillMaxWidth()) {
        Text(stringResource(R.string.feature_transactions_ui_loan_save))
    }
    if (uiState.saved.isNotEmpty()) {
        OutlinedButton(onClick = actions.onRemove, enabled = !uiState.isWorking, modifier = Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.feature_transactions_ui_loan_remove))
        }
    }
}

@Composable
private fun PartField(label: Int, value: String, onChange: (String) -> Unit, modifier: Modifier = Modifier) {
    SecuroTextField(
        value = value,
        onValueChange = onChange,
        label = { Text(stringResource(label)) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        inputTransformation = AmountInput,
        modifier = modifier,
    )
}

@Composable
private fun Note(text: Int) {
    Text(stringResource(text), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

/** A part's share of the payment, one decimal like the web. */
private fun percent(text: String, payment: Money): String {
    val part = parseAmount(text) ?: BigDecimal.ZERO
    if (payment.amount.signum() == 0) return "0.0"
    return part.multiply(BigDecimal(PERCENT)).divide(payment.amount, 1, RoundingMode.HALF_EVEN).toPlainString()
}

private const val PERCENT = 100

@Composable
@ReadOnlyComposable
private fun messageText(message: LoanMessage): String = when (message) {
    LoanMessage.Saved -> stringResource(R.string.feature_transactions_ui_loan_saved)
    LoanMessage.Removed -> stringResource(R.string.feature_transactions_ui_loan_removed)
    // Securo says why (the parts don't add up, an ignored category…); else the web's line.
    is LoanMessage.Failed -> message.detail?.takeIf { message.error == TransactionsError.REJECTED }
        ?: if (message.error == TransactionsError.REJECTED) {
            stringResource(R.string.feature_transactions_ui_loan_save_error)
        } else {
            stringResource(message.error.messageRes)
        }
}
