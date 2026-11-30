package com.usesecuro.feature.settings.ui.backups

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.tooling.preview.PreviewLightDark
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.usesecuro.core.designsystem.component.SecuroCard
import com.usesecuro.core.designsystem.component.ShimmerLines
import com.usesecuro.core.designsystem.theme.SecuroTheme
import com.usesecuro.core.designsystem.theme.contentWidth
import com.usesecuro.core.designsystem.theme.dims
import com.usesecuro.core.ui.file.fileProblemText
import com.usesecuro.core.ui.form.DropdownField
import com.usesecuro.core.ui.form.DropdownOption
import com.usesecuro.core.ui.form.PasswordVisibilityButton
import com.usesecuro.core.ui.form.SecuroTextField
import com.usesecuro.core.ui.topbar.SecuroTopAppBar
import com.usesecuro.feature.settings.repositoryapi.BackupContent
import com.usesecuro.feature.settings.repositoryapi.BackupPreview
import com.usesecuro.feature.settings.repositoryapi.RestoreMode
import com.usesecuro.feature.settings.ui.R
import com.usesecuro.feature.settings.ui.messageRes
import java.text.NumberFormat

@Composable
internal fun RestoreRoute(
    backupId: String?,
    onDone: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: RestoreViewModel = hiltViewModel<RestoreViewModel, RestoreViewModel.Factory>(
        key = backupId ?: "upload",
        creationCallback = { factory -> factory.create(backupId) },
    ),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    RestoreScreen(
        uiState = uiState,
        actions = RestoreActions(
            onPickFile = viewModel::pickFile,
            onPasswordChange = viewModel::onPasswordChange,
            onRead = viewModel::read,
            onContent = viewModel::selectContent,
            onMode = viewModel::selectMode,
            onConfirmationChange = viewModel::onConfirmationChange,
            onRestore = viewModel::restore,
        ),
        onDone = onDone,
        modifier = modifier,
    )
}

internal data class RestoreActions(
    val onPickFile: (String) -> Unit = {},
    val onPasswordChange: (String) -> Unit = {},
    val onRead: () -> Unit = {},
    val onContent: (BackupContent) -> Unit = {},
    val onMode: (RestoreMode) -> Unit = {},
    val onConfirmationChange: (String) -> Unit = {},
    val onRestore: () -> Unit = {},
)

/** Restore a stored backup, or a zip from the phone: read it, choose what and where, then restore. */
@Composable
internal fun RestoreScreen(uiState: RestoreUiState, actions: RestoreActions, onDone: () -> Unit, modifier: Modifier = Modifier) {
    val dims = MaterialTheme.dims
    val snackbar = remember { SnackbarHostState() }
    val done = uiState.result?.let { stringResource(R.string.feature_settings_ui_backups_restore_done, it.workspaceName) }
    LaunchedEffect(done) {
        if (done != null) {
            snackbar.showSnackbar(done)
            onDone()
        }
    }
    Scaffold(
        modifier = modifier,
        topBar = {
            SecuroTopAppBar(
                title = stringResource(if (uiState.stored) R.string.feature_settings_ui_backups_restore_stored_title else R.string.feature_settings_ui_backups_upload_title),
                onBack = onDone,
            )
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.TopCenter) {
            Column(
                Modifier.contentWidth().verticalScroll(rememberScrollState()).imePadding().padding(dims.spacing.l),
                verticalArrangement = Arrangement.spacedBy(dims.spacing.m),
            ) {
                if (!uiState.stored) FileSection(uiState, actions)
                Problem(uiState)
                if (uiState.isReading) {
                    Note(stringResource(R.string.feature_settings_ui_backups_reading))
                    ShimmerLines(Modifier.fillMaxWidth())
                }
                uiState.preview?.takeIf { it.valid }?.let { preview ->
                    PreviewCard(preview)
                    RestoreChoices(uiState, actions)
                }
            }
        }
    }
}

