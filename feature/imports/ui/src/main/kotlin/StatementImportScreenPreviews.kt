package com.usesecuro.feature.imports.ui

import com.usesecuro.core.designsystem.theme.LargeTextPreview
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.tooling.preview.PreviewLightDark
import com.usesecuro.core.designsystem.theme.SecuroTheme
import com.usesecuro.core.model.CurrencyCode
import com.usesecuro.core.model.Money
import com.usesecuro.core.ui.account.AccountOption
import com.usesecuro.core.ui.category.CategoryOption
import com.usesecuro.core.ui.workspace.LocalWorkspaceAccess
import com.usesecuro.core.ui.workspace.WorkspaceAccess
import com.usesecuro.feature.imports.repositoryapi.FailedRow
import com.usesecuro.feature.imports.repositoryapi.ImportOutcome
import com.usesecuro.feature.imports.repositoryapi.RowDirection
import com.usesecuro.feature.imports.repositoryapi.StatementFormat
import com.usesecuro.feature.imports.repositoryapi.StatementOptions
import com.usesecuro.feature.imports.repositoryapi.StatementPreview
import com.usesecuro.feature.imports.repositoryapi.StatementRow
import kotlinx.datetime.LocalDate
import java.math.BigDecimal

private val previewAccounts = listOf(
    AccountOption(
        "checking",
        "Checking",
        "USD",
        Money(BigDecimal("3250.40"), CurrencyCode("USD")),
        "First Bank"
    ),
)

private val previewCategories = listOf(
    CategoryOption("groceries", "Groceries", "#22C55E", "Essentials", "shopping-cart"),
    CategoryOption("salary", "Salary", "#3B82F6", "Income", "briefcase"),
)

private val previewRows = listOf(
    StatementRow(
        "Corner Market",
        BigDecimal("54.20"),
        LocalDate(2026, 10, 2),
        RowDirection.DEBIT,
        payeeRaw = "Corner Market",
        suggestedCategoryId = "groceries"
    ),
    StatementRow(
        "Monthly salary",
        BigDecimal("2800.00"),
        LocalDate(2026, 10, 1),
        RowDirection.CREDIT,
        suggestedCategoryId = "salary"
    ),
    StatementRow("Card fee", BigDecimal("4.99"), LocalDate(2026, 10, 3), RowDirection.DEBIT),
)

private val csvPreview = StatementPreview(
    rows = previewRows,
    format = StatementFormat.CSV,
    csvColumns = listOf("Date", "Memo", "Amount", "Balance"),
    failedRows = listOf(
        FailedRow(
            lineNumber = 7,
            description = "Refund",
            rawValue = "12,3,4",
            reason = "invalid_amount"
        )
    ),
)

@PreviewLightDark
@LargeTextPreview
@Composable
private fun StatementImportStartPreview() {
    SecuroTheme {
        StatementImportScreen(
            StatementImportUiState(),
            StatementImportActions(),
            onOpenHistory = {},
            onBack = {})
    }
}

@PreviewLightDark
@Composable
private fun StatementImportViewerPreview() {
    SecuroTheme {
        CompositionLocalProvider(LocalWorkspaceAccess provides WorkspaceAccess(canWrite = false)) {
            StatementImportScreen(
                StatementImportUiState(canWrite = false),
                StatementImportActions(),
                onOpenHistory = {},
                onBack = {})
        }
    }
}

@PreviewLightDark
@Composable
private fun StatementImportReviewPreview() {
    SecuroTheme {
        StatementImportScreen(
            uiState = StatementImportUiState(
                file = PickedStatement("october-statement.csv", size = 2_048),
                preview = csvPreview,
                accountId = "checking",
                accounts = previewAccounts,
                categories = previewCategories,
                review = ReviewState(excluded = setOf(2)),
            ),
            actions = StatementImportActions(),
            onOpenHistory = {},
            onBack = {},
        )
    }
}

@PreviewLightDark
@Composable
private fun StatementImportMappingPreview() {
    SecuroTheme {
        StatementImportScreen(
            uiState = StatementImportUiState(
                file = PickedStatement("export.csv", size = 512),
                preview = StatementPreview(
                    rows = emptyList(),
                    format = StatementFormat.CSV,
                    csvColumns = listOf("When", "What", "How much"),
                    parseError = "Could not find a date column",
                ),
                options = StatementOptions(columnMapping = mapOf("date" to "When")),
            ),
            actions = StatementImportActions(),
            onOpenHistory = {},
            onBack = {},
        )
    }
}

@PreviewLightDark
@Composable
private fun StatementImportDonePreview() {
    SecuroTheme {
        StatementImportScreen(
            uiState = StatementImportUiState(
                file = PickedStatement("statement.ofx", size = 4_096),
                preview = StatementPreview(previewRows, StatementFormat.OFX),
                accountId = "checking",
                accounts = previewAccounts,
                outcome = ImportOutcome(
                    imported = 2,
                    skipped = 1,
                    excluded = 0,
                    importLogId = "log-1"
                ),
            ),
            actions = StatementImportActions(),
            onOpenHistory = {},
            onBack = {},
        )
    }
}
