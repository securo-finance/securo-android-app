package com.usesecuro.feature.reports.ui.navigation

import com.usesecuro.core.navigation.EntryProviderInstaller
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.IntoSet

/** Contributes the reports screens to the app's entries. */
@Module
@InstallIn(SingletonComponent::class)
internal object ReportsNavigationModule {
    @Provides
    @IntoSet
    fun reportsEntries(): EntryProviderInstaller = { navigator ->
        reportsEntry(navigate = navigator::navigate, back = navigator::back)
    }
}
