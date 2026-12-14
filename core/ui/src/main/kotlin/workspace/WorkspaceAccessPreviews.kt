package com.usesecuro.core.ui.workspace

import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import kotlinx.datetime.LocalDate
import androidx.compose.ui.tooling.preview.PreviewLightDark
import com.usesecuro.core.designsystem.theme.SecuroTheme

@PreviewLightDark
@Composable
private fun ReadOnlyNoticePreview() {
    SecuroTheme { Surface { ReadOnlyNotice() } }
}

@PreviewLightDark
@Composable
private fun AccountClosingPreview() {
    val closingOn = LocalDate(2026, 12, 20)
    SecuroTheme {
        Surface {
            Column {
                AccountClosingBanner(closingOn, clearStatusBar = false)
                CompositionLocalProvider(LocalWorkspaceAccess provides WorkspaceAccess(canWrite = false, closingOn = closingOn)) {
                    ReadOnlyNotice()
                }
            }
        }
    }
}

@PreviewLightDark
@Composable
private fun WorkspaceSuspendedPreview() {
    SecuroTheme {
        Surface {
            Column {
                WorkspaceSuspendedBanner(onRenew = {}, clearStatusBar = false)
                WorkspaceSuspendedBanner(onRenew = null, clearStatusBar = false)
                CompositionLocalProvider(LocalWorkspaceAccess provides WorkspaceAccess(canWrite = false, suspended = true)) {
                    ReadOnlyNotice()
                }
            }
        }
    }
}
