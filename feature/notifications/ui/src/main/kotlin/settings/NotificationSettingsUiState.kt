package com.usesecuro.feature.notifications.ui.settings

import com.usesecuro.feature.notifications.repositoryapi.NotificationPreference
import com.usesecuro.feature.notifications.repositoryapi.NotificationsError

internal sealed interface NotificationSettingsUiState {
    data object Loading : NotificationSettingsUiState

    data class Loaded(
        val preferences: List<NotificationPreference>,
        /** A switch the server refused, set back; shown once, then cleared. */
        val error: NotificationsError? = null,
    ) : NotificationSettingsUiState

    /** The settings couldn't be loaded (offline, server error): a retry. */
    data class Failed(val error: NotificationsError) : NotificationSettingsUiState

    /** A server older than Securo 0.23. */
    data object Unsupported : NotificationSettingsUiState
}
