package com.usesecuro.feature.invoices.ui.navigation

import com.usesecuro.core.navigation.EntryProviderInstaller
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.IntoSet

/** Contributes the invoice screens to the app's entries. */
@Module
@InstallIn(SingletonComponent::class)
internal object InvoicesNavigationModule {
    @Provides
    @IntoSet
    fun invoicesEntries(): EntryProviderInstaller = { navigator ->
        invoicesEntry(navigate = navigator::navigate, back = navigator::back)
    }
}
