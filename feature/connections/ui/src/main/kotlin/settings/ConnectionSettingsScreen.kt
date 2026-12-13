package com.usesecuro.feature.connections.ui.settings

import com.usesecuro.core.ui.state.centeredState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import com.usesecuro.core.ui.form.rememberDiscardChangesState
import com.usesecuro.core.ui.form.DiscardChangesGuard
import com.usesecuro.core.designsystem.theme.contentWidth
import com.usesecuro.core.ui.form.SecuroTextField
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import com.usesecuro.core.designsystem.component.SecuroSwitch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.usesecuro.core.designsystem.component.LoadingDialog
import com.usesecuro.core.designsystem.component.ShimmerForm
import com.usesecuro.core.designsystem.theme.dims
import com.usesecuro.core.ui.form.DropdownField
import com.usesecuro.core.ui.form.DropdownOption
import com.usesecuro.core.ui.form.rememberAutoFocus
import com.usesecuro.core.ui.state.ErrorState
import com.usesecuro.core.ui.topbar.SecuroTopAppBar
import com.usesecuro.core.ui.workspace.LocalWorkspaceAccess
import com.usesecuro.core.ui.workspace.ReadOnlyNotice
import com.usesecuro.feature.connections.repositoryapi.ConnectionSettings
import com.usesecuro.feature.connections.repositoryapi.PayeeSource
import com.usesecuro.feature.connections.ui.R
import com.usesecuro.feature.connections.ui.connectionsErrorText

@Composable
internal fun ConnectionSettingsRoute(
    connectionId: String,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: ConnectionSettingsViewModel = hiltViewModel<ConnectionSettingsViewModel, ConnectionSettingsViewModel.Factory>(
        key = "connection-settings-$connectionId",
        creationCallback = { factory -> factory.create(connectionId) },
    ),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    // Back with something typed asks first, instead of losing it.
    var edited by rememberSaveable { mutableStateOf(false) }
    val discard = rememberDiscardChangesState()
    DiscardChangesGuard(discard, edited, onDiscard = onBack)
    LaunchedEffect(uiState.done) {
        if (uiState.done) onBack()
    }
    ConnectionSettingsScreen(
        uiState = uiState,
        actions = ConnectionSettingsActions(
            onRetry = viewModel::load,
            onNameChange = { edited = true; viewModel.setName(it) },
            onPayeeSourceChange = { edited = true; viewModel.setPayeeSource(it) },
            onImportPendingChange = { edited = true; viewModel.setImportPending(it) },
            onSyncAssetsChange = { edited = true; viewModel.setSyncAssets(it) },
            onSave = {
                edited = false
                viewModel.save()
            },
        ),
        onBack = { discard.leave(edited, onBack) },
        modifier = modifier,
    )
}

/** What the settings form's controls do. */
internal data class ConnectionSettingsActions(
    val onRetry: () -> Unit = {},
    val onNameChange: (String) -> Unit = {},
    val onPayeeSourceChange: (PayeeSource) -> Unit = {},
    val onImportPendingChange: (Boolean) -> Unit = {},
    val onSyncAssetsChange: (Boolean) -> Unit = {},
    val onSave: () -> Unit = {},
)

@Composable
internal fun ConnectionSettingsScreen(
    uiState: ConnectionSettingsUiState,
    actions: ConnectionSettingsActions,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val dims = MaterialTheme.dims
    Scaffold(
        modifier = modifier,
        topBar = {
            SecuroTopAppBar(
                title = stringResource(R.string.feature_connections_ui_settings_title),
                onBack = onBack
            )
        },
    ) { padding ->
        val loadError = uiState.loadError
        // Nothing loaded to show: the message sits in the middle of the page.
        if (uiState.current == null && loadError != null) {
            ErrorState(
                message = connectionsErrorText(loadError, null),
                onRetry = actions.onRetry,
                modifier = Modifier.padding(padding).padding(dims.spacing.l).centeredState(),
            )
            return@Scaffold
        }
        Column(
            modifier = Modifier
                .padding(padding)
                .fillMaxSize()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .wrapContentWidth()
                .contentWidth()
                .padding(dims.spacing.l),
            verticalArrangement = Arrangement.spacedBy(dims.spacing.m),
        ) {
            val current = uiState.current
            when {
                current != null -> SettingsForm(current, uiState, actions)
                else -> ShimmerForm(fields = 4)
            }
        }
    }
    if (uiState.isSaving) LoadingDialog(text = stringResource(R.string.feature_connections_ui_settings_saving))
}