@Composable
private fun ColumnScope.FileSection(uiState: RestoreUiState, actions: RestoreActions) {
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> uri?.let { actions.onPickFile(it.toString()) } }
    var visible by rememberSaveable { mutableStateOf(false) }
    Note(stringResource(R.string.feature_settings_ui_backups_upload_body))
    OutlinedButton(onClick = { pick.launch(arrayOf(ZIP, "application/octet-stream")) }, modifier = Modifier.fillMaxWidth()) {
        Text(uiState.file?.name ?: stringResource(R.string.feature_settings_ui_backups_choose_file))
    }
    // An encrypted backup opens with its password: Done reads it again.
    SecuroTextField(
        value = uiState.password,
        onValueChange = actions.onPasswordChange,
        label = { Text(stringResource(R.string.feature_settings_ui_export_password)) },
        singleLine = true,
        passwordVisible = visible,
        trailingIcon = { PasswordVisibilityButton(visible, onToggle = { visible = !visible }) },
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
        keyboardActions = KeyboardActions(onDone = { actions.onRead() }),
        enabled = uiState.file != null,
        modifier = Modifier.fillMaxWidth(),
    )
}

@Composable
private fun Problem(uiState: RestoreUiState) {
    val text = when {
        uiState.fileProblem != null -> fileProblemText(uiState.fileProblem)
        uiState.error != null -> uiState.errorDetail ?: stringResource(uiState.error.messageRes)
        uiState.preview?.valid == false -> stringResource(R.string.feature_settings_ui_backups_read_error)
        else -> return
    }
    Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error)
}

/** What the backup holds, before anything is restored. */
@Composable
private fun PreviewCard(preview: BackupPreview) {
    val dims = MaterialTheme.dims
    val locale = LocalLocale.current.platformLocale
    SecuroCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(dims.spacing.l), verticalArrangement = Arrangement.spacedBy(dims.spacing.xs)) {
            Text(preview.workspaceName ?: stringResource(R.string.feature_settings_ui_backups_title), style = MaterialTheme.typography.titleMedium)
            preview.exportedAtEpochMillis?.let { Note(dateTime(it)) }
            Note(stringResource(preview.content.labelRes))
            Note(stringResource(R.string.feature_settings_ui_backups_total, NumberFormat.getIntegerInstance(locale).format(preview.counts.values.sum())))
            preview.warnings.forEach { Note(it) }
        }
    }
}

@Composable
private fun ColumnScope.RestoreChoices(uiState: RestoreUiState, actions: RestoreActions) {
    ContentField(uiState.content, actions.onContent)
    DropdownField(
        label = stringResource(R.string.feature_settings_ui_backups_restore_target),
        selectedId = uiState.mode.wireName,
        // Over the current workspace: its owner only.
        options = RestoreMode.entries.filter { it == RestoreMode.NEW_WORKSPACE || uiState.isOwner }.map {
            DropdownOption(it.wireName, stringResource(if (it == RestoreMode.NEW_WORKSPACE) R.string.feature_settings_ui_backups_target_new else R.string.feature_settings_ui_backups_target_current))
        },
        onSelect = { id -> actions.onMode(RestoreMode.entries.first { it.wireName == id }) },
        modifier = Modifier.fillMaxWidth(),
    )
    if (uiState.mode == RestoreMode.CURRENT_WORKSPACE) {
        Text(
            stringResource(R.string.feature_settings_ui_backups_current_warning),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.error,
        )
        SecuroTextField(
            value = uiState.confirmation,
            onValueChange = actions.onConfirmationChange,
            label = { Text(stringResource(R.string.feature_settings_ui_backups_confirm_label)) },
            singleLine = true,
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters, autoCorrectEnabled = false),
            modifier = Modifier.fillMaxWidth(),
        )
    }
    Button(onClick = actions.onRestore, enabled = uiState.canRestore, modifier = Modifier.fillMaxWidth()) {
        Text(stringResource(if (uiState.isRestoring) R.string.feature_settings_ui_backups_restoring else R.string.feature_settings_ui_backups_restore))
    }
}

@PreviewLightDark
@Composable
private fun RestoreScreenPreview() {
    SecuroTheme {
        Surface {
            RestoreScreen(
                RestoreUiState(
                    stored = true,
                    preview = BackupPreview(true, 1_795_000_000_000, "Home", BackupContent.BOTH, mapOf("accounts" to 3, "transactions" to 240), emptyList()),
                    isOwner = true,
                    mode = RestoreMode.CURRENT_WORKSPACE,
                ),
                RestoreActions(),
                onDone = {},
            )
        }
    }
}
