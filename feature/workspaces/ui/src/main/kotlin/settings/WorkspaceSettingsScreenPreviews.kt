package com.usesecuro.feature.workspaces.ui.settings

import com.usesecuro.core.designsystem.theme.LargeTextPreview
import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.PreviewLightDark
import com.usesecuro.core.designsystem.theme.SecuroTheme
import com.usesecuro.feature.workspaces.repositoryapi.WorkspaceMember
import com.usesecuro.feature.workspaces.repositoryapi.WorkspaceRole
import com.usesecuro.feature.workspaces.repositoryapi.WorkspaceStats
import com.usesecuro.feature.workspaces.ui.previewWorkspace

@PreviewLightDark
@LargeTextPreview
@Composable
private fun WorkspaceSettingsScreenPreview() {
    val workspace = previewWorkspace("w1", "Personal", WorkspaceRole.OWNER, "#991B1B")
    SecuroTheme {
        WorkspaceSettingsScreen(
            uiState = WorkspaceSettingsUiState(
                workspace = workspace,
                stats = WorkspaceStats(members = 2, accounts = 4, transactions = 338),
                members = listOf(
                    WorkspaceMember(
                        "u1",
                        "demo@securo.app",
                        null,
                        WorkspaceRole.OWNER,
                        isMe = true
                    ),
                    WorkspaceMember(
                        "u2",
                        "alex@example.com",
                        "Alex Doe",
                        WorkspaceRole.EDITOR,
                        isMe = false
                    ),
                ),
                form = workspace.details(),
                isLoading = false,
            ),
            actions = WorkspaceSettingsActions(),
            onBack = {},
        )
    }
}

@PreviewLightDark
@Composable
private fun WorkspaceSettingsReadOnlyPreview() {
    val workspace = previewWorkspace("w2", "Family", WorkspaceRole.VIEWER)
    SecuroTheme {
        WorkspaceSettingsScreen(
            uiState = WorkspaceSettingsUiState(
                workspace = workspace,
                form = workspace.details(),
                isLoading = false
            ),
            actions = WorkspaceSettingsActions(),
            onBack = {},
        )
    }
}
