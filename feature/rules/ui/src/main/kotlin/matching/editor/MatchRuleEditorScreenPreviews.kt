package com.usesecuro.feature.rules.ui.matching.editor

import com.usesecuro.core.designsystem.theme.LargeTextPreview
import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.PreviewLightDark
import com.usesecuro.core.designsystem.theme.SecuroTheme
import com.usesecuro.feature.rules.repositoryapi.AmountCondition
import com.usesecuro.feature.rules.repositoryapi.MatchConditions
import com.usesecuro.feature.rules.repositoryapi.MatchRule
import com.usesecuro.feature.rules.repositoryapi.MatchingNodes

private val PreviewAccounts = listOf(
    PickOption("acc-checking", "Checking"),
    PickOption("acc-savings", "Savings"),
    PickOption("acc-card", "Credit card"),
)

private val PreviewPayees =
    listOf(PickOption("payee-landlord", "Landlord"), PickOption("payee-acme", "Acme Inc."))

private val PreviewShippedRule = MatchRule(
    id = "exact_amount_nearby",
    node = MatchingNodes.TRANSFER,
    name = null,
    origin = "default",
    customised = true,
    enabled = true,
    outcome = OUTCOME_LINK,
    trigger = "money_arrives",
    conditions = MatchConditions(
        amount = AmountCondition(),
        beforeDays = 3,
        afterDays = 3,
        differentAccount = true,
        accountTypes = listOf("checking", "savings"),
    ),
    position = 0,
)

private val PreviewCustomRule = MatchRule(
    id = "custom_rent",
    node = MatchingNodes.RECURRING,
    name = "Rent within 2%",
    origin = "custom",
    customised = true,
    enabled = true,
    outcome = OUTCOME_SUGGEST,
    trigger = "money_arrives",
    conditions = MatchConditions(
        counterparty = "same_payee",
        amount = AmountCondition(match = "tolerance", percent = "2"),
        beforeDays = 5,
        afterDays = 10,
        accounts = listOf("acc-checking"),
        payees = listOf("payee-landlord"),
        direction = "debit",
        textContains = listOf("RENT"),
    ),
    position = 2,
)

@PreviewLightDark
@LargeTextPreview
@Composable
private fun MatchRuleEditorScreenNewPreview() {
    SecuroTheme {
        MatchRuleEditorScreen(
            uiState = MatchEditorUiState(
                isLoading = false,
                node = MatchingNodes.RECURRING,
                form = MatchForm.blank(MatchingNodes.RECURRING),
                accounts = PreviewAccounts,
                payees = PreviewPayees,
            ),
            onFormChange = {},
            onSave = {},
            onRestore = {},
            onDelete = {},
            onBack = {},
        )
    }
}

@PreviewLightDark
@Composable
private fun MatchRuleEditorScreenShippedPreview() {
    SecuroTheme {
        MatchRuleEditorScreen(
            uiState = MatchEditorUiState(
                isLoading = false,
                node = MatchingNodes.TRANSFER,
                rule = PreviewShippedRule,
                form = MatchForm.of(PreviewShippedRule),
                accounts = PreviewAccounts,
                payees = PreviewPayees,
            ),
            onFormChange = {},
            onSave = {},
            onRestore = {},
            onDelete = {},
            onBack = {},
        )
    }
}

@PreviewLightDark
@Composable
private fun MatchRuleEditorScreenCustomPreview() {
    SecuroTheme {
        MatchRuleEditorScreen(
            uiState = MatchEditorUiState(
                isLoading = false,
                node = MatchingNodes.RECURRING,
                rule = PreviewCustomRule,
                form = MatchForm.of(PreviewCustomRule),
                accounts = PreviewAccounts,
                payees = PreviewPayees,
                errorDetail = "Securo refused this rule.",
            ),
            onFormChange = {},
            onSave = {},
            onRestore = {},
            onDelete = {},
            onBack = {},
        )
    }
}

@PreviewLightDark
@Composable
private fun MatchRuleEditorScreenLoadingPreview() {
    SecuroTheme {
        MatchRuleEditorScreen(
            uiState = MatchEditorUiState(node = MatchingNodes.TRANSFER),
            onFormChange = {},
            onSave = {},
            onRestore = {},
            onDelete = {},
            onBack = {},
        )
    }
}
