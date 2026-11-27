package com.usesecuro.feature.dashboard.ui.navigation

import com.usesecuro.core.navigation.EntryProviderInstaller
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.IntoSet

/** Contributes the dashboard screens to the app's entries. */
@Module
@InstallIn(SingletonComponent::class)
internal object DashboardNavigationModule {
    @Provides
    @IntoSet
    fun dashboardEntries(): EntryProviderInstaller = { navigator ->
        dashboardEntry(navigate = navigator::navigate, back = navigator::back)
    }
}
