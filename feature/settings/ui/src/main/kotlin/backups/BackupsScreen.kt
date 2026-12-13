package com.usesecuro.feature.settings.ui.backups

import com.usesecuro.core.ui.state.centeredState
import android.text.format.Formatter
import com.usesecuro.core.designsystem.theme.centeredScroll
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import com.usesecuro.core.ui.snackbar.SecuroSnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.KeyboardType
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.usesecuro.core.ui.form.DiscardChangesGuard
import com.usesecuro.core.ui.form.rememberDiscardChangesState
import com.usesecuro.core.designsystem.component.SecuroCard
import com.usesecuro.core.designsystem.component.SecuroSwitch
import com.usesecuro.core.designsystem.component.ShimmerLines
import com.usesecuro.core.designsystem.theme.dims
import com.usesecuro.core.ui.file.fileProblemText
import com.usesecuro.core.ui.form.DropdownField
import com.usesecuro.core.ui.form.DropdownOption
import com.usesecuro.core.ui.form.SecuroTextField
import com.usesecuro.core.ui.state.ErrorState
import com.usesecuro.core.ui.topbar.SecuroTopAppBar
import com.usesecuro.core.ui.workspace.LocalWorkspaceAccess
import com.usesecuro.feature.settings.repositoryapi.BackupContent
import com.usesecuro.feature.settings.repositoryapi.StoredBackup
import com.usesecuro.feature.settings.ui.R
import com.usesecuro.feature.settings.ui.messageRes
import java.text.NumberFormat
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

@Composable
internal fun BackupsRoute(
    onBack: () -> Unit,
    onRestore: (backupId: String?) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: BackupsViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    // Back from a restore: the list may have changed.
    LifecycleResumeEffect(Unit) {
        if (!viewModel.uiState.value.isLoading) viewModel.loadList()
        onPauseOrDispose {}
    }
    // Back with an unsaved schedule asks first, instead of losing it.
    val discard = rememberDiscardChangesState()
    DiscardChangesGuard(discard, uiState.formChanged, onDiscard = onBack)
    BackupsScreen(
        uiState = uiState,
        actions = BackupsActions(
            onRunContent = viewModel::selectRunContent,
            onRun = viewModel::run,
            onFormChange = viewModel::onFormChange,
            onSaveSchedule = viewModel::saveSchedule,
            onDownload = viewModel::download,
            onRestore = onRestore,
            onRetry = viewModel::load,
            onRetryList = viewModel::loadList,
            onDismissMessage = viewModel::dismissMessage,
        ),
        onBack = { discard.leave(uiState.formChanged, onBack) },
        modifier = modifier,
    )
}

internal data class BackupsActions(
    val onRunContent: (BackupContent) -> Unit = {},
    val onRun: () -> Unit = {},
    val onFormChange: (ScheduleForm) -> Unit = {},
    val onSaveSchedule: () -> Unit = {},
    val onDownload: (id: String, uri: String) -> Unit = { _, _ -> },
    /** A stored backup's id, or `null` for a zip picked on the phone. */
    val onRestore: (String?) -> Unit = {},
    val onRetry: () -> Unit = {},
    val onRetryList: () -> Unit = {},
    val onDismissMessage: () -> Unit = {},
)

/** Securo 0.21's Backups page: back up now, the schedule, and the backups the server keeps. */
@Composable
internal fun BackupsScreen(uiState: BackupsUiState, actions: BackupsActions, onBack: () -> Unit, modifier: Modifier = Modifier) {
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
        topBar = { SecuroTopAppBar(title = stringResource(R.string.feature_settings_ui_backups_title), onBack = onBack) },
        snackbarHost = { SecuroSnackbarHost(snackbar) },
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.TopCenter) {
            when {
                uiState.isLoading -> ShimmerLines(Modifier.padding(dims.spacing.l), lines = 4)
                uiState.loadError != null -> ErrorState(
                    message = stringResource(R.string.feature_settings_ui_backups_schedule_load_error),
                    onRetry = actions.onRetry,
                    modifier = Modifier.padding(dims.spacing.xl).centeredState(),
                )

                uiState.unsupported -> Note(stringResource(R.string.feature_settings_ui_backups_unsupported), Modifier.padding(dims.spacing.l))
                else -> Column(
                    Modifier.fillMaxSize().centeredScroll(rememberScrollState()).imePadding().padding(dims.spacing.l),
                    verticalArrangement = Arrangement.spacedBy(dims.spacing.m),
                ) {
                    Note(stringResource(R.string.feature_settings_ui_backups_subtitle))
                    Note(stringResource(R.string.feature_settings_ui_backups_secrets))
                    // Viewers can't run, schedule or restore backups.
                    if (LocalWorkspaceAccess.current.canWrite) RunCard(uiState, actions)
                    ScheduleCard(uiState, actions)
                    StoredBackups(uiState, actions)
                }
            }
        }
    }
}

