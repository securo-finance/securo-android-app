package com.usesecuro.feature.auth.ui.navigation

import com.usesecuro.core.navigation.EntryProviderInstaller
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.IntoSet

/** Contributes the auth screens to the app's entries. */
@Module
@InstallIn(SingletonComponent::class)
internal object AuthNavigationModule {
    @Provides
    @IntoSet
    fun authEntries(): EntryProviderInstaller = { _ ->
        authEntry()
    }
}
