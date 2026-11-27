package com.usesecuro.feature.rules.ui.editor

import com.usesecuro.core.designsystem.theme.LargeTextPreview
import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.PreviewLightDark
import com.usesecuro.core.designsystem.theme.SecuroTheme
import com.usesecuro.core.model.CurrencyCode
import com.usesecuro.core.model.Money
import com.usesecuro.core.ui.account.AccountOption
import com.usesecuro.core.ui.category.CategoryOption
import com.usesecuro.core.ui.form.DropdownOption
import com.usesecuro.feature.rules.navigation.RuleFromTransaction
import com.usesecuro.feature.rules.repositoryapi.ActionOp
import com.usesecuro.feature.rules.repositoryapi.ConditionField
import com.usesecuro.feature.rules.repositoryapi.ConditionOp
import com.usesecuro.feature.rules.repositoryapi.JoinOp
import com.usesecuro.feature.rules.repositoryapi.RuleAction
import com.usesecuro.feature.rules.repositoryapi.RuleCondition
import com.usesecuro.feature.rules.repositoryapi.RuleConditionGroup
import com.usesecuro.feature.rules.repositoryapi.RulePreviewItem
import kotlinx.datetime.LocalDate
import java.math.BigDecimal

private val PreviewCategories = listOf(
    CategoryOption(
        id = "cat-transport",
        name = "Transport",
        color = "#3B82F6",
        groupName = "Everyday",
        icon = "car"
    ),
    CategoryOption(
        id = "cat-groceries",
        name = "Groceries",
        color = "#F59E0B",
        groupName = "Everyday",
        icon = "shopping-cart"
    ),
    CategoryOption(
        id = "cat-dining",
        name = "Dining out",
        color = "#F43F5E",
        groupName = "Leisure",
        icon = "utensils"
    ),
)

private val PreviewPayees =
    listOf(DropdownOption("payee-uber", "Uber"), DropdownOption("payee-lyft", "Lyft"))

private val PreviewAccounts = listOf(
    AccountOption(
        id = "acc-checking",
        name = "Checking",
        currency = "USD",
        balance = Money(BigDecimal("2450.10"), CurrencyCode("USD")),
        detail = "Chase"
    ),
    AccountOption(
        id = "acc-card",
        name = "Credit card",
        currency = "USD",
        balance = Money(BigDecimal("-640.00"), CurrencyCode("USD")),
        detail = "Amex"
    ),
)

private val PreviewExistingForm = RuleForm(
    name = "Ride sharing",
    priority = "10",
    conditionsOp = JoinOp.AND,
    conditions = listOf(
        RuleConditionGroup(
            op = JoinOp.OR,
            conditions = listOf(
                RuleCondition(
                    ConditionField.DESCRIPTION.wireName,
                    ConditionOp.CONTAINS.wireName,
                    "UBER"
                ),
                RuleCondition(
                    ConditionField.DESCRIPTION.wireName,
                    ConditionOp.CONTAINS.wireName,
                    "LYFT"
                ),
            ),
        ),
        RuleCondition(ConditionField.AMOUNT.wireName, ConditionOp.LT.wireName, "100"),
    ),
    actions = listOf(
        RuleAction(ActionOp.SET_CATEGORY.wireName, "cat-transport"),
        RuleAction(ActionOp.SET_PAYEE.wireName, "payee-uber"),
    ),
    applyToExisting = false,
)

private val PreviewSample = listOf(
    RulePreviewItem(
        id = "t1",
        date = LocalDate(2026, 9, 14),
        description = "UBER *TRIP",
        amount = BigDecimal("18.40"),
        currency = "USD",
        isIncome = false,
        currentCategoryName = null,
        newCategoryName = "Transport",
        willChange = true,
    ),
    RulePreviewItem(
        id = "t2",
        date = LocalDate(2026, 9, 9),
        description = "LYFT RIDE",
        amount = BigDecimal("23.75"),
        currency = "USD",
        isIncome = false,
        currentCategoryName = "Transport",
        newCategoryName = "Transport",
        willChange = false,
    ),
)

private val PreviewOpenPreview = PreviewState(
    isOpen = true,
    matched = 2,
    willChange = 1,
    willApply = true,
    sample = PreviewSample
)

@PreviewLightDark
@LargeTextPreview
@Composable
private fun RuleEditorScreenNewPreview() {
    SecuroTheme {
        RuleEditorScreen(
            uiState = RuleEditorUiState(
                isLoading = false,
                isNew = true,
                categories = PreviewCategories,
                payees = PreviewPayees,
                accounts = PreviewAccounts,
            ),
            actions = RuleEditorActions(),
            onBack = {},
        )
    }
}

@PreviewLightDark
@Composable
private fun RuleEditorScreenExistingPreview() {
    SecuroTheme {
        RuleEditorScreen(
            uiState = RuleEditorUiState(
                isLoading = false,
                isNew = false,
                form = PreviewExistingForm,
                categories = PreviewCategories,
                payees = PreviewPayees,
                accounts = PreviewAccounts,
                preview = PreviewOpenPreview,
            ),
            actions = RuleEditorActions(),
            onBack = {},
        )
    }
}

@PreviewLightDark
@Composable
private fun RuleEditorScreenErrorPreview() {
    SecuroTheme {
        RuleEditorScreen(
            uiState = RuleEditorUiState(
                isLoading = false,
                isNew = false,
                form = PreviewExistingForm,
                categories = PreviewCategories,
                payees = PreviewPayees,
                accounts = PreviewAccounts,
                errorDetail = "Another rule is already called \"Ride sharing\".",
            ),
            actions = RuleEditorActions(),
            onBack = {},
        )
    }
}

@PreviewLightDark
@Composable
private fun RuleEditorScreenLoadingPreview() {
    SecuroTheme {
        RuleEditorScreen(uiState = RuleEditorUiState(), actions = RuleEditorActions(), onBack = {})
    }
}

@PreviewLightDark
@Composable
private fun RuleEditorScreenFromTransactionPreview() {
    SecuroTheme {
        RuleEditorScreen(
            uiState = RuleEditorUiState(
                isLoading = false,
                isNew = true,
                form = RuleFromTransaction(
                    description = "UBER *TRIP",
                    payeeId = "payee-uber",
                    categoryId = "cat-transport",
                    notes = "#work"
                ).toNewForm(),
                categories = PreviewCategories,
                payees = PreviewPayees,
                accounts = PreviewAccounts,
            ),
            actions = RuleEditorActions(),
            onBack = {},
        )
    }
}

@PreviewLightDark
@Composable
private fun RuleEditorScreenAlreadyMatchesPreview() {
    SecuroTheme {
        RuleEditorScreen(
            uiState = RuleEditorUiState(
                isLoading = false,
                isNew = false,
                form = PreviewExistingForm.copy(
                    applyToExisting = true,
                    overwriteExistingCategories = true
                ),
                categories = PreviewCategories,
                payees = PreviewPayees,
                accounts = PreviewAccounts,
                alreadyMatches = true,
            ),
            actions = RuleEditorActions(),
            onBack = {},
        )
    }
}