@Composable
private fun RunCard(uiState: BackupsUiState, actions: BackupsActions) {
    val dims = MaterialTheme.dims
    SecuroCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(dims.spacing.l), verticalArrangement = Arrangement.spacedBy(dims.spacing.m)) {
            Text(stringResource(R.string.feature_settings_ui_backups_run_title), style = MaterialTheme.typography.titleMedium)
            ContentField(uiState.runContent, actions.onRunContent)
            Button(onClick = actions.onRun, enabled = !uiState.isRunning, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(if (uiState.isRunning) R.string.feature_settings_ui_backups_running else R.string.feature_settings_ui_backups_run))
            }
        }
    }
}

@Composable
private fun ScheduleCard(uiState: BackupsUiState, actions: BackupsActions) {
    val dims = MaterialTheme.dims
    val form = uiState.form
    // Only the owner changes it; others read it.
    val editable = uiState.isOwner && LocalWorkspaceAccess.current.canWrite
    SecuroCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(dims.spacing.l), verticalArrangement = Arrangement.spacedBy(dims.spacing.m)) {
            Text(stringResource(R.string.feature_settings_ui_backups_schedule_title), style = MaterialTheme.typography.titleMedium)
            uiState.schedule?.lastFailureEpochMillis?.let {
                Text(
                    stringResource(R.string.feature_settings_ui_backups_last_failed, dateTime(it)),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.error,
                )
            }
            Row(
                Modifier.fillMaxWidth().toggleable(form.enabled, enabled = editable, role = Role.Switch) {
                    actions.onFormChange(form.copy(enabled = it))
                },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(stringResource(R.string.feature_settings_ui_backups_auto), Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
                SecuroSwitch(checked = form.enabled, onCheckedChange = null, enabled = editable)
            }
            DropdownField(
                label = stringResource(R.string.feature_settings_ui_backups_schedule),
                selectedId = if (form.weekly) WEEKLY else DAILY,
                options = listOf(
                    DropdownOption(DAILY, stringResource(R.string.feature_settings_ui_backups_daily)),
                    DropdownOption(WEEKLY, stringResource(R.string.feature_settings_ui_backups_weekly)),
                ),
                onSelect = { actions.onFormChange(form.copy(weekly = it == WEEKLY)) },
                enabled = editable,
                modifier = Modifier.fillMaxWidth(),
            )
            ContentField(form.content, { actions.onFormChange(form.copy(content = it)) }, enabled = editable)
            NumberField(R.string.feature_settings_ui_backups_keep_latest, form.keepLatest, editable) { actions.onFormChange(form.copy(keepLatest = it)) }
            NumberField(R.string.feature_settings_ui_backups_max_age, form.maxAgeDays, editable) { actions.onFormChange(form.copy(maxAgeDays = it)) }
            if (!uiState.formValid) {
                Text(stringResource(R.string.feature_settings_ui_backups_invalid_retention), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
            }
            uiState.schedule?.lastRunEpochMillis?.let { Note(stringResource(R.string.feature_settings_ui_backups_last_run, dateTime(it))) }
            uiState.schedule?.nextRunEpochMillis?.takeIf { form.enabled }?.let { Note(stringResource(R.string.feature_settings_ui_backups_next_run, dateTime(it))) }
            if (editable) {
                Button(
                    onClick = actions.onSaveSchedule,
                    enabled = uiState.formChanged && uiState.formValid && !uiState.isSaving,
                    modifier = Modifier.fillMaxWidth(),
                ) { Text(stringResource(R.string.feature_settings_ui_save)) }
            } else {
                Note(stringResource(R.string.feature_settings_ui_backups_owner_only))
            }
        }
    }
}

