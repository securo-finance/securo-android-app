package com.usesecuro.feature.invoices.ui.recurring

import com.usesecuro.core.ui.state.centeredState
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
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.usesecuro.core.designsystem.component.ShimmerForm
import com.usesecuro.core.designsystem.theme.dims
import com.usesecuro.core.ui.dialog.SecuroAlertDialog
import com.usesecuro.core.ui.state.ErrorState
import com.usesecuro.core.ui.topbar.SecuroTopAppBar
import com.usesecuro.core.ui.workspace.LocalWorkspaceAccess
import com.usesecuro.core.ui.workspace.ReadOnlyNotice
import com.usesecuro.feature.invoices.repositoryapi.TaxFields
import com.usesecuro.feature.invoices.ui.R
import com.usesecuro.feature.invoices.ui.invoicesErrorText

@Composable
internal fun TermEditorRoute(
    scheduleId: String,
    termId: String?,
    onDone: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: TermEditorViewModel = hiltViewModel<TermEditorViewModel, TermEditorViewModel.Factory>(
        key = "$scheduleId:${termId.orEmpty()}",
        creationCallback = { factory -> factory.create(scheduleId, termId) },
    ),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    // Back with something typed asks first, instead of losing it.
    var edited by rememberSaveable { mutableStateOf(false) }
    val discard = rememberDiscardChangesState()
    DiscardChangesGuard(discard, edited, onDiscard = onBack)
    val currentOnDone by rememberUpdatedState(onDone)
    LaunchedEffect(uiState.isDone) { if (uiState.isDone) currentOnDone() }
    TermEditorScreen(
        uiState,
        onFormChange = { edited = true; viewModel.updateForm(it) },
        onSave = viewModel::save,
        onDelete = viewModel::delete,
        onBack = { discard.leave(edited, onBack) },
        modifier = modifier
    )
}

/**
 * A price term: from which date (fixed for the first one), its lines with the catalog, a discount
 * and the totals; Save, and Delete for a later term no invoice used.
 */
@Composable
internal fun TermEditorScreen(
    uiState: TermEditorUiState,
    onFormChange: (TermForm) -> Unit,
    onSave: () -> Unit,
    onDelete: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val dims = MaterialTheme.dims
    var confirmDelete by rememberSaveable { mutableStateOf(false) }
    val title =
        if (uiState.isNew) R.string.feature_invoices_ui_term_new else R.string.feature_invoices_ui_term_edit
    Scaffold(
        modifier = modifier,
        topBar = { SecuroTopAppBar(title = stringResource(title), onBack = onBack) }) { padding ->
        Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.TopCenter) {
            val schedule = uiState.schedule
            when {
                uiState.loadError != null -> ErrorState(
                    message = invoicesErrorText(uiState.loadError),
                    onRetry = onBack,
                    modifier = Modifier.padding(dims.spacing.l).centeredState()
                )

                uiState.isLoading || schedule == null -> ShimmerForm()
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
                    Hint(
                        stringResource(
                            if (uiState.isNew) R.string.feature_invoices_ui_term_new_hint else R.string.feature_invoices_ui_term_edit_hint,
                            schedule.name
                        )
                    )
                    TermFields(
                        term = uiState.form,
                        onChange = onFormChange,
                        currency = schedule.currency,
                        showTax = uiState.settings.taxFields != TaxFields.HIDDEN,
                        catalog = uiState.catalog,
                        showDate = !uiState.isFirst,
                        focusFirstLine = uiState.isNew,
                    )
                    Spacer(Modifier.height(dims.spacing.s))
                    val start = schedule.startDate.takeUnless { uiState.isFirst }
                    val problem = uiState.form.firstError(uiState.settings.taxFields, start)
                        .takeIf { uiState.showErrors }?.let { scheduleFormErrorText(it) }
                        ?: uiState.failure?.let { invoicesErrorText(it.error, it.code, it.detail) }
                    problem?.let { ProblemCard(it) }
                    when {
                        !LocalWorkspaceAccess.current.canWrite -> ReadOnlyNotice()
                        !uiState.canEdit -> Hint(stringResource(R.string.feature_invoices_ui_code_schedule_ended))
                        else -> {
                            Button(
                                onClick = onSave,
                                enabled = !uiState.isSaving,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(stringResource(if (uiState.isNew) R.string.feature_invoices_ui_term_add else R.string.feature_invoices_ui_save_changes))
                            }
                            if (!uiState.isNew && !uiState.isFirst) {
                                OutlinedButton(
                                    onClick = { confirmDelete = true },
                                    enabled = !uiState.isSaving,
                                    colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                                    modifier = Modifier.fillMaxWidth(),
                                ) { Text(stringResource(R.string.feature_invoices_ui_delete)) }
                            }
                        }
                    }
                }
            }
        }
    }
    if (confirmDelete) {
        SecuroAlertDialog(
            title = stringResource(R.string.feature_invoices_ui_term_delete_title),
            text = stringResource(R.string.feature_invoices_ui_term_delete_body),
            confirmText = stringResource(R.string.feature_invoices_ui_delete),
            onConfirm = {
                confirmDelete = false
                onDelete()
            },
            onDismiss = { confirmDelete = false },
            destructive = true,
        )
    }
}
