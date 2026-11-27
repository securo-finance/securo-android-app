package com.usesecuro.feature.goals.ui.navigation

import com.usesecuro.core.navigation.EntryProviderInstaller
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.IntoSet

/** Contributes the goals screens to the app's entries. */
@Module
@InstallIn(SingletonComponent::class)
internal object GoalsNavigationModule {
    @Provides
    @IntoSet
    fun goalsEntries(): EntryProviderInstaller = { navigator ->
        goalsEntry(navigate = navigator::navigate, back = navigator::back)
    }
}
