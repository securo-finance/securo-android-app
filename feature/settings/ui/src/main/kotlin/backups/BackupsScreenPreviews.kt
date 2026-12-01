package com.usesecuro.feature.settings.ui.backups

import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.PreviewLightDark
import com.usesecuro.core.designsystem.theme.LargeTextPreview
import com.usesecuro.core.designsystem.theme.SecuroTheme
import com.usesecuro.feature.settings.repositoryapi.BackupContent
import com.usesecuro.feature.settings.repositoryapi.BackupSchedule
import com.usesecuro.feature.settings.repositoryapi.StoredBackup

private val schedule = BackupSchedule(
    enabled = true,
    weekly = false,
    content = BackupContent.BOTH,
    keepLatest = 10,
    maxAgeDays = null,
    lastRunEpochMillis = 1_795_000_000_000,
    nextRunEpochMillis = 1_795_086_400_000,
)

@PreviewLightDark
@LargeTextPreview
@Composable
private fun BackupsScreenPreview() {
    SecuroTheme {
        BackupsScreen(
            BackupsUiState(
                isLoading = false,
                schedule = schedule,
                form = ScheduleForm.of(schedule),
                isOwner = true,
                backups = listOf(
                    StoredBackup("b1", "securo-backup.zip", 48_000, 1_795_000_000_000, "Home", BackupContent.BOTH, mapOf("accounts" to 3, "transactions" to 240)),
                ),
            ),
            BackupsActions(),
            onBack = {},
        )
    }
}

@PreviewLightDark
@Composable
private fun BackupsOlderServerPreview() {
    SecuroTheme { BackupsScreen(BackupsUiState(isLoading = false, unsupported = true), BackupsActions(), onBack = {}) }
}
