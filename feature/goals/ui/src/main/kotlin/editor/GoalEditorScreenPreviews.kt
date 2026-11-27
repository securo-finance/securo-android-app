package com.usesecuro.feature.goals.ui.editor

import com.usesecuro.core.designsystem.theme.LargeTextPreview
import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.PreviewLightDark
import com.usesecuro.core.designsystem.theme.SecuroTheme
import com.usesecuro.core.model.CurrencyCode
import com.usesecuro.core.model.Money
import com.usesecuro.core.ui.account.AccountOption
import com.usesecuro.feature.goals.repositoryapi.GoalTracking
import java.math.BigDecimal
import kotlinx.datetime.LocalDate

private val PreviewAccounts = listOf(
    AccountOption(
        id = "checking",
        name = "Checking",
        currency = "USD",
        balance = Money(BigDecimal("3250.40"), CurrencyCode("USD")),
        detail = "Chase"
    ),
    AccountOption(
        id = "savings",
        name = "High-yield savings",
        currency = "USD",
        balance = Money(BigDecimal("12800.00"), CurrencyCode("USD")),
        detail = "Ally"
    ),
)

private val PreviewWallets =
    listOf(LinkOption("retirement", "Retirement"), LinkOption("crypto", "Crypto"))

@PreviewLightDark
@LargeTextPreview
@Composable
private fun GoalEditorNewPreview() {
    SecuroTheme {
        GoalEditorScreen(
            uiState = GoalEditorUiState(
                isLoading = false,
                isNew = true,
                accounts = PreviewAccounts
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
private fun GoalEditorEditManualPreview() {
    SecuroTheme {
        GoalEditorScreen(
            uiState = GoalEditorUiState(
                isLoading = false,
                isNew = false,
                form = GoalForm(
                    name = "Trip to Japan",
                    target = "6000.00",
                    currency = "USD",
                    targetDate = LocalDate(2027, 4, 1),
                    tracking = GoalTracking.MANUAL,
                    current = "2150.00",
                    icon = "plane",
                    color = "#F97316",
                ),
                accounts = PreviewAccounts,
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
private fun GoalEditorAccountTrackingPreview() {
    SecuroTheme {
        GoalEditorScreen(
            uiState = GoalEditorUiState(
                isLoading = false,
                isNew = false,
                form = GoalForm(
                    name = "Emergency fund",
                    target = "15000.00",
                    tracking = GoalTracking.ACCOUNT,
                    accountId = "savings",
                    icon = "shield",
                    color = "#10B981",
                ),
                accounts = PreviewAccounts,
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
private fun GoalEditorWalletTrackingPreview() {
    SecuroTheme {
        GoalEditorScreen(
            uiState = GoalEditorUiState(
                isLoading = false,
                isNew = true,
                form = GoalForm(
                    name = "Retire early",
                    target = "500000.00",
                    tracking = GoalTracking.ASSET_GROUP,
                    assetGroupId = "retirement",
                    icon = "piggy-bank"
                ),
                wallets = PreviewWallets,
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
private fun GoalEditorErrorsPreview() {
    SecuroTheme {
        GoalEditorScreen(
            uiState = GoalEditorUiState(
                isLoading = false,
                isNew = true,
                form = GoalForm(name = "", target = "abc", tracking = GoalTracking.ASSET),
                errors = setOf(GoalFormError.NAME_REQUIRED, GoalFormError.INVALID_TARGET),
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
private fun GoalEditorLoadingPreview() {
    SecuroTheme {
        GoalEditorScreen(
            uiState = GoalEditorUiState(),
            onFormChange = {},
            onSave = {},
            onDelete = {},
            onBack = {},
        )
    }
}
