package com.usesecuro.feature.settings.ui.security

import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.PreviewLightDark
import com.usesecuro.core.designsystem.theme.LargeTextPreview
import com.usesecuro.core.designsystem.theme.SecuroTheme
import com.usesecuro.feature.settings.repositoryapi.AccessLogAction
import com.usesecuro.feature.settings.repositoryapi.AccessLogEntry
import com.usesecuro.feature.settings.repositoryapi.EmailChangeRecord

private val previewEntries = listOf(
    AccessLogEntry(
        id = "1",
        actorEmail = "admin@example.com",
        targetEmail = "alex@example.com",
        action = AccessLogAction.UPDATE,
        emailChange = EmailChangeRecord(from = "alex@example.com", to = "alex.new@example.com", pending = true),
        otherChanges = emptyList(),
        reason = "Support ticket 42: asked for a new address",
        ip = "192.0.2.10",
        atEpochMillis = 1_795_000_000_000,
    ),
    AccessLogEntry(
        id = "2",
        actorEmail = "admin@example.com",
        targetEmail = "sam@example.com",
        action = AccessLogAction.DELETE,
        emailChange = null,
        otherChanges = emptyList(),
        reason = "Left the company",
        ip = null,
        atEpochMillis = 1_794_000_000_000,
    ),
)

@PreviewLightDark
@LargeTextPreview
@Composable
private fun AccountSecurityPendingPreview() {
    SecuroTheme {
        AccountSecurityScreen(
            AccountSecurityUiState(
                isLoading = false,
                email = "alex@example.com",
                pendingEmail = "alex.new@example.com",
                entries = previewEntries,
                total = 3,
            ),
            AccountSecurityActions(),
            onBack = {},
        )
    }
}

@PreviewLightDark
@Composable
private fun AccountSecurityEmptyPreview() {
    SecuroTheme {
        AccountSecurityScreen(AccountSecurityUiState(isLoading = false, email = "alex@example.com"), AccountSecurityActions(), onBack = {})
    }
}

@PreviewLightDark
@Composable
private fun AccountSecurityOlderServerPreview() {
    SecuroTheme {
        AccountSecurityScreen(
            AccountSecurityUiState(isLoading = false, email = "alex@example.com", logSupported = false),
            AccountSecurityActions(),
            onBack = {},
        )
    }
}
