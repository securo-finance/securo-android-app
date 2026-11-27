package com.usesecuro.feature.accounts.ui.navigation

import com.usesecuro.core.navigation.EntryProviderInstaller
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.IntoSet

/** Contributes the accounts screens to the app's entries. */
@Module
@InstallIn(SingletonComponent::class)
internal object AccountsNavigationModule {
    @Provides
    @IntoSet
    fun accountsEntries(): EntryProviderInstaller = { navigator ->
        accountsEntry(navigate = navigator::navigate, back = navigator::back)
    }
}
