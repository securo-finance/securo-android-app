package com.usesecuro.feature.connections.ui.navigation

import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.entryProvider
import com.usesecuro.core.navigation.AppNavigator
import com.usesecuro.feature.connections.navigation.ConnectBankKey
import com.usesecuro.feature.connections.navigation.ConnectionSettingsKey
import com.usesecuro.feature.connections.navigation.ConnectionsKey
import org.junit.Assert.assertNotNull
import org.junit.Test

/** The installer registers every connection screen, so navigating to one of its keys never fails at runtime. */
class ConnectionsNavigationModuleTest {
    @Test
    fun registersEveryScreen() {
        val install = ConnectionsNavigationModule.connectionsEntries()
        val provider = entryProvider<NavKey> { install(NoNavigation) }
        listOf<NavKey>(
            ConnectionsKey,
            ConnectBankKey(),
            ConnectBankKey(provider = "simplefin", reconnectId = "c-1"),
            ConnectionSettingsKey("c-1"),
        // The provider throws for a key nobody registered.
        ).forEach { key -> assertNotNull(provider(key)) }
    }

    private object NoNavigation : AppNavigator {
        override fun navigate(key: NavKey) = Unit

        override fun back() = Unit
    }
}
