package com.usesecuro.feature.categories.ui.editor

import com.usesecuro.core.designsystem.theme.LargeTextPreview
import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.PreviewLightDark
import com.usesecuro.core.designsystem.theme.SecuroTheme
import com.usesecuro.feature.categories.repositoryapi.CategoriesError
import com.usesecuro.feature.categories.repositoryapi.Category
import com.usesecuro.feature.categories.repositoryapi.CategoryGroup
import com.usesecuro.feature.categories.repositoryapi.CategoryUsage
import com.usesecuro.core.ui.category.CategoryOption

private val PreviewGroups = listOf(
    CategoryGroup(
        id = "essentials",
        name = "Essentials",
        icon = "house",
        color = "#22C55E",
        position = 0,
        isHidden = false,
        isSystem = true
    ),
    CategoryGroup(
        id = "lifestyle",
        name = "Lifestyle",
        icon = "party-popper",
        color = "#F97316",
        position = 1,
        isHidden = false
    ),
)

private val PreviewCategory = Category(
    id = "dining",
    name = "Restaurants",
    icon = "utensils-crossed",
    color = "#F97316",
    groupId = "lifestyle",
    isSystem = false,
    isHidden = false,
    treatAsTransfer = false,
    isIgnored = false,
)

private val PreviewSystemCategory = Category(
    id = "groceries",
    name = "Groceries",
    icon = "shopping-cart",
    color = "#22C55E",
    groupId = "essentials",
    isSystem = true,
    isHidden = false,
    treatAsTransfer = false,
    isIgnored = false,
)

@PreviewLightDark
@LargeTextPreview
@Composable
private fun CategoryEditorNewPreview() {
    SecuroTheme {
        CategoryEditorScreen(
            uiState = CategoryEditorUiState(
                isLoading = false,
                isNew = true,
                groups = PreviewGroups
            ),
            onFormChange = {},
            onSave = {},
            onConfirmRules = {},
            deleteActions = DeleteActions.None,
            onBack = {},
        )
    }
}

@PreviewLightDark
@Composable
private fun CategoryEditorEditPreview() {
    SecuroTheme {
        CategoryEditorScreen(
            uiState = CategoryEditorUiState(
                isLoading = false,
                isNew = false,
                form = CategoryForm(
                    name = "Restaurants",
                    icon = "utensils-crossed",
                    color = "#F97316",
                    groupId = "lifestyle"
                ),
                groups = PreviewGroups,
                category = PreviewCategory,
            ),
            onFormChange = {},
            onSave = {},
            onConfirmRules = {},
            deleteActions = DeleteActions.None,
            onBack = {},
        )
    }
}

@PreviewLightDark
@Composable
private fun CategoryEditorSystemPreview() {
    SecuroTheme {
        CategoryEditorScreen(
            uiState = CategoryEditorUiState(
                isLoading = false,
                isNew = false,
                form = CategoryForm(
                    name = "Groceries",
                    icon = "shopping-cart",
                    color = "#22C55E",
                    groupId = "essentials",
                    isHidden = true
                ),
                groups = PreviewGroups,
                category = PreviewSystemCategory,
            ),
            onFormChange = {},
            onSave = {},
            onConfirmRules = {},
            deleteActions = DeleteActions.None,
            onBack = {},
        )
    }
}

@PreviewLightDark
@Composable
private fun CategoryEditorErrorPreview() {
    SecuroTheme {
        CategoryEditorScreen(
            uiState = CategoryEditorUiState(
                isLoading = false,
                isNew = false,
                form = CategoryForm(
                    name = "",
                    icon = "utensils-crossed",
                    color = "#F97316",
                    groupId = "lifestyle"
                ),
                groups = PreviewGroups,
                category = PreviewCategory,
                nameMissing = true,
                error = CategoriesError.OFFLINE,
            ),
            onFormChange = {},
            onSave = {},
            onConfirmRules = {},
            deleteActions = DeleteActions.None,
            onBack = {},
        )
    }
}

@PreviewLightDark
@Composable
private fun CategoryEditorRulesToConfirmPreview() {
    SecuroTheme {
        CategoryEditorScreen(
            uiState = CategoryEditorUiState(
                isLoading = false,
                isNew = false,
                form = CategoryForm(
                    name = "Restaurants",
                    icon = "utensils-crossed",
                    color = "#F97316",
                    groupId = "lifestyle",
                    isHidden = true
                ),
                groups = PreviewGroups,
                category = PreviewCategory,
                rulesToConfirm = listOf("Uber Eats", "Food delivery"),
            ),
            onFormChange = {},
            onSave = {},
            onConfirmRules = {},
            deleteActions = DeleteActions.None,
            onBack = {},
        )
    }
}

@PreviewLightDark
@Composable
private fun CategoryEditorLoadingPreview() {
    SecuroTheme {
        CategoryEditorScreen(
            uiState = CategoryEditorUiState(),
            onFormChange = {},
            onSave = {},
            onConfirmRules = {},
            deleteActions = DeleteActions.None,
            onBack = {},
        )
    }
}

@PreviewLightDark
@Composable
private fun CategoryEditorDeleteInUsePreview() {
    SecuroTheme {
        CategoryEditorScreen(
            uiState = CategoryEditorUiState(
                isLoading = false,
                isNew = false,
                form = CategoryForm(
                    name = "Groceries",
                    icon = "shopping-cart",
                    color = "#22C55E",
                    groupId = "essentials"
                ),
                groups = PreviewGroups,
                category = PreviewSystemCategory,
                deleteCheck = DeleteCheck(
                    usage = CategoryUsage(
                        transactions = 128,
                        budgets = 3,
                        recurring = 1,
                        rules = listOf("Supermarket")
                    ),
                    targets = PreviewTargets,
                    moveTo = "dining",
                ),
            ),
            onFormChange = {},
            onSave = {},
            onConfirmRules = {},
            deleteActions = DeleteActions.None,
            onBack = {},
        )
    }
}

@PreviewLightDark
@Composable
private fun CategoryEditorDeleteUnusedPreview() {
    SecuroTheme {
        CategoryEditorScreen(
            uiState = CategoryEditorUiState(
                isLoading = false,
                isNew = false,
                form = CategoryForm(
                    name = "Restaurants",
                    icon = "utensils-crossed",
                    color = "#F97316",
                    groupId = "lifestyle"
                ),
                groups = PreviewGroups,
                category = PreviewCategory,
                deleteCheck = DeleteCheck(usage = CategoryUsage()),
            ),
            onFormChange = {},
            onSave = {},
            onConfirmRules = {},
            deleteActions = DeleteActions.None,
            onBack = {},
        )
    }
}

private val PreviewTargets = listOf(
    CategoryOption(
        id = "dining",
        name = "Restaurants",
        color = "#F97316",
        groupName = "Lifestyle",
        icon = "utensils-crossed"
    ),
    CategoryOption(
        id = "utilities",
        name = "Electricity",
        color = "#EAB308",
        groupName = "Essentials",
        icon = "lightbulb"
    ),
)
