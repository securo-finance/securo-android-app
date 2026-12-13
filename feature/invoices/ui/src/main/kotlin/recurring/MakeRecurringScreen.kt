package com.usesecuro.feature.invoices.ui.recurring

import com.usesecuro.core.ui.state.centeredState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import com.usesecuro.core.ui.form.rememberDiscardChangesState
import com.usesecuro.core.ui.form.DiscardChangesGuard
import com.usesecuro.core.designsystem.theme.contentWidth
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
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.usesecuro.core.designsystem.component.ShimmerForm
import com.usesecuro.core.designsystem.theme.dims
import com.usesecuro.core.ui.form.rememberAutoFocus
import com.usesecuro.core.ui.state.ErrorState
import com.usesecuro.core.ui.topbar.SecuroTopAppBar
import com.usesecuro.core.ui.workspace.LocalWorkspaceAccess
import com.usesecuro.core.ui.workspace.ReadOnlyNotice
import com.usesecuro.feature.invoices.ui.R
import com.usesecuro.feature.invoices.ui.invoicesErrorText
import com.usesecuro.feature.invoices.ui.list.formatDate

@Composable
internal fun MakeRecurringRoute(
    invoiceId: String,
    onCreated: (String) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: MakeRecurringViewModel = hiltViewModel<MakeRecurringViewModel, MakeRecurringViewModel.Factory>(
        key = invoiceId,
        creationCallback = { factory -> factory.create(invoiceId) },
    ),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    // Back with something typed asks first, instead of losing it.
    var edited by rememberSaveable { mutableStateOf(false) }
    val discard = rememberDiscardChangesState()
    DiscardChangesGuard(discard, edited, onDiscard = onBack)
    val currentOnCreated by rememberUpdatedState(onCreated)
    LaunchedEffect(uiState.createdId) { uiState.createdId?.let(currentOnCreated) }
    MakeRecurringScreen(
        uiState = uiState,
        onNameChange = { edited = true; viewModel.updateName(it) },
        onFormChange = { edited = true; viewModel.updateForm(it) },
        onSave = viewModel::save,
        onBack = { discard.leave(edited, onBack) },
        modifier = modifier,
    )
}

/**
 * Repeats an issued invoice: a name (blank names it after the first line), how often, from when
 * (empty: the invoice's date, which becomes the first period), the end and the payment terms.
 */
@Composable
internal fun MakeRecurringScreen(
    uiState: MakeRecurringUiState,
    onNameChange: (String) -> Unit,
    onFormChange: (AgreementForm) -> Unit,
    onSave: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val dims = MaterialTheme.dims
    Scaffold(
        modifier = modifier,
        topBar = {
            SecuroTopAppBar(
                title = stringResource(R.string.feature_invoices_ui_make_recurring),
                onBack = onBack
            )
        }) { padding ->
        Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.TopCenter) {
            val invoice = uiState.invoice
            when {
                uiState.loadError != null -> ErrorState(
                    message = invoicesErrorText(uiState.loadError),
                    onRetry = onBack,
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
                    Hint(stringResource(R.string.feature_invoices_ui_make_recurring_hint))
                    SecuroTextField(
                        value = uiState.name,
                        onValueChange = onNameChange,
                        label = { Text(stringResource(R.string.feature_invoices_ui_schedule_name)) },
                        supportingText = { Text(stringResource(R.string.feature_invoices_ui_make_recurring_name_hint)) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                        modifier = Modifier.fillMaxWidth().focusRequester(rememberAutoFocus()),
                    )
                    AgreementFields(
                        form = uiState.form,
                        onChange = onFormChange,
                        startHint = stringResource(
                            R.string.feature_invoices_ui_make_recurring_start_hint,
                            formatDate(invoice.issueDate)
                        ),
                        termsHint = stringResource(R.string.feature_invoices_ui_make_recurring_terms_hint),
                        onClearStart = { onFormChange(uiState.form.copy(startDate = null)) },
                    )
                    Spacer(Modifier.height(dims.spacing.s))
                    val problem = uiState.error.takeIf { uiState.showErrors }?.let { error ->
                        when (error) {
                            is MakeRecurringError.Agreement -> scheduleFormErrorText(error.error)
                            MakeRecurringError.StartAfterInvoice -> stringResource(R.string.feature_invoices_ui_code_start_after_invoice)
                        }
                    } ?: uiState.failure?.let { invoicesErrorText(it.error, it.code, it.detail) }
                    problem?.let { ProblemCard(it) }
                    if (LocalWorkspaceAccess.current.canWrite) {
                        Button(
                            onClick = onSave,
                            enabled = !uiState.isSaving,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(stringResource(R.string.feature_invoices_ui_make_recurring))
                        }
                    } else {
                        ReadOnlyNotice()
                    }
                }
            }
        }
    }
}