@Composable
private fun ColumnScope.SettingsForm(
    current: ConnectionSettings,
    uiState: ConnectionSettingsUiState,
    actions: ConnectionSettingsActions
) {
    val dims = MaterialTheme.dims
    val canWrite = LocalWorkspaceAccess.current.canWrite
    val form = uiState.form
    SecuroTextField(
        value = form.name,
        onValueChange = actions.onNameChange,
        label = { Text(stringResource(R.string.feature_connections_ui_settings_name)) },
        placeholder = { Text(current.institutionName) },
        supportingText = { Text(stringResource(R.string.feature_connections_ui_settings_name_hint)) },
        singleLine = true,
        enabled = canWrite,
        keyboardOptions = KeyboardOptions(
            capitalization = KeyboardCapitalization.Words,
            imeAction = ImeAction.Done
        ),
        modifier = Modifier.focusRequester(rememberAutoFocus(enabled = canWrite)).fillMaxWidth(),
    )
    val payeeOptions =
        PayeeSource.entries.map { DropdownOption(it.name, stringResource(it.labelRes)) }
    DropdownField(
        label = stringResource(R.string.feature_connections_ui_settings_payee),
        selectedId = form.payeeSource.name,
        options = payeeOptions,
        onSelect = { id -> actions.onPayeeSourceChange(PayeeSource.valueOf(id)) },
        enabled = canWrite,
        supportingText = { Text(stringResource(form.payeeSource.hintRes)) },
        modifier = Modifier.fillMaxWidth(),
    )
    SwitchRow(
        title = stringResource(R.string.feature_connections_ui_settings_pending),
        body = stringResource(R.string.feature_connections_ui_settings_pending_body),
        checked = form.importPending,
        enabled = canWrite,
        onChange = actions.onImportPendingChange,
    )
    if (current.supportsAssetSync) {
        SwitchRow(
            title = stringResource(R.string.feature_connections_ui_settings_holdings),
            body = stringResource(R.string.feature_connections_ui_settings_holdings_body),
            checked = form.syncAssets,
            enabled = canWrite,
            onChange = actions.onSyncAssetsChange,
        )
    }
    Text(
        stringResource(R.string.feature_connections_ui_settings_next_sync),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    uiState.failure?.let { failure ->
        Text(
            connectionsErrorText(failure, uiState.failureDetail),
            color = MaterialTheme.colorScheme.error,
            style = MaterialTheme.typography.bodyMedium
        )
    }
    if (canWrite) {
        Button(
            onClick = actions.onSave,
            enabled = uiState.canSave,
            modifier = Modifier.fillMaxWidth().padding(top = dims.spacing.s)
        ) {
            Text(stringResource(R.string.feature_connections_ui_settings_save))
        }
    } else {
        ReadOnlyNotice()
    }
}

@Composable
private fun SwitchRow(
    title: String,
    body: String,
    checked: Boolean,
    enabled: Boolean,
    onChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth().toggleable(
            value = checked,
            enabled = enabled,
            role = Role.Switch,
            onValueChange = onChange
        ),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(MaterialTheme.dims.spacing.m),
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Text(
                body,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        SecuroSwitch(
            modifier = Modifier.padding(start = MaterialTheme.dims.spacing.m),
            checked = checked,
            onCheckedChange = null,
            enabled = enabled
        )
    }
}

private val PayeeSource.labelRes: Int
    get() = when (this) {
        PayeeSource.AUTO -> R.string.feature_connections_ui_payee_auto
        PayeeSource.MERCHANT -> R.string.feature_connections_ui_payee_merchant
        PayeeSource.PAYMENT_DATA -> R.string.feature_connections_ui_payee_payment_data
        PayeeSource.DESCRIPTION -> R.string.feature_connections_ui_payee_description
        PayeeSource.NONE -> R.string.feature_connections_ui_payee_none
    }

private val PayeeSource.hintRes: Int
    get() = when (this) {
        PayeeSource.AUTO -> R.string.feature_connections_ui_payee_auto_hint
        PayeeSource.MERCHANT -> R.string.feature_connections_ui_payee_merchant_hint
        PayeeSource.PAYMENT_DATA -> R.string.feature_connections_ui_payee_payment_data_hint
        PayeeSource.DESCRIPTION -> R.string.feature_connections_ui_payee_description_hint
        PayeeSource.NONE -> R.string.feature_connections_ui_payee_none_hint
    }
