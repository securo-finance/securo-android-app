package com.usesecuro.feature.workspaces.navigation

import androidx.navigation3.runtime.NavKey
import kotlinx.serialization.Serializable

/** The user's workspaces: switch, create, open one's settings. */
@Serializable
data object WorkspacesKey : NavKey

/** One workspace's details, members and archive. */
@Serializable
data class WorkspaceSettingsKey(val workspaceId: String) : NavKey

/** The current workspace's document-reading settings (Securo 0.22 document-AI; owner only). */
@Serializable
data object DocumentAiSettingsKey : NavKey
