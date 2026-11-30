package com.usesecuro.feature.notifications.ui.navigation

import com.usesecuro.core.navigation.EntryProviderInstaller
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.IntoSet

/** Contributes the notifications screen to the app's entries. */
@Module
@InstallIn(SingletonComponent::class)
internal object NotificationsNavigationModule {
    @Provides
    @IntoSet
    fun notificationsEntries(): EntryProviderInstaller = { navigator ->
        notificationsEntry(navigate = navigator::navigate, back = navigator::back)
    }
}
