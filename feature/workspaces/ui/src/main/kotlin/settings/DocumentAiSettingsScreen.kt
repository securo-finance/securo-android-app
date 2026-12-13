package com.usesecuro.feature.workspaces.ui.settings

import com.usesecuro.core.ui.state.centeredState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import com.usesecuro.core.ui.snackbar.SecuroSnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.usesecuro.core.designsystem.component.LoadingDialog
import com.usesecuro.core.designsystem.component.ShimmerForm
import com.usesecuro.core.designsystem.theme.dims
import com.usesecuro.core.ui.form.DropdownField
import com.usesecuro.core.ui.form.DropdownOption
import com.usesecuro.core.ui.form.SecuroTextField
import com.usesecuro.core.ui.state.ErrorState
import com.usesecuro.core.designsystem.theme.contentWidth
import com.usesecuro.core.ui.topbar.SecuroTopAppBar
import com.usesecuro.feature.documentai.repositoryapi.DocumentAiSettings
import com.usesecuro.feature.workspaces.ui.R

@Composable
internal fun DocumentAiSettingsRoute(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: DocumentAiSettingsViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    DocumentAiSettingsScreen(
        uiState = uiState,
        actions = DocumentAiSettingsActions(
            onSelectConnection = viewModel::selectConnection,
            onModelChange = viewModel::setModel,
            onVisionChange = viewModel::setVision,
            onSave = viewModel::save,
            onTurnOff = viewModel::turnOff,
            onRetry = viewModel::load,
            onDismissMessage = viewModel::dismissMessage,
        ),
        onBack = onBack,
        modifier = modifier,
    )
}

internal data class DocumentAiSettingsActions(
    val onSelectConnection: (String) -> Unit = {},
    val onModelChange: (String) -> Unit = {},
    val onVisionChange: (String) -> Unit = {},
    val onSave: () -> Unit = {},
    val onTurnOff: () -> Unit = {},
    val onRetry: () -> Unit = {},
    val onDismissMessage: () -> Unit = {},
)

@Composable
internal fun DocumentAiSettingsScreen(
    uiState: DocumentAiSettingsUiState,
    actions: DocumentAiSettingsActions,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val dims = MaterialTheme.dims
    val snackbar = remember { SnackbarHostState() }
    val message = uiState.messageRes?.let { stringResource(it) }
    LaunchedEffect(message) {
        if (message != null) {
            snackbar.showSnackbar(message)
            actions.onDismissMessage()
        }
    }
    Scaffold(
        modifier = modifier,
        topBar = { SecuroTopAppBar(title = stringResource(R.string.feature_workspaces_ui_document_ai_title), onBack = onBack) },
        snackbarHost = { SecuroSnackbarHost(snackbar) },
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.TopCenter) {
            when {
                uiState.isLoading -> ShimmerForm(Modifier.padding(dims.spacing.l))
                uiState.loadError -> ErrorState(
                    message = stringResource(R.string.feature_workspaces_ui_document_ai_load_error),
                    onRetry = actions.onRetry,
                    modifier = Modifier.padding(dims.spacing.xl).centeredState(),
                )
                else -> DocumentAiForm(uiState, actions)
            }
        }
    }
    if (uiState.isWorking) LoadingDialog()
}

@Composable
private fun DocumentAiForm(uiState: DocumentAiSettingsUiState, actions: DocumentAiSettingsActions) {
    val dims = MaterialTheme.dims
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).wrapContentWidth().contentWidth().padding(dims.spacing.l),
        verticalArrangement = Arrangement.spacedBy(dims.spacing.m),
    ) {
        Text(
            stringResource(R.string.feature_workspaces_ui_document_ai_intro),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (uiState.connections.isEmpty()) {
            Text(
                stringResource(R.string.feature_workspaces_ui_document_ai_none),
                style = MaterialTheme.typography.bodyMedium,
            )
            return@Column
        }
        DropdownField(
            label = stringResource(R.string.feature_workspaces_ui_document_ai_connection),
            selectedId = uiState.connectionId,
            options = uiState.connections.map { DropdownOption(it.id, "${it.name} · ${it.kind}") },
            onSelect = actions.onSelectConnection,
            modifier = Modifier.fillMaxWidth(),
        )
        SecuroTextField(
            value = uiState.model,
            onValueChange = actions.onModelChange,
            label = { Text(stringResource(R.string.feature_workspaces_ui_document_ai_model)) },
            placeholder = uiState.selectedConnection?.defaultModel?.let { { Text(it) } },
            supportingText = { Text(stringResource(R.string.feature_workspaces_ui_document_ai_model_hint)) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        DropdownField(
            label = stringResource(R.string.feature_workspaces_ui_document_ai_vision),
            selectedId = uiState.vision,
            options = DocumentAiSettings.VisionModes.map { DropdownOption(it, stringResource(visionLabel(it))) },
            onSelect = actions.onVisionChange,
            modifier = Modifier.fillMaxWidth(),
        )
        Button(onClick = actions.onSave, enabled = uiState.canSave, modifier = Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.feature_workspaces_ui_document_ai_save))
        }
        if (uiState.isConfigured) {
            OutlinedButton(onClick = actions.onTurnOff, enabled = !uiState.isWorking, modifier = Modifier.fillMaxWidth()) {
                Text(
                    stringResource(R.string.feature_workspaces_ui_document_ai_turn_off),
                    color = MaterialTheme.colorScheme.error,
                )
            }
        }
    }
}

private fun visionLabel(mode: String): Int = when (mode) {
    "yes" -> R.string.feature_workspaces_ui_document_ai_vision_yes
    "no" -> R.string.feature_workspaces_ui_document_ai_vision_no
    else -> R.string.feature_workspaces_ui_document_ai_vision_auto
}
