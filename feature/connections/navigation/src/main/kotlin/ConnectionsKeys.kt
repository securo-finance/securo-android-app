package com.usesecuro.feature.connections.navigation

import androidx.navigation3.runtime.NavKey
import kotlinx.serialization.Serializable

/** Opens the bank connections list. */
@Serializable
data object ConnectionsKey : NavKey

/**
 * Connects a new bank. With [provider] and [reconnectId], renews that connection with a new
 * setup token instead (token providers only).
 */
@Serializable
data class ConnectBankKey(val provider: String? = null, val reconnectId: String? = null) : NavKey

/** A connection's settings: its name and how Securo imports from it. */
@Serializable
data class ConnectionSettingsKey(val connectionId: String) : NavKey
