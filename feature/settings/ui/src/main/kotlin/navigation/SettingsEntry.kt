package com.usesecuro.feature.settings.ui.navigation

import androidx.navigation3.runtime.EntryProviderScope
import androidx.navigation3.runtime.NavKey
import com.usesecuro.feature.settings.navigation.BackupRestoreKey
import com.usesecuro.feature.settings.navigation.BackupsKey
import com.usesecuro.feature.notifications.navigation.NotificationSettingsKey
import com.usesecuro.feature.settings.navigation.AccountSecurityKey
import com.usesecuro.feature.settings.navigation.LicensesKey
import com.usesecuro.feature.settings.navigation.PrivacyInfoKey
import com.usesecuro.feature.settings.navigation.SettingsKey
import com.usesecuro.feature.settings.navigation.TwoFactorKey
import com.usesecuro.feature.settings.ui.PrivacyInfoScreen
import com.usesecuro.feature.settings.ui.SettingsRoute
import com.usesecuro.feature.settings.ui.backups.BackupsRoute
import com.usesecuro.feature.settings.ui.backups.RestoreRoute
import com.usesecuro.feature.settings.ui.security.AccountSecurityRoute
import com.usesecuro.feature.settings.ui.twofactor.TwoFactorRoute
import com.usesecuro.feature.workspaces.navigation.WorkspacesKey

/**
 * Registers the settings screens. `LicensesKey` is registered by the app, which generates the
 * licenses list at build time (`LicensesScreen` with its content).
 */
internal fun EntryProviderScope<NavKey>.settingsEntry(
    navigate: (NavKey) -> Unit,
    back: () -> Unit,
) {
    entry<SettingsKey> {
        SettingsRoute(
            onBack = back,
            onOpenPrivacy = { navigate(PrivacyInfoKey) },
            onOpenLicenses = { navigate(LicensesKey) },
            onOpenWorkspaces = { navigate(WorkspacesKey) },
            onOpenTwoFactor = { navigate(TwoFactorKey) },
            onOpenBackups = { navigate(BackupsKey) },
            onOpenNotifications = { navigate(NotificationSettingsKey) },
            onOpenAccountSecurity = { navigate(AccountSecurityKey) },
            onOpen = navigate,
        )
    }
    entry<PrivacyInfoKey> { PrivacyInfoScreen(onBack = back) }
    entry<TwoFactorKey> { TwoFactorRoute(onBack = back) }
    entry<BackupsKey> { BackupsRoute(onBack = back, onRestore = { id -> navigate(BackupRestoreKey(id)) }) }
    entry<BackupRestoreKey> { key -> RestoreRoute(backupId = key.backupId, onDone = back) }
    entry<AccountSecurityKey> { AccountSecurityRoute(onBack = back) }
}
