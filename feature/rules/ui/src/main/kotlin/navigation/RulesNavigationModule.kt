package com.usesecuro.feature.rules.ui.navigation

import com.usesecuro.core.navigation.EntryProviderInstaller
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.IntoSet

/** Contributes the rules screens to the app's entries. */
@Module
@InstallIn(SingletonComponent::class)
internal object RulesNavigationModule {
    @Provides
    @IntoSet
    fun rulesEntries(): EntryProviderInstaller = { navigator ->
        rulesEntry(navigate = navigator::navigate, back = navigator::back)
    }
}
