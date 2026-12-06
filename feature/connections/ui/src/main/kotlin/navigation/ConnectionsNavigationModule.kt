package com.usesecuro.feature.connections.ui.navigation

import com.usesecuro.core.navigation.EntryProviderInstaller
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.IntoSet

/** Contributes the bank connection screens to the app's entries. */
@Module
@InstallIn(SingletonComponent::class)
internal object ConnectionsNavigationModule {
    @Provides
    @IntoSet
    fun connectionsEntries(): EntryProviderInstaller = { navigator ->
        connectionsEntry(navigate = navigator::navigate, back = navigator::back)
    }
}
