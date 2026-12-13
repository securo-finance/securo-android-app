package com.usesecuro.feature.notifications.ui.settings

import com.usesecuro.core.ui.state.centeredState
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.semantics.Role
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.usesecuro.core.designsystem.component.SecuroSwitch
import com.usesecuro.core.designsystem.component.ShimmerList
import com.usesecuro.core.designsystem.theme.contentWidth
import com.usesecuro.core.designsystem.theme.dims
import com.usesecuro.core.ui.state.EmptyState
import com.usesecuro.core.ui.state.ErrorState
import com.usesecuro.core.ui.topbar.SecuroTopAppBar
import com.usesecuro.feature.notifications.repositoryapi.NotificationKind
import com.usesecuro.feature.notifications.repositoryapi.NotificationPreference
import com.usesecuro.feature.notifications.ui.R
import com.usesecuro.feature.notifications.ui.messageRes

@Composable
internal fun NotificationSettingsRoute(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: NotificationSettingsViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    NotificationSettingsScreen(
        uiState = uiState,
        onToggle = viewModel::setEnabled,
        onRetry = viewModel::load,
        onDismissError = viewModel::dismissError,
        onBack = onBack,
        modifier = modifier,
    )
}

/** Which kinds of notification show, in the active workspace (Securo keeps checking the others). */
@Composable
internal fun NotificationSettingsScreen(
    uiState: NotificationSettingsUiState,
    onToggle: (NotificationKind, Boolean) -> Unit,
    onRetry: () -> Unit,
    onDismissError: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val dims = MaterialTheme.dims
    val snackbarHostState = remember { SnackbarHostState() }
    val errorText = (uiState as? NotificationSettingsUiState.Loaded)?.error?.let { stringResource(it.messageRes) }
    LaunchedEffect(errorText) {
        if (errorText != null) {
            snackbarHostState.showSnackbar(errorText)
            onDismissError()
        }
    }
    Scaffold(
        modifier = modifier,
        topBar = { SecuroTopAppBar(title = stringResource(R.string.feature_notifications_ui_settings_title), onBack = onBack) },
        snackbarHost = { SecuroSnackbarHost(snackbarHostState) },
    ) { padding ->
        val content = Modifier.padding(padding).fillMaxSize()
        val message = Modifier.padding(padding).centeredState().contentWidth().padding(dims.spacing.xl)
        when (uiState) {
            NotificationSettingsUiState.Loading -> ShimmerList(content)
            NotificationSettingsUiState.Unsupported ->
                EmptyState(message = stringResource(R.string.feature_notifications_ui_settings_unsupported), modifier = message)
            is NotificationSettingsUiState.Failed ->
                ErrorState(message = stringResource(uiState.error.messageRes), onRetry = onRetry, modifier = message)
            is NotificationSettingsUiState.Loaded -> LazyColumn(content, horizontalAlignment = Alignment.CenterHorizontally) {
                item {
                    Text(
                        stringResource(R.string.feature_notifications_ui_settings_intro),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.contentWidth().padding(horizontal = dims.spacing.l, vertical = dims.spacing.m),
                    )
                }
                items(count = uiState.preferences.size, key = { uiState.preferences[it].kind.wireName }) { index ->
                    val preference = uiState.preferences[index]
                    PreferenceRow(preference, onToggle = { onToggle(preference.kind, it) })
                }
            }
        }
    }
}

@Composable
private fun PreferenceRow(
    preference: NotificationPreference,
    onToggle: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val dims = MaterialTheme.dims
    Row(
        modifier
            .contentWidth()
            // toggleable (not clickable) so screen readers also announce "on" / "off".
            .toggleable(value = preference.enabled, role = Role.Switch, onValueChange = onToggle)
            .padding(horizontal = dims.spacing.l, vertical = dims.spacing.m),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f).padding(end = dims.spacing.l)) {
            Text(stringResource(preference.kind.labelRes), style = MaterialTheme.typography.bodyLarge)
        }
        // The row handles the tap; the switch only shows the state.
        SecuroSwitch(checked = preference.enabled, onCheckedChange = null)
    }
}

private val NotificationKind.labelRes: Int
    get() = when (this) {
        NotificationKind.CONNECTION_ERROR -> R.string.feature_notifications_ui_kind_connection
        NotificationKind.RECURRING_FAILED -> R.string.feature_notifications_ui_kind_recurring
        NotificationKind.BUDGET_THRESHOLD -> R.string.feature_notifications_ui_kind_budget
        NotificationKind.FLAG_OVERDUE -> R.string.feature_notifications_ui_kind_flag
        NotificationKind.RECONCILIATION_PENDING -> R.string.feature_notifications_ui_kind_match
        NotificationKind.INVOICE_OVERDUE -> R.string.feature_notifications_ui_kind_invoice
        NotificationKind.GROUP_EXPENSE -> R.string.feature_notifications_ui_kind_group_expense
        NotificationKind.GROUP_SETTLEMENT -> R.string.feature_notifications_ui_kind_group_payment
        NotificationKind.BACKUP_FAILED -> R.string.feature_notifications_ui_kind_backup
    }
