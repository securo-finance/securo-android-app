package com.usesecuro.feature.groups.ui.editor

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
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import com.usesecuro.core.designsystem.component.SecuroSwitch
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.usesecuro.core.designsystem.component.ShimmerForm
import com.usesecuro.core.ui.currency.CurrencyPicker
import com.usesecuro.core.ui.form.DropdownField
import com.usesecuro.core.ui.form.DropdownOption
import com.usesecuro.core.ui.form.rememberAutoFocus
import com.usesecuro.feature.groups.repositoryapi.GroupKind
import com.usesecuro.feature.groups.ui.R
import com.usesecuro.feature.groups.ui.labelRes
import com.usesecuro.feature.groups.ui.messageRes

@Composable
internal fun GroupEditorRoute(
    groupId: String?,
    onDone: () -> Unit,
    onDeleted: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: GroupEditorViewModel = hiltViewModel<GroupEditorViewModel, GroupEditorViewModel.Factory>(
        key = groupId ?: "new",
        creationCallback = { it.create(groupId) }),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val currentOnDone by rememberUpdatedState(onDone)
    val currentOnDeleted by rememberUpdatedState(onDeleted)
    LaunchedEffect(uiState.isDone, uiState.isDeleted) {
        if (uiState.isDone) currentOnDone()
        if (uiState.isDeleted) currentOnDeleted()
    }
    GroupEditorScreen(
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
internal fun GroupEditorScreen(
    uiState: GroupEditorUiState,
    onFormChange: (GroupForm) -> Unit,
    onSave: () -> Unit,
    onDelete: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val dims = MaterialTheme.dims
    var confirmDelete by rememberSaveable { mutableStateOf(false) }
    // Back with something typed asks first, instead of losing it.
    val discard = rememberDiscardChangesState()
    val hasChanges = uiState.hasChanges && !uiState.isDone
    DiscardChangesGuard(discard, hasChanges, onDiscard = onBack)
    Scaffold(
        modifier = modifier,
        topBar = {
            SecuroTopAppBar(
                title = stringResource(if (uiState.isNew) R.string.feature_groups_ui_new_title else R.string.feature_groups_ui_edit_title),
                onBack = { discard.leave(hasChanges, onBack) },
            )
        },
    ) { padding ->
        if (uiState.isLoading) {
            ShimmerForm(Modifier.fillMaxSize().padding(padding))
        } else {
            val form = uiState.form
            Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.TopCenter) {
                Column(
                    Modifier.widthIn(max = dims.layout.formMaxWidth).fillMaxSize().imePadding()
                        .verticalScroll(rememberScrollState()).padding(dims.spacing.l),
                    verticalArrangement = Arrangement.spacedBy(dims.spacing.m),
                ) {
                    val error =
                        uiState.errorDetail ?: uiState.error?.let { stringResource(it.messageRes) }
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
                    val autoFocus = rememberAutoFocus()
                    SecuroTextField(
                        value = form.name,
                        onValueChange = { onFormChange(form.copy(name = it)) },
                        label = { Text(stringResource(R.string.feature_groups_ui_name)) },
                        isError = uiState.nameMissing,
                        supportingText = if (uiState.nameMissing) {
                            { Text(stringResource(R.string.feature_groups_ui_error_name)) }
                        } else {
                            null
                        },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(
                            capitalization = KeyboardCapitalization.Sentences,
                            imeAction = ImeAction.Done
                        ),
                        modifier = Modifier.focusRequester(autoFocus).fillMaxWidth(),
                    )
                    DropdownField(
                        label = stringResource(R.string.feature_groups_ui_kind),
                        selectedId = form.kind.name,
                        options = GroupKind.entries.map {
                            DropdownOption(
                                it.name,
                                stringResource(it.labelRes)
                            )
                        },
                        onSelect = { onFormChange(form.copy(kind = GroupKind.valueOf(it))) },
                        modifier = Modifier.fillMaxWidth(),
                    )
                    CurrencyPicker(
                        selectedCode = form.currency,
                        currencies = uiState.currencies,
                        onSelect = { onFormChange(form.copy(currency = it.code)) },
                        label = stringResource(R.string.feature_groups_ui_default_currency),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    SecuroTextField(
                        value = form.notes,
                        onValueChange = { onFormChange(form.copy(notes = it)) },
                        label = { Text(stringResource(R.string.feature_groups_ui_notes_optional)) },
                        minLines = 2,
                        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    if (!uiState.isNew) {
                        Row(
                            Modifier.fillMaxWidth().toggleable(
                                value = form.isArchived,
                                role = Role.Switch,
                                onValueChange = { onFormChange(form.copy(isArchived = it)) }),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(
                                    stringResource(R.string.feature_groups_ui_archive),
                                    style = MaterialTheme.typography.bodyLarge
                                )
                                Text(
                                    stringResource(R.string.feature_groups_ui_archive_body),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            SecuroSwitch(
                                modifier = Modifier.padding(start = MaterialTheme.dims.spacing.m),
                                checked = form.isArchived,
                                onCheckedChange = null
                            )
                        }
                    }
                    if (LocalWorkspaceAccess.current.canWrite) {
                        Button(
                            onClick = onSave,
                            enabled = uiState.canSave,
                            modifier = Modifier.fillMaxWidth().padding(top = dims.spacing.s)
                        ) { Text(stringResource(R.string.feature_groups_ui_save)) }
                        if (!uiState.isNew) {
                            OutlinedButton(
                                onClick = { confirmDelete = true },
                                enabled = !uiState.isSaving,
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                                modifier = Modifier.fillMaxWidth(),
                            ) { Text(stringResource(R.string.feature_groups_ui_delete)) }
                        }
                    } else {
                        ReadOnlyNotice()
                    }
                }
            }
        }
    }
    if (confirmDelete) {
        SecuroAlertDialog(
            title = stringResource(R.string.feature_groups_ui_delete_title),
            confirmText = stringResource(R.string.feature_groups_ui_delete),
            onConfirm = {
                confirmDelete = false
                onDelete()
            },
            onDismiss = { confirmDelete = false },
            text = stringResource(R.string.feature_groups_ui_delete_body, uiState.form.name),
            dismissText = stringResource(R.string.feature_groups_ui_cancel),
            destructive = true,
        )
    }
}
