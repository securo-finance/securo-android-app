package com.usesecuro.feature.invoices.ui.recurring

import com.usesecuro.core.designsystem.theme.LargeTextPreview
import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.PreviewLightDark
import com.usesecuro.core.designsystem.theme.SecuroTheme
import com.usesecuro.feature.invoices.repositoryapi.ScheduleEndType
import com.usesecuro.feature.invoices.ui.editor.LineForm
import com.usesecuro.feature.invoices.ui.editor.PayeeOption
import kotlinx.datetime.LocalDate

private val previewStart = LocalDate(2026, 11, 1)

@PreviewLightDark
@LargeTextPreview
@Composable
private fun ScheduleEditorScreenNewPreview() {
    SecuroTheme {
        ScheduleEditorScreen(
            uiState = ScheduleEditorUiState(
                form = ScheduleForm(
                    name = "Northwind retainer",
                    payeeId = "p1",
                    currency = "USD",
                    agreement = AgreementForm(
                        startDate = previewStart,
                        endType = ScheduleEndType.AFTER_COUNT,
                        endCount = "12"
                    ),
                    term = TermForm(
                        previewStart,
                        lines = listOf(LineForm(0, "Monthly retainer", "1", "", "1200", ""))
                    ),
                ),
                isNew = true,
                isLoading = false,
                payees = listOf(PayeeOption("p1", "Northwind Traders", isFavorite = true)),
            ),
            onFormChange = {},
            onSave = {},
            onBack = {},
        )
    }
}

@PreviewLightDark
@Composable
private fun ScheduleEditorScreenLockedPreview() {
    SecuroTheme {
        val schedule = previewSchedule("s", "Support plan")
        ScheduleEditorScreen(
            uiState = ScheduleEditorUiState(
                form = schedule.toForm(),
                isNew = false,
                isLoading = false,
                schedule = schedule
            ),
            onFormChange = {},
            onSave = {},
            onBack = {},
        )
    }
}
