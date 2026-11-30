package com.usesecuro.feature.notifications.ui.settings

import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.PreviewLightDark
import com.usesecuro.core.designsystem.theme.LargeTextPreview
import com.usesecuro.core.designsystem.theme.SecuroTheme
import com.usesecuro.feature.notifications.repositoryapi.NotificationKind
import com.usesecuro.feature.notifications.repositoryapi.NotificationPreference
import com.usesecuro.feature.notifications.repositoryapi.NotificationsError

@PreviewLightDark
@LargeTextPreview
@Composable
private fun NotificationSettingsPreview() {
    SecuroTheme {
        NotificationSettingsScreen(
            uiState = NotificationSettingsUiState.Loaded(
                NotificationKind.entries.map { NotificationPreference(it, enabled = it != NotificationKind.BACKUP_FAILED) },
            ),
            onToggle = { _, _ -> },
            onRetry = {},
            onDismissError = {},
            onBack = {},
        )
    }
}

@PreviewLightDark
@Composable
private fun NotificationSettingsFailedPreview() {
    SecuroTheme {
        NotificationSettingsScreen(
            uiState = NotificationSettingsUiState.Failed(NotificationsError.OFFLINE),
            onToggle = { _, _ -> },
            onRetry = {},
            onDismissError = {},
            onBack = {},
        )
    }
}

@PreviewLightDark
@Composable
private fun NotificationSettingsUnsupportedPreview() {
    SecuroTheme {
        NotificationSettingsScreen(
            uiState = NotificationSettingsUiState.Unsupported,
            onToggle = { _, _ -> },
            onRetry = {},
            onDismissError = {},
            onBack = {},
        )
    }
}
