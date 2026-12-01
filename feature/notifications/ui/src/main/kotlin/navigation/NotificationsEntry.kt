package com.usesecuro.feature.notifications.ui.navigation

import androidx.navigation3.runtime.EntryProviderScope
import androidx.navigation3.runtime.NavKey
import com.usesecuro.feature.notifications.navigation.NotificationSettingsKey
import com.usesecuro.feature.notifications.navigation.NotificationsKey
import com.usesecuro.feature.notifications.ui.NotificationsRoute
import com.usesecuro.feature.notifications.ui.settings.NotificationSettingsRoute

/**
 * Registers the notifications screen and its settings. Opening a notification [navigate]s to where it is fixed; a
 * section's first screen (Budgets) makes the app show that section.
 */
internal fun EntryProviderScope<NavKey>.notificationsEntry(
    navigate: (NavKey) -> Unit,
    back: () -> Unit,
) {
    entry<NotificationsKey> {
        NotificationsRoute(onNavigate = navigate, onBack = back, onOpenSettings = { navigate(NotificationSettingsKey) })
    }
    entry<NotificationSettingsKey> {
        NotificationSettingsRoute(onBack = back)
    }
}
