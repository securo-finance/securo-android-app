package com.usesecuro.feature.connections.navigation

import androidx.navigation3.runtime.NavKey
import kotlinx.serialization.Serializable

/**
 * Opens the bank connections list: how each bank is doing, with a sync. Connecting, renewing and
 * setting up a bank happen on Securo's web app.
 */
@Serializable
data object ConnectionsKey : NavKey
