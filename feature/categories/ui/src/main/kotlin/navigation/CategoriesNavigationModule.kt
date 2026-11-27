package com.usesecuro.feature.categories.ui.navigation

import com.usesecuro.core.navigation.EntryProviderInstaller
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.IntoSet

/** Contributes the categories screens to the app's entries. */
@Module
@InstallIn(SingletonComponent::class)
internal object CategoriesNavigationModule {
    @Provides
    @IntoSet
    fun categoriesEntries(): EntryProviderInstaller = { navigator ->
        categoriesEntry(navigate = navigator::navigate, back = navigator::back)
    }
}
