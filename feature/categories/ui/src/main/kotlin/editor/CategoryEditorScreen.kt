package com.usesecuro.feature.categories.ui.editor

import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.Spacer
import com.usesecuro.core.ui.form.FormSectionTitle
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
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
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
import com.usesecuro.core.ui.category.CategoryAvatar
import com.usesecuro.core.ui.category.CategoryIconField
import com.usesecuro.core.ui.form.SheetOption
import com.usesecuro.core.ui.form.SheetSelectField
import com.usesecuro.core.ui.form.rememberAutoFocus
import com.usesecuro.feature.categories.ui.ColorSwatches
import com.usesecuro.feature.categories.repositoryapi.isFeeCategory
import com.usesecuro.feature.categories.ui.R
import com.usesecuro.feature.categories.ui.messageRes

@Composable
internal fun CategoryEditorRoute(
    categoryId: String?,
    groupId: String?,
    onDone: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: CategoryEditorViewModel = hiltViewModel<CategoryEditorViewModel, CategoryEditorViewModel.Factory>(
        key = categoryId ?: "new-${groupId.orEmpty()}",
        creationCallback = { factory -> factory.create(categoryId, groupId) },
    ),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val currentOnDone by rememberUpdatedState(onDone)
    LaunchedEffect(uiState.isDone) {
        if (uiState.isDone) currentOnDone()
    }
    CategoryEditorScreen(
        uiState = uiState,
        onFormChange = viewModel::onFormChange,
        onSave = viewModel::save,
        onConfirmRules = viewModel::confirmRules,
        deleteActions = DeleteActions(
            viewModel::requestDelete,
            viewModel::selectMoveTarget,
            viewModel::confirmDelete,
            viewModel::dismissDelete
        ),
        onBack = onBack,
        modifier = modifier,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun CategoryEditorScreen(
    uiState: CategoryEditorUiState,
    onFormChange: (CategoryForm) -> Unit,
    onSave: () -> Unit,
    onConfirmRules: (Boolean?) -> Unit,
    deleteActions: DeleteActions,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    // Back with something typed asks first, instead of losing it.
    val discard = rememberDiscardChangesState()
    val hasChanges = uiState.hasChanges && !uiState.isDone
    DiscardChangesGuard(discard, hasChanges, onDiscard = onBack)
    Scaffold(
        modifier = modifier,
        topBar = {
            SecuroTopAppBar(
                title = stringResource(if (uiState.isNew) R.string.feature_categories_ui_new_title else R.string.feature_categories_ui_edit_title),
                onBack = { discard.leave(hasChanges, onBack) },
            )
        },
    ) { padding ->
        if (uiState.isLoading) {
            ShimmerForm(Modifier.fillMaxSize().padding(padding))
        } else {
            Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.TopCenter) {
                EditorContent(uiState, onFormChange, onSave, onDelete = deleteActions.onRequest)
            }
        }
    }
    uiState.deleteCheck?.let { check ->
        CategoryDeleteDialog(
            name = uiState.category?.name ?: uiState.form.name,
            check = check,
            onSelectTarget = deleteActions.onSelectTarget,
            onConfirm = deleteActions.onConfirm,
            onDismiss = deleteActions.onDismiss,
        )
    }
    uiState.rulesToConfirm?.let { rules ->
        SecuroAlertDialog(
            title = stringResource(R.string.feature_categories_ui_rules_title),
            confirmText = stringResource(R.string.feature_categories_ui_rules_deactivate),
            onConfirm = { onConfirmRules(true) },
            onDismiss = { onConfirmRules(null) },
            text = stringResource(
                R.string.feature_categories_ui_rules_body,
                rules.joinToString("\n• ", prefix = "• ")
            ),
            dismissText = stringResource(R.string.feature_categories_ui_rules_keep),
            onDismissClick = { onConfirmRules(false) },
        )
    }
}

@Composable
private fun EditorContent(
    uiState: CategoryEditorUiState,
    onFormChange: (CategoryForm) -> Unit,
    onSave: () -> Unit,
    onDelete: () -> Unit
) {
    val dims = MaterialTheme.dims
    val form = uiState.form
    val isSystem = uiState.category?.isSystem == true
    Column(
        modifier = Modifier
            .widthIn(max = dims.layout.formMaxWidth)
            .fillMaxSize()
            .imePadding()
            .verticalScroll(rememberScrollState())
            .padding(dims.spacing.l),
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
        // The icon and its color show once, in the Icon row below.
        val autoFocus = rememberAutoFocus()
        SecuroTextField(
            value = form.name,
            onValueChange = { onFormChange(form.copy(name = it)) },
            label = { Text(stringResource(R.string.feature_categories_ui_name)) },
            isError = uiState.nameMissing || uiState.nameTaken,
            supportingText = when {
                uiState.nameMissing -> {
                    { Text(stringResource(R.string.feature_categories_ui_error_name)) }
                }

                uiState.nameTaken -> {
                    { Text(stringResource(R.string.feature_categories_ui_error_name_taken)) }
                }

                else -> null
            },
            singleLine = true,
            // The form's only text field: Done closes the keyboard.
            keyboardOptions = KeyboardOptions(
                capitalization = KeyboardCapitalization.Sentences,
                imeAction = ImeAction.Done
            ),
            modifier = Modifier.focusRequester(autoFocus).fillMaxWidth(),
        )
        SheetSelectField(
            label = stringResource(R.string.feature_categories_ui_group),
            selectedId = form.groupId ?: NO_GROUP,
            options = listOf(
                SheetOption(
                    NO_GROUP,
                    stringResource(R.string.feature_categories_ui_no_group)
                )
            ) +
                    uiState.groups.map { group ->
                        SheetOption(
                            group.id,
                            group.name
                        ) { CategoryAvatar(group.icon, group.color, size = dims.avatar.small) }
                    },
            onSelect = { onFormChange(form.copy(groupId = it.takeIf { id -> id != NO_GROUP })) },
            modifier = Modifier.fillMaxWidth(),
        )
        // A little room between groups instead of a line (fewer dividers in forms).
        Spacer(Modifier.height(MaterialTheme.dims.spacing.xs))
        CategoryIconField(
            icon = form.icon,
            color = form.color,
            onSelect = { onFormChange(form.copy(icon = it)) },
            modifier = Modifier.fillMaxWidth()
        )
        FormSectionTitle(stringResource(R.string.feature_categories_ui_color))
        ColorSwatches(selected = form.color, onSelect = { onFormChange(form.copy(color = it)) })
        // A little room between groups instead of a line (fewer dividers in forms).
        Spacer(Modifier.height(MaterialTheme.dims.spacing.xs))
        SwitchRow(
            R.string.feature_categories_ui_transfer,
            R.string.feature_categories_ui_transfer_body,
            form.treatAsTransfer
        ) { onFormChange(form.copy(treatAsTransfer = it)) }
        SwitchRow(
            R.string.feature_categories_ui_ignored,
            R.string.feature_categories_ui_ignored_body,
            form.isIgnored
        ) { onFormChange(form.copy(isIgnored = it)) }
        if (!uiState.isNew) {
            SwitchRow(
                R.string.feature_categories_ui_hidden,
                R.string.feature_categories_ui_hidden_body,
                form.isHidden
            ) { onFormChange(form.copy(isHidden = it)) }
        }
        if (isSystem) {
            Text(
                stringResource(R.string.feature_categories_ui_system_note),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        if (LocalWorkspaceAccess.current.canWrite) {
            Button(
                onClick = onSave,
                // Always tappable: a tap without a name says so (a disabled button gave no reason).
                enabled = !uiState.isLoading && !uiState.isSaving,
                modifier = Modifier.fillMaxWidth().padding(top = dims.spacing.s)
            ) {
                Text(stringResource(R.string.feature_categories_ui_save))
            }
            // Any category can go, Securo's own too (0.16.3), except the one the app files fees under.
            if (!uiState.isNew && !(uiState.category?.isFeeCategory == true && uiState.lockFeeCategory)) {
                OutlinedButton(
                    onClick = onDelete,
                    enabled = !uiState.isSaving,
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                    modifier = Modifier.fillMaxWidth(),
                ) { Text(stringResource(R.string.feature_categories_ui_delete)) }
            }
        } else {
            ReadOnlyNotice()
        }
    }
}

@Composable
private fun SwitchRow(title: Int, body: Int, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth()
            .toggleable(value = checked, role = Role.Switch, onValueChange = onChange),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(stringResource(title), style = MaterialTheme.typography.bodyLarge)
            Text(
                stringResource(body),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        SecuroSwitch(
            modifier = Modifier.padding(start = MaterialTheme.dims.spacing.m),
            checked = checked,
            onCheckedChange = null
        )
    }
}

/** The delete flow's callbacks: ask what uses it, pick where that moves, confirm or cancel. */
@Immutable
internal data class DeleteActions(
    val onRequest: () -> Unit,
    val onSelectTarget: (String) -> Unit,
    val onConfirm: () -> Unit,
    val onDismiss: () -> Unit,
) {
    companion object {
        val None = DeleteActions({}, {}, {}, {})
    }
}

private const val NO_GROUP = "none"