@Composable
private fun ColumnScope.StoredBackups(uiState: BackupsUiState, actions: BackupsActions) {
    val dims = MaterialTheme.dims
    val canWrite = LocalWorkspaceAccess.current.canWrite
    var downloading by rememberSaveable { mutableStateOf<String?>(null) }
    val save = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(ZIP)) { uri ->
        val id = downloading
        downloading = null
        if (uri != null && id != null) actions.onDownload(id, uri.toString())
    }
    Text(stringResource(R.string.feature_settings_ui_backups_stored_title), style = MaterialTheme.typography.titleMedium)
    Note(stringResource(R.string.feature_settings_ui_backups_stored_body))
    when {
        uiState.listError != null -> ErrorState(stringResource(R.string.feature_settings_ui_backups_list_error), onRetry = actions.onRetryList)
        uiState.backups.isEmpty() -> Note(stringResource(R.string.feature_settings_ui_backups_stored_empty))
    }
    uiState.backups.forEach { backup ->
        BackupRow(
            backup,
            canRestore = canWrite,
            onDownload = {
                downloading = backup.id
                save.launch(backup.fileName)
            },
            onRestore = { actions.onRestore(backup.id) },
        )
    }
    if (canWrite) {
        OutlinedButton(onClick = { actions.onRestore(null) }, modifier = Modifier.fillMaxWidth().padding(top = dims.spacing.s)) {
            Text(stringResource(R.string.feature_settings_ui_backups_upload_title))
        }
    }
}

/** When, which workspace and what it holds, how big; download it or restore it. */
@Composable
private fun BackupRow(backup: StoredBackup, canRestore: Boolean, onDownload: () -> Unit, onRestore: () -> Unit) {
    val dims = MaterialTheme.dims
    val context = LocalContext.current
    val locale = LocalLocale.current.platformLocale
    SecuroCard(Modifier.fillMaxWidth()) {
        Row(Modifier.padding(start = dims.spacing.l, top = dims.spacing.s, bottom = dims.spacing.s), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(dims.spacing.xxs)) {
                Text(dateTime(backup.createdAtEpochMillis), style = MaterialTheme.typography.bodyLarge)
                Note(listOfNotNull(backup.workspaceName, stringResource(backup.content.labelRes)).joinToString(" · "))
                val total = backup.counts.values.sum()
                Note(
                    stringResource(R.string.feature_settings_ui_backups_total, NumberFormat.getIntegerInstance(locale).format(total)) +
                        " · " + Formatter.formatShortFileSize(context, backup.sizeBytes),
                )
            }
            IconButton(onClick = onDownload) {
                Icon(Icons.Rounded.Download, contentDescription = stringResource(R.string.feature_settings_ui_backups_download))
            }
            if (canRestore) TextButton(onClick = onRestore) { Text(stringResource(R.string.feature_settings_ui_backups_restore)) }
        }
    }
}

@Composable
internal fun ContentField(content: BackupContent, onSelect: (BackupContent) -> Unit, enabled: Boolean = true) {
    DropdownField(
        label = stringResource(R.string.feature_settings_ui_backups_content),
        selectedId = content.wireName,
        options = BackupContent.entries.map { DropdownOption(it.wireName, stringResource(it.labelRes)) },
        onSelect = { id -> onSelect(BackupContent.entries.first { it.wireName == id }) },
        enabled = enabled,
        modifier = Modifier.fillMaxWidth(),
    )
}

@Composable
private fun NumberField(label: Int, value: String, enabled: Boolean, onChange: (String) -> Unit) {
    SecuroTextField(
        value = value,
        onValueChange = { text -> onChange(text.filter(Char::isDigit)) },
        label = { Text(stringResource(label)) },
        enabled = enabled,
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        modifier = Modifier.fillMaxWidth(),
    )
}

@Composable
internal fun Note(text: String, modifier: Modifier = Modifier) {
    Text(text, modifier, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
internal fun dateTime(epochMillis: Long): String {
    val locale = LocalLocale.current.platformLocale
    return DateTimeFormatter.ofLocalizedDateTime(FormatStyle.MEDIUM, FormatStyle.SHORT).withLocale(locale)
        .format(Instant.ofEpochMilli(epochMillis).atZone(ZoneId.systemDefault()))
}

internal val BackupContent.labelRes: Int
    get() = when (this) {
        BackupContent.BOTH -> R.string.feature_settings_ui_backups_content_both
        BackupContent.DATA -> R.string.feature_settings_ui_backups_content_data
        BackupContent.CONFIGURATION -> R.string.feature_settings_ui_backups_content_configuration
    }

@Composable
private fun messageText(message: BackupsMessage): String = when (message) {
    BackupsMessage.Created -> stringResource(R.string.feature_settings_ui_backups_run_done)
    BackupsMessage.ScheduleSaved -> stringResource(R.string.feature_settings_ui_backups_schedule_saved)
    BackupsMessage.Downloaded -> stringResource(R.string.feature_settings_ui_export_done)
    is BackupsMessage.Failed -> message.detail ?: stringResource(message.error.messageRes)
    is BackupsMessage.FileFailed -> fileProblemText(message.problem)
}

private const val DAILY = "daily"
private const val WEEKLY = "weekly"
internal const val ZIP = "application/zip"
