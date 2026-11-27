package com.usesecuro.feature.groups.ui.editor

import com.usesecuro.core.designsystem.theme.LargeTextPreview
import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.PreviewLightDark
import com.usesecuro.core.designsystem.theme.SecuroTheme
import com.usesecuro.feature.groups.repositoryapi.GroupKind
import com.usesecuro.feature.groups.repositoryapi.GroupsError

@PreviewLightDark
@LargeTextPreview
@Composable
private fun GroupEditorNewPreview() {
    SecuroTheme {
        GroupEditorScreen(
            uiState = GroupEditorUiState(isLoading = false, isNew = true),
            onFormChange = {},
            onSave = {},
            onDelete = {},
            onBack = {},
        )
    }
}

@PreviewLightDark
@Composable
private fun GroupEditorEditPreview() {
    SecuroTheme {
        GroupEditorScreen(
            uiState = GroupEditorUiState(
                isLoading = false,
                isNew = false,
                form = GroupForm(
                    name = "Lisbon trip",
                    kind = GroupKind.PROJECT,
                    currency = "EUR",
                    notes = "Flights, flat and dinners",
                    isArchived = true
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
private fun GroupEditorErrorPreview() {
    SecuroTheme {
        GroupEditorScreen(
            uiState = GroupEditorUiState(
                isLoading = false,
                isNew = false,
                form = GroupForm(
                    name = "Flat on Elm Street",
                    kind = GroupKind.SOCIAL,
                    currency = "USD"
                ),
                error = GroupsError.OFFLINE,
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
private fun GroupEditorLoadingPreview() {
    SecuroTheme {
        GroupEditorScreen(
            uiState = GroupEditorUiState(),
            onFormChange = {},
            onSave = {},
            onDelete = {},
            onBack = {},
        )
    }
}
