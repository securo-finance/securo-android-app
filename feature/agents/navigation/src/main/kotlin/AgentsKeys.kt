package com.usesecuro.feature.agents.navigation

import androidx.navigation3.runtime.NavKey
import kotlinx.serialization.Serializable

/**
 * Opens the chat with the workspace's agent, from the agent button in the section top bars: a new
 * conversation, or [conversationId] to go on with one (an answer still being written follows live).
 */
@Serializable
data class AgentChatKey(val conversationId: String? = null) : NavKey

/** Opens the person's conversations with the agent, from the chat's top bar. */
@Serializable
data object AgentConversationsKey : NavKey
