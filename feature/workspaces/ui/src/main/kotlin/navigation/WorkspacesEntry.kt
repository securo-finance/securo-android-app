package com.usesecuro.feature.workspaces.ui.navigation

import androidx.navigation3.runtime.EntryProviderScope
import androidx.navigation3.runtime.NavKey
import com.usesecuro.feature.workspaces.navigation.DocumentAiSettingsKey
import com.usesecuro.feature.workspaces.navigation.WorkspaceSettingsKey
import com.usesecuro.feature.workspaces.navigation.WorkspacesKey
import com.usesecuro.feature.workspaces.ui.WorkspacesRoute
import com.usesecuro.feature.workspaces.ui.settings.DocumentAiSettingsRoute
import com.usesecuro.feature.workspaces.ui.settings.WorkspaceSettingsRoute

/** Registers this feature's screens in the app's Navigation 3 entry provider. */
internal fun EntryProviderScope<NavKey>.workspacesEntry(navigate: (NavKey) -> Unit, back: () -> Unit) {
    entry<WorkspacesKey> {
        WorkspacesRoute(onOpenSettings = { id -> navigate(WorkspaceSettingsKey(id)) }, onBack = back)
    }
    entry<WorkspaceSettingsKey> { key ->
        WorkspaceSettingsRoute(
            workspaceId = key.workspaceId,
            onBack = back,
            onOpenDocumentAi = { navigate(DocumentAiSettingsKey) },
        )
    }
    entry<DocumentAiSettingsKey> {
        DocumentAiSettingsRoute(onBack = back)
    }
}
