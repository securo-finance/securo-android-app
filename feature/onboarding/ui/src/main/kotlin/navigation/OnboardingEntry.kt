package com.usesecuro.feature.onboarding.ui.navigation

import androidx.navigation3.runtime.EntryProviderScope
import androidx.navigation3.runtime.NavKey
import com.usesecuro.feature.onboarding.navigation.OnboardingKey
import com.usesecuro.feature.onboarding.ui.OnboardingRoute

/**
 * Registers the onboarding flow. The app decides where to go next (sign-in), so this feature
 * does not depend on the auth feature.
 */
internal fun EntryProviderScope<NavKey>.onboardingEntry(onOnboardingComplete: () -> Unit) {
    entry<OnboardingKey> {
        OnboardingRoute(onOnboardingComplete = onOnboardingComplete)
    }
}
