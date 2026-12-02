package com.usesecuro.feature.workspaces.ui

import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.material3.MaterialTheme
import com.usesecuro.core.designsystem.theme.dims
import com.usesecuro.core.ui.category.CategoryAvatar
import com.usesecuro.feature.workspaces.repositoryapi.Workspace
import com.usesecuro.feature.workspaces.repositoryapi.WorkspaceRole
import com.usesecuro.feature.workspaces.repositoryapi.WorkspacesError
import com.usesecuro.feature.workspaces.repositoryapi.avatarColor
import com.usesecuro.feature.workspaces.repositoryapi.avatarIcon

/** The workspace's icon on its color; the kind's icon and indigo until it has its own (like the web). */
@Composable
internal fun WorkspaceAvatar(
    workspace: Workspace,
    modifier: Modifier = Modifier,
    size: Dp = MaterialTheme.dims.avatar.medium
) {
    CategoryAvatar(
        icon = workspace.avatarIcon,
        color = workspace.avatarColor,
        modifier = modifier,
        size = size,
    )
}

@Composable
@ReadOnlyComposable
internal fun WorkspaceRole.label(): String = stringResource(
    when (this) {
        WorkspaceRole.OWNER -> R.string.feature_workspaces_ui_role_owner
        WorkspaceRole.EDITOR -> R.string.feature_workspaces_ui_role_editor
        WorkspaceRole.VIEWER -> R.string.feature_workspaces_ui_role_viewer
        WorkspaceRole.MANAGER -> R.string.feature_workspaces_ui_role_manager
    },
)

internal val WorkspacesError.messageRes: Int
    get() = when (this) {
        WorkspacesError.OFFLINE -> R.string.feature_workspaces_ui_error_offline
        WorkspacesError.UNTRUSTED_CERTIFICATE -> R.string.feature_workspaces_ui_error_certificate
        WorkspacesError.SERVER_ERROR -> R.string.feature_workspaces_ui_error_server
        WorkspacesError.FORBIDDEN -> R.string.feature_workspaces_ui_error_forbidden
        WorkspacesError.NOT_FOUND -> R.string.feature_workspaces_ui_error_not_found
        WorkspacesError.REJECTED -> R.string.feature_workspaces_ui_error_rejected
        WorkspacesError.SYNCING -> R.string.feature_workspaces_ui_error_syncing
    }

/** Swatches offered for a workspace (Tailwind 500s, like the other color fields). */
internal val WorkspaceColors = listOf(
    "#6366F1",
    "#8B5CF6",
    "#EC4899",
    "#EF4444",
    "#F97316",
    "#F59E0B",
    "#10B981",
    "#14B8A6",
    "#0EA5E9",
    "#64748B"
)

/** Interface languages Securo offers (`frontend/src/locales`), as language tags. */
internal val WorkspaceLanguages = listOf(
    "en",
    "es",
    "pt-BR",
    "pt-PT",
    "fr",
    "de",
    "it",
    "nl",
    "pl",
    "sk",
    "uk",
    "ru",
    "el",
    "ja",
    "hi",
    // Securo 0.24.
    "zh-CN",
)
