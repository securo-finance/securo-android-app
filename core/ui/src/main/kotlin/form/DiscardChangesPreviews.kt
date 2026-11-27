package com.usesecuro.core.ui.form

import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.PreviewLightDark
import com.usesecuro.core.designsystem.theme.SecuroTheme

@PreviewLightDark
@Composable
private fun DiscardChangesGuardPreview() {
    SecuroTheme {
        DiscardChangesGuard(
            state = DiscardChangesState(asking = true),
            hasChanges = true,
            onDiscard = {})
    }
}
