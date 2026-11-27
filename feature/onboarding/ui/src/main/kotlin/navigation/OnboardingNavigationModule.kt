package com.usesecuro.feature.onboarding.ui.navigation

import com.usesecuro.core.navigation.EntryProviderInstaller
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.IntoSet

/** Contributes the onboarding screens to the app's entries. */
@Module
@InstallIn(SingletonComponent::class)
internal object OnboardingNavigationModule {
    @Provides
    @IntoSet
    fun onboardingEntries(): EntryProviderInstaller = { _ ->
        // Saving the server switches the app to the sign-in flow; nothing to do here.
        onboardingEntry(onOnboardingComplete = {})
    }
}
