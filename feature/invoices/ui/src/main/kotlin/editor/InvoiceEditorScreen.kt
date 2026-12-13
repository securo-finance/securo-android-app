package com.usesecuro.feature.invoices.ui.editor

import com.usesecuro.core.ui.state.centeredState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import com.usesecuro.core.ui.form.rememberDiscardChangesState
import com.usesecuro.core.ui.form.DiscardChangesGuard
import com.usesecuro.core.designsystem.theme.contentWidth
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.usesecuro.core.designsystem.component.ShimmerForm
import com.usesecuro.core.designsystem.theme.dims
import com.usesecuro.core.ui.form.CreateFromSearch
import com.usesecuro.core.ui.state.ErrorState
import com.usesecuro.core.ui.topbar.SecuroTopAppBar
import com.usesecuro.core.ui.workspace.LocalWorkspaceAccess
import com.usesecuro.core.ui.workspace.ReadOnlyNotice
import com.usesecuro.feature.invoices.repositoryapi.InvoiceDirection
import com.usesecuro.feature.invoices.ui.R
import com.usesecuro.feature.invoices.ui.invoicesErrorText

@Composable
internal fun InvoiceEditorRoute(
    invoiceId: String?,
    payable: Boolean,
    onDone: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: InvoiceEditorViewModel = hiltViewModel<InvoiceEditorViewModel, InvoiceEditorViewModel.Factory>(
        key = "${invoiceId.orEmpty()}:$payable",
        creationCallback = { factory -> factory.create(invoiceId, payable) },
    ),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    // Back with something typed asks first, instead of losing it.
    var edited by rememberSaveable { mutableStateOf(false) }
    val discard = rememberDiscardChangesState()
    DiscardChangesGuard(discard, edited, onDiscard = onBack)
    val currentOnDone by rememberUpdatedState(onDone)
    LaunchedEffect(uiState.isDone) { if (uiState.isDone) currentOnDone() }
    InvoiceEditorScreen(
        uiState = uiState,
        onFormChange = { edited = true; viewModel.updateForm(it) },
        onSave = viewModel::save,
        createPayee = CreateFromSearch(
            uiState.payeeCreate,
            viewModel::createPayee,
            viewModel::clearCreateError
        ),
        onBack = { discard.leave(edited, onBack) },
        modifier = modifier,
    )
}

/**
 * The invoice form: client, currency, dates, the amount (one total or line items), installments
 * and notes, then the save buttons. An issued invoice shows only its notes, the one thing Securo
 * still lets change.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun InvoiceEditorScreen(
    uiState: InvoiceEditorUiState,
    onFormChange: (InvoiceForm) -> Unit,
    onSave: (asDraft: Boolean) -> Unit,
    createPayee: CreateFromSearch?,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val dims = MaterialTheme.dims
    val title = when {
        uiState.notesOnly -> R.string.feature_invoices_ui_edit_notes
        !uiState.isNew -> R.string.feature_invoices_ui_edit_draft
        uiState.direction == InvoiceDirection.PAYABLE -> R.string.feature_invoices_ui_new_bill
        else -> R.string.feature_invoices_ui_new
    }
    Scaffold(
        modifier = modifier,
        topBar = { SecuroTopAppBar(title = stringResource(title), onBack = onBack) },
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.TopCenter) {
            when {
                uiState.loadError != null -> ErrorState(
                    message = invoicesErrorText(uiState.loadError),
                    onRetry = onBack,
                    modifier = Modifier.padding(dims.spacing.l).centeredState()
                )

                uiState.isLoading -> ShimmerForm()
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
                    val canWrite = LocalWorkspaceAccess.current.canWrite
                    if (uiState.notesOnly) {
                        Text(
                            stringResource(R.string.feature_invoices_ui_notes_only),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        NotesSection(
                            uiState.form,
                            onFormChange,
                            enabled = canWrite,
                            focusFirst = true
                        )
                    } else {
                        ClientSection(uiState, onFormChange, createPayee.takeIf { canWrite })
                        DatesSection(uiState, onFormChange)
                        AmountSection(uiState, onFormChange)
                        InstallmentsSection(uiState, onFormChange)
                        NotesSection(
                            uiState.form,
                            onFormChange,
                            enabled = canWrite,
                            focusFirst = false
                        )
                    }
                    Spacer(Modifier.height(dims.spacing.s))
                    if (canWrite) SaveButtons(uiState, onSave) else ReadOnlyNotice()
                }
            }
        }
    }
}

/** What stops the save (the form's first problem, or Securo's refusal), then the buttons. */
@Composable
private fun SaveButtons(
    uiState: InvoiceEditorUiState,
    onSave: (asDraft: Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    val dims = MaterialTheme.dims
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(dims.spacing.s)) {
        val issuing = uiState.isNew && uiState.settings.issuesOnCreate
        val formError = uiState.form.firstError(uiState.settings, issuing)
            .takeIf { uiState.showErrors && !uiState.notesOnly }
        val problem = formError?.let { stringResource(it.messageRes) }
            ?: uiState.failure?.let { invoicesErrorText(it.error, it.code, it.detail) }
        problem?.let {
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer)) {
                Text(
                    it,
                    color = MaterialTheme.colorScheme.onErrorContainer,
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(dims.spacing.m)
                )
            }
        }
        val enabled = !uiState.isSaving
        when {
            !uiState.isNew -> Button(
                onClick = { onSave(false) },
                enabled = enabled,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(stringResource(R.string.feature_invoices_ui_save_changes))
            }

            issuing -> {
                Button(
                    onClick = { onSave(false) },
                    enabled = enabled,
                    modifier = Modifier.fillMaxWidth()
                ) { Text(stringResource(R.string.feature_invoices_ui_create)) }
                OutlinedButton(
                    onClick = { onSave(true) },
                    enabled = enabled,
                    modifier = Modifier.fillMaxWidth()
                ) { Text(stringResource(R.string.feature_invoices_ui_save_draft)) }
            }

            else -> Button(
                onClick = { onSave(true) },
                enabled = enabled,
                modifier = Modifier.fillMaxWidth()
            ) { Text(stringResource(R.string.feature_invoices_ui_save_draft)) }
        }
    }
}
