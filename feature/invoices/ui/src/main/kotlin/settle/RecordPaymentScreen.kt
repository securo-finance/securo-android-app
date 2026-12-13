package com.usesecuro.feature.invoices.ui.settle

import com.usesecuro.core.ui.state.centeredState
import com.usesecuro.core.designsystem.component.SecuroCard
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import com.usesecuro.core.ui.form.rememberDiscardChangesState
import com.usesecuro.core.ui.form.DiscardChangesGuard
import com.usesecuro.core.designsystem.theme.contentWidth
import com.usesecuro.core.ui.form.AmountInput
import com.usesecuro.core.ui.form.SecuroTextField
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.usesecuro.core.designsystem.component.ShimmerForm
import com.usesecuro.core.designsystem.theme.dims
import com.usesecuro.core.ui.form.DropdownField
import com.usesecuro.core.ui.form.DropdownOption
import com.usesecuro.core.ui.state.ErrorState
import com.usesecuro.core.ui.topbar.SecuroTopAppBar
import com.usesecuro.feature.invoices.repositoryapi.DeductionKind
import com.usesecuro.feature.invoices.repositoryapi.Invoice
import com.usesecuro.feature.invoices.repositoryapi.InvoiceDirection
import com.usesecuro.feature.invoices.repositoryapi.PaymentCandidate
import com.usesecuro.feature.invoices.ui.R
import com.usesecuro.feature.invoices.ui.invoicesErrorText
import com.usesecuro.feature.invoices.ui.labelRes
import com.usesecuro.feature.invoices.ui.list.Amount
import com.usesecuro.feature.invoices.ui.list.formatDate

@Composable
internal fun RecordPaymentRoute(
    invoiceId: String,
    onDone: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: RecordPaymentViewModel = hiltViewModel<RecordPaymentViewModel, RecordPaymentViewModel.Factory>(
        key = "payment/$invoiceId",
        creationCallback = { factory -> factory.create(invoiceId) },
    ),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    // Back with something typed asks first, instead of losing it.
    var edited by rememberSaveable { mutableStateOf(false) }
    val discard = rememberDiscardChangesState()
    DiscardChangesGuard(discard, edited, onDiscard = onBack)
    val currentOnDone by rememberUpdatedState(onDone)
    LaunchedEffect(uiState.isDone) { if (uiState.isDone) currentOnDone() }
    RecordPaymentScreen(
        uiState = uiState,
        onSelect = viewModel::select,
        onFormChange = { edited = true; viewModel.updateForm(it) },
        onSave = viewModel::save,
        onRetry = viewModel::load,
        onBack = { discard.leave(edited, onBack) },
        modifier = modifier,
    )
}

/**
 * Records a payment: the transactions that can pay the invoice, how much of the picked one goes to
 * it, and (when it falls short) whether the difference is a deduction. The keyboard waits for the
 * amount to be touched: it would cover the list to pick from.
 */
@Composable
internal fun RecordPaymentScreen(
    uiState: RecordPaymentUiState,
    onSelect: (String) -> Unit,
    onFormChange: (PaymentForm) -> Unit,
    onSave: () -> Unit,
    onRetry: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val dims = MaterialTheme.dims
    val invoice = uiState.invoice
    val payable = invoice?.direction == InvoiceDirection.PAYABLE
    Scaffold(
        modifier = modifier,
        topBar = {
            SecuroTopAppBar(
                title = stringResource(if (payable) R.string.feature_invoices_ui_record_payment_made else R.string.feature_invoices_ui_record_payment),
                onBack = onBack,
            )
        },
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.TopCenter) {
            when {
                uiState.loadError != null -> ErrorState(
                    message = invoicesErrorText(uiState.loadError),
                    onRetry = onRetry,
                    modifier = Modifier.padding(dims.spacing.l).centeredState()
                )

                uiState.isLoading || invoice == null -> ShimmerForm()
                else -> Column(
                    Modifier
                        .fillMaxSize()
                        .imePadding()
                        .verticalScroll(rememberScrollState())
                        .wrapContentWidth()
                        .contentWidth()
                        .padding(dims.spacing.l),
                    verticalArrangement = Arrangement.spacedBy(dims.spacing.m),
                ) {
                    BalanceLine(invoice)
                    CandidateList(uiState, invoice, onSelect)
                    if (uiState.selected != null) PaymentFields(uiState, invoice, onFormChange)
                    Spacer(Modifier.height(dims.spacing.s))
                    val formError = uiState.form.firstError(invoice, uiState.candidates)
                        .takeIf { uiState.showErrors }
                    val problem = formError?.let { stringResource(it.messageRes) }
                        ?: uiState.failure?.let { invoicesErrorText(it.error, it.code, it.detail) }
                    problem?.let { ProblemCard(it) }
                    Button(
                        onClick = onSave,
                        enabled = !uiState.isSaving && uiState.candidates.isNotEmpty(),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(stringResource(R.string.feature_invoices_ui_record_payment_save))
                    }
                }
            }
        }
    }
}

@Composable
internal fun BalanceLine(invoice: Invoice, modifier: Modifier = Modifier) {
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(
            stringResource(R.string.feature_invoices_ui_balance),
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f),
        )
        Amount(invoice.balance, invoice.currency, style = MaterialTheme.typography.titleMedium)
    }
}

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

