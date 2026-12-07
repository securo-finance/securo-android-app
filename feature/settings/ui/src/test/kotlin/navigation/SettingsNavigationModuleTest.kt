package com.usesecuro.feature.settings.ui.navigation

import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.entryProvider
import com.usesecuro.core.navigation.AppNavigator
import com.usesecuro.feature.settings.navigation.PrivacyInfoKey
import com.usesecuro.feature.settings.navigation.SettingsKey
import com.usesecuro.feature.settings.navigation.SettingsPageKey
import com.usesecuro.feature.settings.navigation.TwoFactorKey
import org.junit.Assert.assertNotNull
import org.junit.Test

/** The installer registers every settings screen, so navigating to one of its keys never fails at runtime. */
class SettingsNavigationModuleTest {
    @Test
    fun registersEveryScreen() {
        val install = SettingsNavigationModule.settingsEntries()
        val provider = entryProvider<NavKey> { install(NoNavigation) }
        listOf<NavKey>(
            SettingsKey,
            SettingsPageKey("APPEARANCE"),
            PrivacyInfoKey,
            TwoFactorKey,
        // The provider throws for a key nobody registered.
        ).forEach { key -> assertNotNull(provider(key)) }
    }

    private object NoNavigation : AppNavigator {
        override fun navigate(key: NavKey) = Unit

        override fun back() = Unit
    }
}
