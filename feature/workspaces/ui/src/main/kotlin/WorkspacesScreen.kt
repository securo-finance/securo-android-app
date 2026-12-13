package com.usesecuro.feature.workspaces.ui

import com.usesecuro.core.ui.state.centeredState
import com.usesecuro.core.designsystem.theme.contentWidth
import com.usesecuro.core.ui.form.SecuroTextField
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Settings
import com.usesecuro.core.designsystem.component.SecuroExtendedFab
import com.usesecuro.core.ui.chip.SecuroFilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import com.usesecuro.core.ui.snackbar.SecuroSnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.usesecuro.feature.workspaces.repositoryapi.WorkspaceKind
import com.usesecuro.core.designsystem.component.LoadingDialog
import com.usesecuro.core.designsystem.component.ShimmerList
import com.usesecuro.core.designsystem.theme.dims
import com.usesecuro.core.ui.badge.StatusBadge
import com.usesecuro.core.ui.dialog.SecuroAlertDialog
import com.usesecuro.core.ui.form.rememberAutoFocus
import com.usesecuro.core.ui.state.ErrorState
import com.usesecuro.core.ui.topbar.SecuroTopAppBar
import com.usesecuro.feature.workspaces.repositoryapi.Workspace

@Composable
internal fun WorkspacesRoute(
    onOpenSettings: (String) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: WorkspacesViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    // Back from a workspace's settings: it may have been renamed or archived.
    LifecycleResumeEffect(Unit) {
        viewModel.refresh()
        onPauseOrDispose {}
    }
    WorkspacesScreen(
        uiState = uiState,
        onSwitch = viewModel::switchTo,
        onCreate = viewModel::create,
        onOpenSettings = onOpenSettings,
        onRetry = viewModel::refresh,
        onDismissMessage = viewModel::dismissMessage,
        onBack = onBack,
        modifier = modifier,
    )
}

@Composable
internal fun WorkspacesScreen(
    uiState: WorkspacesUiState,
    onSwitch: (String) -> Unit,
    onCreate: (String, WorkspaceKind) -> Unit,
    onOpenSettings: (String) -> Unit,
    onRetry: () -> Unit,
    onDismissMessage: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val dims = MaterialTheme.dims
    val snackbar = remember { SnackbarHostState() }
    var creating by rememberSaveable { mutableStateOf(false) }
    val message = uiState.message?.let { stringResource(it.messageRes) }
        ?: uiState.switchedTo?.let { stringResource(R.string.feature_workspaces_ui_switched, it) }
    LaunchedEffect(message) {
        if (message != null) {
            snackbar.showSnackbar(message)
            onDismissMessage()
        }
    }
    Scaffold(
        modifier = modifier,
        topBar = {
            SecuroTopAppBar(
                title = stringResource(R.string.feature_workspaces_ui_title),
                onBack = onBack
            )
        },
        snackbarHost = { SecuroSnackbarHost(snackbar) },
        floatingActionButton = {
            if (!uiState.isLoading && uiState.loadError == null) {
                SecuroExtendedFab(
                    onClick = { creating = true },
                    text = stringResource(R.string.feature_workspaces_ui_add),
                )
            }
        },
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.TopCenter) {
            when {
                uiState.isLoading -> ShimmerList(rows = 3)
                uiState.loadError != null -> ErrorState(
                    message = stringResource(uiState.loadError.messageRes),
                    onRetry = onRetry,
                    modifier = Modifier.padding(dims.spacing.xl).centeredState(),
                )

                else -> LazyColumn(
                    Modifier.fillMaxSize(),
                    // The last workspace clears the "Add workspace" button.
                    contentPadding = PaddingValues(bottom = dims.layout.fabClearance),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    // Securo's order (the default workspace first); the one in use is only highlighted.
                    items(uiState.workspaces, key = { it.id }) { workspace ->
                        WorkspaceRow(
                            workspace = workspace,
                            active = workspace.id == uiState.activeId,
                            onClick = { onSwitch(workspace.id) },
                            onOpenSettings = { onOpenSettings(workspace.id) },
                        )
                    }
                    item {
                        Text(
                            text = stringResource(R.string.feature_workspaces_ui_switch_note),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.contentWidth().padding(dims.spacing.l),
                        )
                    }
                }
            }
        }
    }
    if (uiState.isSwitching) LoadingDialog(text = stringResource(R.string.feature_workspaces_ui_switching))
    if (creating) {
        NewWorkspaceDialog(
            onCreate = { name, kind ->
                creating = false
                onCreate(name, kind)
            },
            onDismiss = { creating = false },
        )
    }
}

