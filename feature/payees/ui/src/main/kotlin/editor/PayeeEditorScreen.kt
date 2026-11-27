package com.usesecuro.feature.payees.ui.editor

import com.usesecuro.core.ui.form.SegmentedLabel
import com.usesecuro.core.ui.form.FormSectionTitle
import com.usesecuro.core.ui.form.SaveButton
import com.usesecuro.core.ui.form.rememberDiscardChangesState
import com.usesecuro.core.ui.form.DiscardChangesGuard
import com.usesecuro.core.ui.form.SecuroTextField
import com.usesecuro.core.ui.workspace.ReadOnlyNotice
import com.usesecuro.core.ui.workspace.LocalWorkspaceAccess
import com.usesecuro.core.designsystem.theme.dims
import com.usesecuro.core.ui.dialog.SecuroAlertDialog
import com.usesecuro.core.ui.topbar.SecuroTopAppBar
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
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
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.usesecuro.core.designsystem.component.ShimmerForm
import com.usesecuro.core.ui.form.rememberAutoFocus
import com.usesecuro.feature.payees.repositoryapi.PayeeType
import com.usesecuro.feature.payees.ui.R
import com.usesecuro.feature.payees.ui.labelRes
import com.usesecuro.feature.payees.ui.messageRes

@Composable
internal fun PayeeEditorRoute(
    payeeId: String?,
    onDone: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: PayeeEditorViewModel = hiltViewModel<PayeeEditorViewModel, PayeeEditorViewModel.Factory>(
        key = payeeId ?: "new",
        creationCallback = { it.create(payeeId) }),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val currentOnDone by rememberUpdatedState(onDone)
    LaunchedEffect(uiState.isDone) {
        if (uiState.isDone) currentOnDone()
    }
    PayeeEditorScreen(
        uiState,
        viewModel::onFormChange,
        viewModel::save,
        viewModel::delete,
        onBack,
        modifier
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun PayeeEditorScreen(
    uiState: PayeeEditorUiState,
    onFormChange: (PayeeForm) -> Unit,
    onSave: () -> Unit,
    onDelete: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var confirmDelete by rememberSaveable { mutableStateOf(false) }
    // Back with something typed asks first, instead of losing it.
    val discard = rememberDiscardChangesState()
    val hasChanges = uiState.hasChanges && !uiState.isDone
    DiscardChangesGuard(discard, hasChanges, onDiscard = onBack)
    Scaffold(
        modifier = modifier,
        topBar = {
            SecuroTopAppBar(
                title = stringResource(if (uiState.isNew) R.string.feature_payees_ui_new_title else R.string.feature_payees_ui_edit_title),
                onBack = { discard.leave(hasChanges, onBack) },
            )
        },
    ) { padding ->
        if (uiState.isLoading) {
            ShimmerForm(Modifier.fillMaxSize().padding(padding))
        } else {
            Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.TopCenter) {
                EditorContent(uiState, onFormChange, onSave, onDelete = { confirmDelete = true })
            }
        }
    }
    if (confirmDelete) {
        SecuroAlertDialog(
            title = pluralStringResource(R.plurals.feature_payees_ui_delete_title, 1, 1),
            confirmText = stringResource(R.string.feature_payees_ui_delete),
            onConfirm = {
                confirmDelete = false
                onDelete()
            },
            onDismiss = { confirmDelete = false },
            text = stringResource(R.string.feature_payees_ui_delete_body),
            dismissText = stringResource(R.string.feature_payees_ui_cancel),
            destructive = true,
        )
    }
}

@Composable
private fun EditorContent(
    uiState: PayeeEditorUiState,
    onFormChange: (PayeeForm) -> Unit,
    onSave: () -> Unit,
    onDelete: () -> Unit
) {
    val dims = MaterialTheme.dims
    val form = uiState.form
    Column(
        modifier = Modifier.widthIn(max = dims.layout.formMaxWidth).fillMaxSize().imePadding()
            .verticalScroll(rememberScrollState()).padding(dims.spacing.l),
        verticalArrangement = Arrangement.spacedBy(dims.spacing.m),
    ) {
        val error = uiState.errorDetail ?: uiState.error?.let { stringResource(it.messageRes) }
        if (error != null) {
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer)) {
                Text(
                    error,
                    color = MaterialTheme.colorScheme.onErrorContainer,
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(dims.spacing.m)
                )
            }
        }
        Field(
            form.name,
            { onFormChange(form.copy(name = it)) },
            R.string.feature_payees_ui_name,
            isError = uiState.nameMissing,
            error = R.string.feature_payees_ui_error_name,
            capitalization = KeyboardCapitalization.Words,
            modifier = Modifier.focusRequester(rememberAutoFocus())
        )
        FormSectionTitle(stringResource(R.string.feature_payees_ui_type))
        // The types Securo stores, then "not specified" (merchant is a role, which the server doesn't accept).
        val types = PayeeType.entries + listOf<PayeeType?>(null)
        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
            types.forEachIndexed { index, type ->
                SegmentedButton(
                    selected = form.type == type,
                    onClick = { onFormChange(form.copy(type = type)) },
                    shape = SegmentedButtonDefaults.itemShape(index, types.size),
                ) {
                    SegmentedLabel(
                        stringResource(
                            type?.labelRes ?: R.string.feature_payees_ui_type_unknown
                        )
                    )
                }
            }
        }
        SecuroTextField(
            value = form.notes,
            onValueChange = { onFormChange(form.copy(notes = it)) },
            label = { Text(stringResource(R.string.feature_payees_ui_notes)) },
            minLines = 2,
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
            modifier = Modifier.fillMaxWidth(),
        )
        if (LocalWorkspaceAccess.current.canWrite) {
            SaveButton(
                text = stringResource(R.string.feature_payees_ui_save),
                missing = listOfNotNull(
                    stringResource(R.string.feature_payees_ui_name).takeIf { uiState.form.name.isBlank() },
                ),
                onSave = onSave,
                enabled = !uiState.isLoading && !uiState.isSaving,
                modifier = Modifier.padding(top = dims.spacing.s),
            )
            if (!uiState.isNew) {
                OutlinedButton(
                    onClick = onDelete,
                    enabled = !uiState.isSaving,
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                    modifier = Modifier.fillMaxWidth(),
                ) { Text(stringResource(R.string.feature_payees_ui_delete)) }
            }
        } else {
            ReadOnlyNotice()
        }
    }
}

@Composable
private fun Field(
    value: String,
    onChange: (String) -> Unit,
    label: Int,
    modifier: Modifier = Modifier,
    isError: Boolean = false,
    error: Int? = null,
    keyboardType: KeyboardType = KeyboardType.Text,
    capitalization: KeyboardCapitalization = KeyboardCapitalization.None,
) {
    SecuroTextField(
        value = value,
        onValueChange = onChange,
        label = { Text(stringResource(label)) },
        isError = isError,
        supportingText = if (isError && error != null) ({ Text(stringResource(error)) }) else null,
        singleLine = true,
        keyboardOptions = KeyboardOptions(
            keyboardType = keyboardType,
            capitalization = capitalization,
            imeAction = ImeAction.Next
        ),
        modifier = modifier.fillMaxWidth(),
    )
}
