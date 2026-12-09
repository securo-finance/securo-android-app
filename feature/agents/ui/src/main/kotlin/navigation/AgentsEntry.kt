package com.usesecuro.feature.agents.ui.navigation

import androidx.navigation3.runtime.EntryProviderScope
import androidx.navigation3.runtime.NavKey
import com.usesecuro.feature.agents.navigation.AgentChatKey
import com.usesecuro.feature.agents.navigation.AgentConversationsKey
import com.usesecuro.feature.agents.ui.chat.AgentChatRoute
import com.usesecuro.feature.agents.ui.conversations.AgentConversationsRoute

/**
 * Registers the chat and the history. Picking a conversation (or a new one) in the history replaces
 * the history with that chat, so Back leads where the chat was opened from, not through the list.
 */
internal fun EntryProviderScope<NavKey>.agentsEntry(
    navigate: (NavKey) -> Unit,
    back: () -> Unit,
) {
    entry<AgentChatKey> { key ->
        AgentChatRoute(
            conversationId = key.conversationId,
            onBack = back,
            onOpenHistory = { navigate(AgentConversationsKey) },
        )
    }
    entry<AgentConversationsKey> {
        AgentConversationsRoute(
            onOpen = { id ->
                back()
                navigate(AgentChatKey(id))
            },
            onNew = {
                back()
                navigate(AgentChatKey())
            },
            onBack = back,
        )
    }
}
