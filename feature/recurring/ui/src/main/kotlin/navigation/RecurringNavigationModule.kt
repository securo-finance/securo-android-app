package com.usesecuro.feature.recurring.ui.navigation

import com.usesecuro.core.navigation.EntryProviderInstaller
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.IntoSet

/** Contributes the recurring screens to the app's entries. */
@Module
@InstallIn(SingletonComponent::class)
internal object RecurringNavigationModule {
    @Provides
    @IntoSet
    fun recurringEntries(): EntryProviderInstaller = { navigator ->
        recurringEntry(navigate = navigator::navigate, back = navigator::back)
    }
}