@Composable
private fun WorkspaceRow(
    workspace: Workspace,
    active: Boolean,
    onClick: () -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier
) {
    val dims = MaterialTheme.dims
    val background = if (active) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent
    Row(
        modifier = modifier
            .contentWidth()
            .padding(horizontal = dims.spacing.s, vertical = dims.spacing.xs)
            .clip(MaterialTheme.shapes.large)
            .background(background)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(start = dims.spacing.m, top = dims.spacing.s, bottom = dims.spacing.s),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(dims.spacing.m),
    ) {
        WorkspaceAvatar(workspace)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(dims.spacing.xs)) {
            Text(workspace.name, style = MaterialTheme.typography.titleMedium)
            Row(horizontalArrangement = Arrangement.spacedBy(dims.spacing.xs)) {
                if (active) StatusBadge(
                    text = stringResource(R.string.feature_workspaces_ui_current),
                    color = MaterialTheme.colorScheme.tertiary
                )
                workspace.role?.let {
                    StatusBadge(
                        text = it.label(),
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                // Securo 0.24: the operator suspended it; it reads, nothing changes.
                if (workspace.isSuspended) StatusBadge(
                    text = stringResource(R.string.feature_workspaces_ui_suspended),
                    color = MaterialTheme.colorScheme.error
                )
            }
        }
        IconButton(onClick = onOpenSettings) {
            Icon(
                Icons.Rounded.Settings,
                contentDescription = stringResource(R.string.feature_workspaces_ui_open_settings),
                // Quieter than the names, like every row action.
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** The web's "New workspace" dialog: a name and a kind (fixed once created), then Create. */
@Composable
internal fun NewWorkspaceDialog(
    onCreate: (String, WorkspaceKind) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    var name by rememberSaveable { mutableStateOf("") }
    var kind by rememberSaveable { mutableStateOf(WorkspaceKind.PERSONAL) }
    SecuroAlertDialog(
        title = stringResource(R.string.feature_workspaces_ui_new),
        confirmText = stringResource(R.string.feature_workspaces_ui_create),
        // Tappable; a tap with something missing says what (the shared dialog's "Still needed").
        missing = listOfNotNull(stringResource(R.string.feature_workspaces_ui_name).takeIf { name.isBlank() }),
        onConfirm = { onCreate(name, kind) },
        onDismiss = onDismiss,
        modifier = modifier,
    ) {
        // AlertDialog lays its text slot out in a Box: one column, or the children overlap.
        Column(verticalArrangement = Arrangement.spacedBy(MaterialTheme.dims.spacing.m)) {
            Text(stringResource(R.string.feature_workspaces_ui_new_body))
            SecuroTextField(
                value = name,
                onValueChange = { name = it },
                label = { Text(stringResource(R.string.feature_workspaces_ui_name)) },
                placeholder = { Text(stringResource(R.string.feature_workspaces_ui_name_hint)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().focusRequester(rememberAutoFocus()),
            )
            KindChoice(kind = kind, onKindChange = { kind = it })
        }
    }
}

/** Personal or Business, with what the choice means; it can't be changed later. */
@Composable
private fun KindChoice(
    kind: WorkspaceKind,
    onKindChange: (WorkspaceKind) -> Unit,
    modifier: Modifier = Modifier
) {
    val dims = MaterialTheme.dims
    Column(modifier, verticalArrangement = Arrangement.spacedBy(dims.spacing.xs)) {
        Row(horizontalArrangement = Arrangement.spacedBy(dims.spacing.s)) {
            WorkspaceKind.entries.forEach { option ->
                SecuroFilterChip(
                    selected = option == kind,
                    onClick = { onKindChange(option) },
                    label = stringResource(option.labelRes),
                )
            }
        }
        Text(
            text = stringResource(
                if (kind == WorkspaceKind.BUSINESS) R.string.feature_workspaces_ui_kind_business_hint else R.string.feature_workspaces_ui_kind_personal_hint,
            ),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

private val WorkspaceKind.labelRes: Int
    get() = when (this) {
        WorkspaceKind.PERSONAL -> R.string.feature_workspaces_ui_kind_personal
        WorkspaceKind.BUSINESS -> R.string.feature_workspaces_ui_kind_business
    }
