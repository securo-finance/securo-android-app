package com.usesecuro.feature.onboarding.ui.navigation

import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.entryProvider
import com.usesecuro.core.navigation.AppNavigator
import com.usesecuro.feature.onboarding.navigation.OnboardingKey
import org.junit.Assert.assertNotNull
import org.junit.Test

/** The installer registers every onboarding screen, so navigating to one of its keys never fails at runtime. */
class OnboardingNavigationModuleTest {
    @Test
    fun registersEveryScreen() {
        val install = OnboardingNavigationModule.onboardingEntries()
        val provider = entryProvider<NavKey> { install(NoNavigation) }
        listOf<NavKey>(
            OnboardingKey,
        // The provider throws for a key nobody registered.
        ).forEach { key -> assertNotNull(provider(key)) }
    }

    private object NoNavigation : AppNavigator {
        override fun navigate(key: NavKey) = Unit

        override fun back() = Unit
    }
}
