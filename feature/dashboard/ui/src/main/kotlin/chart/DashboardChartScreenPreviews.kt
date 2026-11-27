package com.usesecuro.feature.dashboard.ui.chart

import com.usesecuro.core.designsystem.theme.LargeTextPreview
import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.PreviewLightDark
import com.usesecuro.core.designsystem.theme.SecuroTheme
import com.usesecuro.feature.dashboard.ui.PreviewDashboardPresentation
import kotlinx.datetime.LocalDate

private val PreviewChartMonth = LocalDate(year = 2026, month = 9, day = 1)

@PreviewLightDark
@LargeTextPreview
@Composable
private fun DashboardChartSpendingPreview() {
    SecuroTheme {
        DashboardChartScreen(
            PreviewChartMonth,
            DashboardChartUiState(isLoaded = true, presentation = PreviewDashboardPresentation),
            onBack = {})
    }
}

@PreviewLightDark
@Composable
private fun DashboardChartLoadingPreview() {
    SecuroTheme { DashboardChartScreen(PreviewChartMonth, DashboardChartUiState(), onBack = {}) }
}
