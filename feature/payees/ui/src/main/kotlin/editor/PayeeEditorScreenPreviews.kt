package com.usesecuro.feature.payees.ui.editor

import com.usesecuro.core.designsystem.theme.LargeTextPreview
import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.PreviewLightDark
import com.usesecuro.core.designsystem.theme.SecuroTheme
import com.usesecuro.feature.payees.repositoryapi.PayeeType

@PreviewLightDark
@LargeTextPreview
@Composable
private fun PayeeEditorNewPreview() {
    SecuroTheme {
        PayeeEditorScreen(
            uiState = PayeeEditorUiState(isLoading = false, isNew = true),
            onFormChange = {},
            onSave = {},
            onDelete = {},
            onBack = {},
        )
    }
}

@PreviewLightDark
@Composable
private fun PayeeEditorEditPreview() {
    SecuroTheme {
        PayeeEditorScreen(
            uiState = PayeeEditorUiState(
                isLoading = false,
                isNew = false,
                form = PayeeForm(
                    name = "Acme Supermarket",
                    type = PayeeType.COMPANY,
                    notes = "Weekly groceries"
                ),
            ),
            onFormChange = {},
            onSave = {},
            onDelete = {},
            onBack = {},
        )
    }
}

@PreviewLightDark
@Composable
private fun PayeeEditorNameMissingPreview() {
    SecuroTheme {
        PayeeEditorScreen(
            uiState = PayeeEditorUiState(isLoading = false, isNew = true, nameMissing = true),
            onFormChange = {},
            onSave = {},
            onDelete = {},
            onBack = {},
        )
    }
}

@PreviewLightDark
@Composable
private fun PayeeEditorLoadingPreview() {
    SecuroTheme {
        PayeeEditorScreen(
            uiState = PayeeEditorUiState(isLoading = true, isNew = false),
            onFormChange = {},
            onSave = {},
            onDelete = {},
            onBack = {},
        )
    }
}