/** One row per transaction that can pay it, or why there's none. */
@Composable
private fun CandidateList(
    uiState: RecordPaymentUiState,
    invoice: Invoice,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val dims = MaterialTheme.dims
    Column(
        modifier.fillMaxWidth().selectableGroup(),
        verticalArrangement = Arrangement.spacedBy(dims.spacing.xs)
    ) {
        Text(
            stringResource(R.string.feature_invoices_ui_payment_pick),
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.primary
        )
        if (uiState.candidates.isEmpty()) {
            Text(
                stringResource(R.string.feature_invoices_ui_payment_none, invoice.currency),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        uiState.candidates.forEach { candidate ->
            CandidateRow(
                candidate,
                invoice.currency,
                selected = candidate.transactionId == uiState.form.transactionId,
                onClick = { onSelect(candidate.transactionId) })
        }
    }
}

@Composable
private fun CandidateRow(
    candidate: PaymentCandidate,
    currency: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val dims = MaterialTheme.dims
    Row(
        modifier
            .fillMaxWidth()
            .selectable(selected = selected, onClick = onClick, role = Role.RadioButton)
            .padding(vertical = dims.spacing.xs),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(dims.spacing.s),
    ) {
        RadioButton(selected = selected, onClick = null)
        Column(Modifier.weight(1f)) {
            Text(
                candidate.description.ifBlank { stringResource(R.string.feature_invoices_ui_payment) },
                style = MaterialTheme.typography.bodyMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                formatDate(candidate.date),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Column(horizontalAlignment = Alignment.End) {
            Amount(candidate.amount, candidate.currency ?: currency)
            if (candidate.available < candidate.amount) {
                Row(horizontalArrangement = Arrangement.spacedBy(dims.spacing.xs)) {
                    Text(
                        stringResource(R.string.feature_invoices_ui_payment_left),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Amount(
                        candidate.available,
                        candidate.currency ?: currency,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

private const val NO_DIFFERENCE = "none"

/** The amount, and for a short payment what the difference is. */
@Composable
private fun PaymentFields(
    uiState: RecordPaymentUiState,
    invoice: Invoice,
    onFormChange: (PaymentForm) -> Unit,
    modifier: Modifier = Modifier
) {
    val dims = MaterialTheme.dims
    val form = uiState.form
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(dims.spacing.m)) {
        SecuroTextField(
            value = form.amount,
            onValueChange = { onFormChange(form.copy(amount = it)) },
            label = { Text(stringResource(R.string.feature_invoices_ui_payment_amount)) },
            supportingText = { Text(stringResource(R.string.feature_invoices_ui_payment_amount_hint)) },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            modifier = Modifier.fillMaxWidth(),
            inputTransformation = AmountInput,
        )
        val missing = form.parsedAmount?.let { shortfall(invoice, it) }
        if (missing != null && missing.signum() > 0) {
            SecuroCard {
                Column(
                    Modifier.padding(dims.spacing.m),
                    verticalArrangement = Arrangement.spacedBy(dims.spacing.s)
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(dims.spacing.xs)) {
                        Text(
                            stringResource(R.string.feature_invoices_ui_payment_short_by),
                            style = MaterialTheme.typography.titleSmall
                        )
                        Amount(
                            missing,
                            invoice.currency,
                            style = MaterialTheme.typography.titleSmall
                        )
                    }
                    Text(
                        stringResource(R.string.feature_invoices_ui_payment_difference_hint),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    val options = listOf(
                        DropdownOption(
                            NO_DIFFERENCE,
                            stringResource(R.string.feature_invoices_ui_payment_difference_none)
                        )
                    ) +
                            DeductionKind.entries.map {
                                DropdownOption(
                                    it.wireName,
                                    stringResource(it.labelRes)
                                )
                            }
                    DropdownField(
                        label = stringResource(R.string.feature_invoices_ui_payment_difference),
                        selectedId = form.differenceKind?.wireName ?: NO_DIFFERENCE,
                        options = options,
                        onSelect = { id -> onFormChange(form.copy(differenceKind = DeductionKind.entries.firstOrNull { it.wireName == id })) },
                        modifier = Modifier.fillMaxWidth(),
                    )
                    if (form.differenceKind != null) {
                        SecuroTextField(
                            value = form.differenceNote,
                            onValueChange = { onFormChange(form.copy(differenceNote = it)) },
                            label = { Text(stringResource(R.string.feature_invoices_ui_deduction_note)) },
                            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            }
        }
    }
}

private val PaymentFormError.messageRes: Int
    get() = when (this) {
        PaymentFormError.NO_TRANSACTION -> R.string.feature_invoices_ui_payment_error_pick
        PaymentFormError.AMOUNT_INVALID -> R.string.feature_invoices_ui_form_total_invalid
        PaymentFormError.AMOUNT_NOT_POSITIVE -> R.string.feature_invoices_ui_code_amount_not_positive
        PaymentFormError.OVER_BALANCE -> R.string.feature_invoices_ui_code_over_allocation
        PaymentFormError.OVER_TRANSACTION -> R.string.feature_invoices_ui_payment_error_over_transaction
        PaymentFormError.NOTE_TOO_LONG -> R.string.feature_invoices_ui_error_note_too_long
    }
