package com.usesecuro.feature.imports.ui.navigation

import com.usesecuro.core.navigation.EntryProviderInstaller
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.IntoSet

/** Contributes the statement import screens to the app's entries. */
@Module
@InstallIn(SingletonComponent::class)
internal object ImportsNavigationModule {
    @Provides
    @IntoSet
    fun importsEntries(): EntryProviderInstaller = { navigator ->
        importsEntry(navigate = navigator::navigate, back = navigator::back)
    }
}
