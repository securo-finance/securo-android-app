package com.usesecuro.feature.agents.ui.navigation

import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.entryProvider
import com.usesecuro.core.navigation.AppNavigator
import com.usesecuro.feature.agents.navigation.AgentChatKey
import com.usesecuro.feature.agents.navigation.AgentConversationsKey
import org.junit.Assert.assertNotNull
import org.junit.Test

/** The installer registers both screens, so the agent button never navigates to a missing entry. */
class AgentsNavigationModuleTest {

    @Test
    fun registersEveryScreen() {
        val install = AgentsNavigationModule.agentsEntries()
        val provider = entryProvider<NavKey> { install(NoNavigation) }

        // The provider throws for a key nobody registered.
        assertNotNull(provider(AgentChatKey()))
        assertNotNull(provider(AgentChatKey("conversation-1")))
        assertNotNull(provider(AgentConversationsKey))
    }

    private object NoNavigation : AppNavigator {
        override fun navigate(key: NavKey) = Unit
        override fun back() = Unit
    }
}
