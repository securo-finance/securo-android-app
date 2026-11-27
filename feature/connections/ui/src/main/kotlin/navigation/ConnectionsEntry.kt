package com.usesecuro.feature.connections.ui.navigation

import androidx.navigation3.runtime.EntryProviderScope
import androidx.navigation3.runtime.NavKey
import com.usesecuro.feature.connections.navigation.ConnectBankKey
import com.usesecuro.feature.connections.navigation.ConnectionSettingsKey
import com.usesecuro.feature.connections.navigation.ConnectionsKey
import com.usesecuro.feature.connections.ui.ConnectionsRoute
import com.usesecuro.feature.connections.ui.connect.ConnectBankRoute
import com.usesecuro.feature.connections.ui.settings.ConnectionSettingsRoute

/**
 * Registers the bank connection screens. The app owns the back stack, so this feature asks it to
 * [navigate] to a key or go [back].
 */
internal fun EntryProviderScope<NavKey>.connectionsEntry(
    navigate: (NavKey) -> Unit,
    back: () -> Unit,
) {
    entry<ConnectionsKey> {
        ConnectionsRoute(
            onConnect = { navigate(ConnectBankKey()) },
            onRenewWithToken = { provider, id -> navigate(ConnectBankKey(provider = provider, reconnectId = id)) },
            onOpenSettings = { id -> navigate(ConnectionSettingsKey(id)) },
            onBack = back,
        )
    }
    entry<ConnectBankKey> { key ->
        ConnectBankRoute(provider = key.provider, reconnectId = key.reconnectId, onBack = back)
    }
    entry<ConnectionSettingsKey> { key ->
        ConnectionSettingsRoute(connectionId = key.connectionId, onBack = back)
    }
}
