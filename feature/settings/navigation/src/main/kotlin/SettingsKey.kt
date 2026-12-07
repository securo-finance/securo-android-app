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

/** Securo 0.21's managed backups: back up now, the schedule, and the backups the server keeps. */
@Serializable
data object BackupsKey : NavKey

/** Restores a stored backup ([backupId]), or a backup zip picked on the phone (`null`). */
@Serializable
data class BackupRestoreKey(val backupId: String? = null) : NavKey

/** Account security: a change of login address an administrator asked for, and the access log. */
@Serializable
data object AccountSecurityKey : NavKey

/**
 * One group of Preferences on its own screen ([page] is the group's name: `ACCOUNT`, `APPEARANCE`,
 * ...), so the first screen stays a short list of groups.
 */
@Serializable
data class SettingsPageKey(val page: String) : NavKey
