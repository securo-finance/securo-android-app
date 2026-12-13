package com.usesecuro.feature.workspaces.ui.settings

import com.usesecuro.core.ui.state.centeredState
import androidx.compose.material3.Text
import com.usesecuro.core.designsystem.theme.contentWidth
import com.usesecuro.feature.workspaces.repositoryapi.avatarIcon
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import com.usesecuro.core.ui.form.rememberDiscardChangesState
import com.usesecuro.core.ui.form.DiscardChangesGuard
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import com.usesecuro.core.ui.snackbar.SecuroSnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.usesecuro.core.designsystem.component.LoadingDialog
import com.usesecuro.core.designsystem.component.ShimmerCards
import com.usesecuro.core.designsystem.theme.dims
import com.usesecuro.core.ui.state.ErrorState
import com.usesecuro.core.ui.topbar.SecuroTopAppBar
import com.usesecuro.feature.workspaces.repositoryapi.WorkspaceDetails
import com.usesecuro.feature.workspaces.repositoryapi.WorkspaceRole
import com.usesecuro.feature.workspaces.ui.R
import com.usesecuro.feature.workspaces.ui.messageRes

@Composable
internal fun WorkspaceSettingsRoute(
    workspaceId: String,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    onOpenDocumentAi: () -> Unit = {},
    viewModel: WorkspaceSettingsViewModel = hiltViewModel<WorkspaceSettingsViewModel, WorkspaceSettingsViewModel.Factory>(
        key = workspaceId,
        creationCallback = { it.create(workspaceId) },
    ),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    // Back with something typed asks first, instead of losing it.
    var edited by rememberSaveable { mutableStateOf(false) }
    val discard = rememberDiscardChangesState()
    DiscardChangesGuard(discard, edited, onDiscard = onBack)
    val currentOnBack by rememberUpdatedState(onBack)
    LaunchedEffect(uiState.archived) { if (uiState.archived) currentOnBack() }
    WorkspaceSettingsScreen(
        uiState = uiState,
        actions = WorkspaceSettingsActions(
            onEdit = { edited = true; viewModel.edit(it) },
            onSave = {
                edited = false
                viewModel.save()
            },
            onInvite = viewModel::invite,
            onRevokeInvitation = viewModel::revokeInvitation,
            onDismissLink = viewModel::dismissLink,
            onChangeRole = viewModel::changeRole,
            onRemoveMember = viewModel::removeMember,
            onArchive = viewModel::archive,
            onRetry = viewModel::load,
            onDismissMessage = viewModel::dismissMessage,
            onOpenDocumentAi = onOpenDocumentAi,
        ),
        onBack = { discard.leave(edited, onBack) },
        modifier = modifier,
    )
}

internal data class WorkspaceSettingsActions(
    val onEdit: (WorkspaceDetails) -> Unit = {},
    val onSave: () -> Unit = {},
    val onInvite: (String, WorkspaceRole) -> Unit = { _, _ -> },
    val onRevokeInvitation: (String) -> Unit = {},
    val onDismissLink: () -> Unit = {},
    val onChangeRole: (String, WorkspaceRole) -> Unit = { _, _ -> },
    val onRemoveMember: (String) -> Unit = {},
    val onArchive: () -> Unit = {},
    val onRetry: () -> Unit = {},
    val onDismissMessage: () -> Unit = {},
    val onOpenDocumentAi: () -> Unit = {},
)

@Composable
internal fun WorkspaceSettingsScreen(
    uiState: WorkspaceSettingsUiState,
    actions: WorkspaceSettingsActions,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val dims = MaterialTheme.dims
    val snackbar = remember { SnackbarHostState() }
    val message = uiState.message?.let { stringResource(it.messageRes) }
        ?: uiState.invitationNotice?.let { notice ->
            when (notice) {
                is InvitationNotice.Sent -> stringResource(R.string.feature_workspaces_ui_invitation_sent, notice.email)
                InvitationNotice.Revoked -> stringResource(R.string.feature_workspaces_ui_invitation_revoked)
            }
        }
        ?: if (uiState.saved) stringResource(R.string.feature_workspaces_ui_saved) else null
    LaunchedEffect(message) {
        if (message != null) {
            snackbar.showSnackbar(message)
            actions.onDismissMessage()
        }
    }
    Scaffold(
        modifier = modifier,
        topBar = {
            SecuroTopAppBar(
                title = stringResource(R.string.feature_workspaces_ui_open_settings),
                onBack = onBack
            )
        },
        snackbarHost = { SecuroSnackbarHost(snackbar) },
    ) { padding ->
        val workspace = uiState.workspace
        Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.TopCenter) {
            when {
                uiState.isLoading -> ShimmerCards(Modifier.padding(dims.spacing.l))
                workspace == null && uiState.loadError != null -> ErrorState(
                    message = stringResource(uiState.loadError.messageRes),
                    onRetry = actions.onRetry,
                    modifier = Modifier.padding(dims.spacing.xl).centeredState(),
                )
                // Not loaded and no reason yet: nothing to show.
                workspace == null -> Unit
                else -> LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(dims.spacing.l),
                    verticalArrangement = Arrangement.spacedBy(dims.spacing.l),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    item { HeaderCard(workspace, uiState.stats) }
                    if (uiState.isSuspended) {
                        item(key = "suspended") {
                            Text(
                                stringResource(R.string.feature_workspaces_ui_suspended_notice),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.contentWidth(),
                            )
                        }
                    }
                    uiState.form?.let { form ->
                        item {
                            DetailsCard(
                                form,
                                defaultIcon = workspace.copy(icon = null).avatarIcon,
                                editable = uiState.canEdit,
                                explainReadOnly = !uiState.isSuspended,
                                canSave = uiState.hasChanges && !uiState.isWorking,
                                onEdit = actions.onEdit,
                                onSave = actions.onSave
                            )
                        }
                    }
                    item {
                        MembersHeader(
                            count = uiState.members.size,
                            canManage = uiState.canEdit,
                            onInvite = actions.onInvite,
                            invites = uiState.invites,
                        )
                    }
                    items(uiState.members, key = { it.userId }) { member ->
                        MemberRow(
                            member,
                            canManage = uiState.canManage,
                            onChangeRole = actions.onChangeRole,
                            onRemove = actions.onRemoveMember,
                            canChangeRoles = !uiState.isSuspended,
                        )
                    }
                    val invitations = uiState.invitations.orEmpty()
                    if (invitations.isNotEmpty()) {
                        item(key = "invitations") { InvitationsHeader() }
                        items(invitations, key = { "invitation-${it.id}" }) { invitation ->
                            InvitationRow(
                                invitation,
                                onRevoke = actions.onRevokeInvitation,
                                canRevoke = uiState.canEdit,
                            )
                        }
                    }
                    if (uiState.canEdit) item {
                        DocumentAiCard(onOpen = actions.onOpenDocumentAi)
                    }
                    if (uiState.canManage) item { DangerZone(onArchive = actions.onArchive) }
                }
            }
        }
    }
    uiState.linkToShare?.let { InvitationLinkDialog(it, onDismiss = actions.onDismissLink) }
    if (uiState.isWorking) LoadingDialog()
}
