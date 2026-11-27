package com.usesecuro.feature.budgets.ui.navigation

import com.usesecuro.core.navigation.EntryProviderInstaller
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.IntoSet

/** Contributes the budgets screens to the app's entries. */
@Module
@InstallIn(SingletonComponent::class)
internal object BudgetsNavigationModule {
    @Provides
    @IntoSet
    fun budgetsEntries(): EntryProviderInstaller = { navigator ->
        budgetsEntry(navigate = navigator::navigate, back = navigator::back)
    }
}
