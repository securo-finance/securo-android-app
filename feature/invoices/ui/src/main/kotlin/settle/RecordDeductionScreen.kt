package com.usesecuro.feature.invoices.ui.settle

import com.usesecuro.core.ui.state.centeredState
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
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.usesecuro.core.designsystem.component.ShimmerForm
import com.usesecuro.core.designsystem.theme.dims
import com.usesecuro.core.ui.form.DropdownField
import com.usesecuro.core.ui.form.DropdownOption
import com.usesecuro.core.ui.form.rememberAutoFocus
import com.usesecuro.core.ui.state.ErrorState
import com.usesecuro.core.ui.topbar.SecuroTopAppBar
import com.usesecuro.feature.invoices.repositoryapi.DeductionKind
import com.usesecuro.feature.invoices.ui.R
import com.usesecuro.feature.invoices.ui.invoicesErrorText
import com.usesecuro.feature.invoices.ui.labelRes

@Composable
internal fun RecordDeductionRoute(
    invoiceId: String,
    onDone: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: RecordDeductionViewModel = hiltViewModel<RecordDeductionViewModel, RecordDeductionViewModel.Factory>(
        key = "deduction/$invoiceId",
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
    RecordDeductionScreen(
        uiState,
        { edited = true; viewModel.updateForm(it) },
        viewModel::save,
        viewModel::load,
        { discard.leave(edited, onBack) },
        modifier
    )
}

/** Records a deduction: why, how much (what's left at most), which tax for a withholding, and a note. */
@Composable
internal fun RecordDeductionScreen(
    uiState: RecordDeductionUiState,
    onFormChange: (DeductionForm) -> Unit,
    onSave: () -> Unit,
    onRetry: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val dims = MaterialTheme.dims
    val invoice = uiState.invoice
    Scaffold(
        modifier = modifier,
        topBar = {
            SecuroTopAppBar(
                title = stringResource(R.string.feature_invoices_ui_record_deduction),
                onBack = onBack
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
                    val form = uiState.form
                    Text(
                        stringResource(R.string.feature_invoices_ui_deduction_body),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    BalanceLine(invoice)
                    SecuroTextField(
                        value = form.amount,
                        onValueChange = { onFormChange(form.copy(amount = it)) },
                        label = { Text(stringResource(R.string.feature_invoices_ui_amount)) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.fillMaxWidth().focusRequester(rememberAutoFocus()),
                        inputTransformation = AmountInput,
                    )
                    DropdownField(
                        label = stringResource(R.string.feature_invoices_ui_deduction_kind),
                        selectedId = form.kind.wireName,
                        options = DeductionKind.entries.map {
                            DropdownOption(
                                it.wireName,
                                stringResource(it.labelRes)
                            )
                        },
                        onSelect = { id -> onFormChange(form.copy(kind = DeductionKind.fromWire(id))) },
                        modifier = Modifier.fillMaxWidth(),
                    )
                    if (form.kind == DeductionKind.WITHHOLDING_TAX) {
                        SecuroTextField(
                            value = form.taxKind,
                            onValueChange = { onFormChange(form.copy(taxKind = it)) },
                            label = { Text(stringResource(R.string.feature_invoices_ui_deduction_tax_kind)) },
                            supportingText = { Text(stringResource(R.string.feature_invoices_ui_deduction_tax_kind_hint)) },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                    SecuroTextField(
                        value = form.note,
                        onValueChange = { onFormChange(form.copy(note = it)) },
                        label = { Text(stringResource(R.string.feature_invoices_ui_deduction_note)) },
                        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(Modifier.height(dims.spacing.s))
                    val formError = form.firstError(invoice.balance).takeIf { uiState.showErrors }
                    val problem = formError?.let { stringResource(it.messageRes) }
                        ?: uiState.failure?.let { invoicesErrorText(it.error, it.code, it.detail) }
                    problem?.let { ProblemCard(it) }
                    Button(
                        onClick = onSave,
                        enabled = !uiState.isSaving,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(stringResource(R.string.feature_invoices_ui_record_deduction_save))
                    }
                }
            }
        }
    }
}

private val DeductionFormError.messageRes: Int
    get() = when (this) {
        DeductionFormError.AMOUNT_INVALID -> R.string.feature_invoices_ui_form_total_invalid
        DeductionFormError.AMOUNT_NOT_POSITIVE -> R.string.feature_invoices_ui_code_amount_not_positive
        DeductionFormError.OVER_BALANCE -> R.string.feature_invoices_ui_code_over_allocation
        DeductionFormError.TAX_KIND_TOO_LONG -> R.string.feature_invoices_ui_deduction_error_tax_kind
        DeductionFormError.NOTE_TOO_LONG -> R.string.feature_invoices_ui_error_note_too_long
    }
