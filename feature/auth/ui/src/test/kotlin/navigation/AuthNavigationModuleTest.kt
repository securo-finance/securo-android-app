package com.usesecuro.feature.auth.ui.navigation

import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.entryProvider
import com.usesecuro.core.navigation.AppNavigator
import com.usesecuro.feature.auth.navigation.AuthKey
import org.junit.Assert.assertNotNull
import org.junit.Test

/** The installer registers every auth screen, so navigating to one of its keys never fails at runtime. */
class AuthNavigationModuleTest {
    @Test
    fun registersEveryScreen() {
        val install = AuthNavigationModule.authEntries()
        val provider = entryProvider<NavKey> { install(NoNavigation) }
        listOf<NavKey>(
            AuthKey,
        // The provider throws for a key nobody registered.
        ).forEach { key -> assertNotNull(provider(key)) }
    }

    private object NoNavigation : AppNavigator {
        override fun navigate(key: NavKey) = Unit

        override fun back() = Unit
    }
}
