package com.usesecuro.feature.groups.ui.navigation

import com.usesecuro.core.navigation.EntryProviderInstaller
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.IntoSet

/** Contributes the groups screens to the app's entries. */
@Module
@InstallIn(SingletonComponent::class)
internal object GroupsNavigationModule {
    @Provides
    @IntoSet
    fun groupsEntries(): EntryProviderInstaller = { navigator ->
        groupsEntry(navigate = navigator::navigate, back = navigator::back)
    }
}
