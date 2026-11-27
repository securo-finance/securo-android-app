package com.usesecuro.feature.workspaces.ui.navigation

import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.entryProvider
import com.usesecuro.core.navigation.AppNavigator
import com.usesecuro.feature.workspaces.navigation.DocumentAiSettingsKey
import com.usesecuro.feature.workspaces.navigation.WorkspaceSettingsKey
import com.usesecuro.feature.workspaces.navigation.WorkspacesKey
import org.junit.Assert.assertNotNull
import org.junit.Test

/** The installer registers every workspaces screen, so navigating to one of its keys never fails at runtime. */
class WorkspacesNavigationModuleTest {
    @Test
    fun registersEveryScreen() {
        val install = WorkspacesNavigationModule.workspacesEntries()
        val provider = entryProvider<NavKey> { install(NoNavigation) }
        listOf<NavKey>(
            WorkspacesKey,
            WorkspaceSettingsKey("w1"),
            DocumentAiSettingsKey,
        // The provider throws for a key nobody registered.
        ).forEach { key -> assertNotNull(provider(key)) }
    }

    private object NoNavigation : AppNavigator {
        override fun navigate(key: NavKey) = Unit

        override fun back() = Unit
    }
}
