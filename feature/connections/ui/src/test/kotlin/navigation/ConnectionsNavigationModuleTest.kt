package com.usesecuro.feature.connections.ui.navigation

import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.entryProvider
import com.usesecuro.core.navigation.AppNavigator
import com.usesecuro.feature.connections.navigation.ConnectionsKey
import org.junit.Assert.assertNotNull
import org.junit.Test

/** The installer registers the connections screen, so navigating to its key never fails at runtime. */
class ConnectionsNavigationModuleTest {
    @Test
    fun registersEveryScreen() {
        val install = ConnectionsNavigationModule.connectionsEntries()
        val provider = entryProvider<NavKey> { install(NoNavigation) }
        // The provider throws for a key nobody registered.
        assertNotNull(provider(ConnectionsKey))
    }

    private object NoNavigation : AppNavigator {
        override fun navigate(key: NavKey) = Unit

        override fun back() = Unit
    }
}
