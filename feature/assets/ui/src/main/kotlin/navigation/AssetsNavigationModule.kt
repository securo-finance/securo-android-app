package com.usesecuro.feature.assets.ui.navigation

import com.usesecuro.core.navigation.EntryProviderInstaller
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.IntoSet

/** Contributes the assets screens to the app's entries. */
@Module
@InstallIn(SingletonComponent::class)
internal object AssetsNavigationModule {
    @Provides
    @IntoSet
    fun assetsEntries(): EntryProviderInstaller = { navigator ->
        assetsEntry(navigate = navigator::navigate, back = navigator::back)
    }
}
