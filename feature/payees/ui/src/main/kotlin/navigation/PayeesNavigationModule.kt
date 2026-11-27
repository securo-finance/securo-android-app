package com.usesecuro.feature.payees.ui.navigation

import com.usesecuro.core.navigation.EntryProviderInstaller
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.IntoSet

/** Contributes the payees screens to the app's entries. */
@Module
@InstallIn(SingletonComponent::class)
internal object PayeesNavigationModule {
    @Provides
    @IntoSet
    fun payeesEntries(): EntryProviderInstaller = { navigator ->
        payeesEntry(navigate = navigator::navigate, back = navigator::back)
    }
}
