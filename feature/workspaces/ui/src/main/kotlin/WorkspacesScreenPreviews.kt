package com.usesecuro.feature.workspaces.ui

import com.usesecuro.core.designsystem.theme.LargeTextPreview
import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.PreviewLightDark
import kotlinx.datetime.LocalDate
import com.usesecuro.core.designsystem.theme.SecuroTheme
import com.usesecuro.feature.workspaces.repositoryapi.Workspace
import com.usesecuro.feature.workspaces.repositoryapi.WorkspaceRole

internal fun previewWorkspace(
    id: String,
    name: String,
    role: WorkspaceRole,
    color: String? = null
) = Workspace(
    id = id,
    name = name,
    kind = "personal",
    role = role,
    defaultCurrency = "EUR",
    locale = "en",
    icon = null,
    color = color,
    createdOn = LocalDate(year = 2026, month = 8, day = 20),
    managedByMe = false,
)

@PreviewLightDark
@LargeTextPreview
@Composable
private fun WorkspacesScreenPreview() {
    SecuroTheme {
        WorkspacesScreen(
            uiState = WorkspacesUiState(
                workspaces = listOf(
                    previewWorkspace(
                        "w1",
                        "Personal",
                        WorkspaceRole.OWNER,
                        "#991B1B"
                    ), previewWorkspace("w2", "Family", WorkspaceRole.EDITOR)
                ),
                activeId = "w1",
                isLoading = false,
            ),
            onSwitch = {},
            onCreate = { _, _ -> },
            onOpenSettings = {},
            onRetry = {},
            onDismissMessage = {},
            onBack = {},
        )
    }
}

@PreviewLightDark
@Composable
private fun NewWorkspaceDialogPreview() {
    SecuroTheme { NewWorkspaceDialog(onCreate = { _, _ -> }, onDismiss = {}) }
}
