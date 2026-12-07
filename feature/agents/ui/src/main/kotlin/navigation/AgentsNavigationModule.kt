package com.usesecuro.feature.agents.ui.navigation

import com.usesecuro.core.navigation.EntryProviderInstaller
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.IntoSet

/** Contributes the agent's chat and its history to the app's entries. */
@Module
@InstallIn(SingletonComponent::class)
internal object AgentsNavigationModule {
    @Provides
    @IntoSet
    fun agentsEntries(): EntryProviderInstaller = { navigator ->
        agentsEntry(navigate = navigator::navigate, back = navigator::back)
    }
}
