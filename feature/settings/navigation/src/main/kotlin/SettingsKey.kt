package com.usesecuro.feature.settings.navigation

import androidx.navigation3.runtime.NavKey
import kotlinx.serialization.Serializable

/** Opens Settings. Other features navigate here with this key. */
@Serializable
data object SettingsKey : NavKey

/** "Your privacy": what the app does and does not do with data (spec section 8, PRIVACY-3). */
@Serializable
data object PrivacyInfoKey : NavKey

/** Open-source licenses of the libraries in the app. */
@Serializable
data object LicensesKey : NavKey

/** Two-step verification: set up an authenticator, or turn it off. */
@Serializable
data object TwoFactorKey : NavKey

/** Account security: a change of login address an administrator asked for, and the access log. */
@Serializable
data object AccountSecurityKey : NavKey
