package com.usesecuro.feature.connections.ui.navigation

import androidx.navigation3.runtime.EntryProviderScope
import androidx.navigation3.runtime.NavKey
import com.usesecuro.feature.connections.navigation.ConnectionsKey
import com.usesecuro.feature.connections.ui.ConnectionsRoute

/**
 * Registers the bank connections screen. Banks are connected and set up on Securo's web app; the
 * app shows how each one is doing. The app owns the back stack, so this feature asks it to go [back].
 */
internal fun EntryProviderScope<NavKey>.connectionsEntry(back: () -> Unit) {
    entry<ConnectionsKey> {
        ConnectionsRoute(onBack = back)
    }
}
