package com.usesecuro.feature.settings.ui.navigation

import com.usesecuro.core.navigation.EntryProviderInstaller
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.IntoSet

/** Contributes the settings screens to the app's entries. */
@Module
@InstallIn(SingletonComponent::class)
internal object SettingsNavigationModule {
    @Provides
    @IntoSet
    fun settingsEntries(): EntryProviderInstaller = { navigator ->
        settingsEntry(navigate = navigator::navigate, back = navigator::back)
    }
}
