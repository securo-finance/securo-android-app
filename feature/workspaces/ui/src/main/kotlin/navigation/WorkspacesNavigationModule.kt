package com.usesecuro.feature.workspaces.ui.navigation

import com.usesecuro.core.navigation.EntryProviderInstaller
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.IntoSet

/** Contributes the workspaces screens to the app's entries. */
@Module
@InstallIn(SingletonComponent::class)
internal object WorkspacesNavigationModule {
    @Provides
    @IntoSet
    fun workspacesEntries(): EntryProviderInstaller = { navigator ->
        workspacesEntry(navigate = navigator::navigate, back = navigator::back)
    }
}
