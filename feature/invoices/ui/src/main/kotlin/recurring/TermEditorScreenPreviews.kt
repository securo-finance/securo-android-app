package com.usesecuro.feature.invoices.ui.recurring

import com.usesecuro.core.designsystem.theme.LargeTextPreview
import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.PreviewLightDark
import com.usesecuro.core.designsystem.theme.SecuroTheme
import kotlinx.datetime.LocalDate

@PreviewLightDark
@LargeTextPreview
@Composable
private fun TermEditorScreenPreview() {
    SecuroTheme {
        val schedule = previewSchedule("s", "Northwind retainer")
        TermEditorScreen(
            uiState = TermEditorUiState(
                form = previewTerm("new", LocalDate(2027, 1, 1), "1350").toForm(),
                isNew = true,
                isLoading = false,
                schedule = schedule,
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
private fun TermEditorScreenFirstPricePreview() {
    SecuroTheme {
        val schedule = previewSchedule("s", "Northwind retainer")
        TermEditorScreen(
            uiState = TermEditorUiState(
                form = schedule.terms.first().toForm(),
                isNew = false,
                isLoading = false,
                schedule = schedule
            ),
            onFormChange = {},
            onSave = {},
            onDelete = {},
            onBack = {},
        )
    }
}
