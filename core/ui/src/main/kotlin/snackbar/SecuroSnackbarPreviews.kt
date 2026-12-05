package com.usesecuro.core.ui.snackbar

import androidx.compose.foundation.layout.Column
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material3.SnackbarData
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarVisuals
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.tooling.preview.PreviewLightDark
import com.usesecuro.core.designsystem.theme.SecuroTheme

@PreviewLightDark
@Composable
private fun SnackbarCardPreview() {
    SecuroTheme {
        Surface {
            Column {
                SnackbarCard("Transaction deleted", icon = Icons.Rounded.DeleteOutline, actionLabel = "Undo")
                SnackbarCard("Recurring transaction created", tone = SnackbarTone.Success)
                SnackbarCard("Couldn't reach the server. Changes will sync later.", tone = SnackbarTone.Error)
                SnackbarCard("Prices refreshed")
            }
        }
    }
}

@PreviewLightDark
@Composable
private fun SecuroSnackbarPreview() {
    SecuroTheme {
        Surface {
            Column {
                SecuroSnackbar(PreviewData(SecuroSnackbarVisuals("Transaction duplicated", SnackbarTone.Success)))
                // Empty until a message is shown.
                SecuroSnackbarHost(remember { SnackbarHostState() })
            }
        }
    }
}

private class PreviewData(override val visuals: SnackbarVisuals) : SnackbarData {
    override fun performAction() = Unit

    override fun dismiss() = Unit
}
