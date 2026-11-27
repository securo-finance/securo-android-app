package com.usesecuro.feature.transactions.ui.navigation

import com.usesecuro.core.navigation.EntryProviderInstaller
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.IntoSet

/** Contributes the transactions screens to the app's entries. */
@Module
@InstallIn(SingletonComponent::class)
internal object TransactionsNavigationModule {
    @Provides
    @IntoSet
    fun transactionsEntries(): EntryProviderInstaller = { navigator ->
        transactionsEntry(navigate = navigator::navigate, back = navigator::back)
    }
}
