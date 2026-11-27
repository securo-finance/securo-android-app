package com.usesecuro.feature.categories.ui

import com.usesecuro.core.designsystem.theme.LargeTextPreview
import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.PreviewLightDark
import com.usesecuro.core.designsystem.theme.SecuroTheme
import com.usesecuro.feature.categories.repositoryapi.Category
import com.usesecuro.feature.categories.repositoryapi.CategoryGroup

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
    CategoryGroup(
        id = "old",
        name = "Old stuff",
        icon = "gift",
        color = "#6B7280",
        position = 2,
        isHidden = true
    ),
)

private val PreviewCategories = listOf(
    Category(
        id = "groceries",
        name = "Groceries",
        icon = "shopping-cart",
        color = "#22C55E",
        groupId = "essentials",
        isSystem = true,
        isHidden = false,
        treatAsTransfer = false,
        isIgnored = false
    ),
    Category(
        id = "electricity",
        name = "Electricity",
        icon = "lightbulb",
        color = "#EAB308",
        groupId = "essentials",
        isSystem = false,
        isHidden = false,
        treatAsTransfer = false,
        isIgnored = false
    ),
    Category(
        id = "internet",
        name = "Internet",
        icon = "wifi",
        color = "#0EA5E9",
        groupId = "essentials",
        isSystem = false,
        isHidden = false,
        treatAsTransfer = false,
        isIgnored = false
    ),
    Category(
        id = "dining",
        name = "Restaurants",
        icon = "utensils-crossed",
        color = "#F97316",
        groupId = "lifestyle",
        isSystem = false,
        isHidden = false,
        treatAsTransfer = false,
        isIgnored = false
    ),
    Category(
        id = "movies",
        name = "Movies",
        icon = "film",
        color = "#A855F7",
        groupId = "lifestyle",
        isSystem = false,
        isHidden = true,
        treatAsTransfer = false,
        isIgnored = false
    ),
    Category(
        id = "transfer",
        name = "Transfers",
        icon = "car",
        color = "#64748B",
        groupId = null,
        isSystem = true,
        isHidden = false,
        treatAsTransfer = true,
        isIgnored = false
    ),
    Category(
        id = "fees",
        name = "Taxes & Fees",
        icon = "cross",
        color = "#EF4444",
        groupId = null,
        isSystem = false,
        isHidden = false,
        treatAsTransfer = false,
        isIgnored = false
    ),
    Category(
        id = "gifts",
        name = "Gifts",
        icon = "gift",
        color = "#EC4899",
        groupId = "old",
        isSystem = false,
        isHidden = true,
        treatAsTransfer = false,
        isIgnored = true
    ),
)

@PreviewLightDark
@LargeTextPreview
@Composable
private fun CategoriesLoadedPreview() {
    SecuroTheme {
        CategoriesScreen(
            uiState = CategoriesUiState(
                sections = buildSections(PreviewCategories, PreviewGroups, showHidden = false),
                groups = PreviewGroups,
                hasHidden = true,
            ),
            onRefresh = {},
            onShowHidden = {},
            onSaveGroup = { _, _ -> },
            onSetGroupHidden = { _, _ -> },
            onDeleteGroup = {},
            onDismissError = {},
            onNavigate = {},
        )
    }
}

@PreviewLightDark
@Composable
private fun CategoriesShowingHiddenPreview() {
    SecuroTheme {
        CategoriesScreen(
            uiState = CategoriesUiState(
                sections = buildSections(PreviewCategories, PreviewGroups, showHidden = true),
                groups = PreviewGroups,
                showHidden = true,
            ),
            onRefresh = {},
            onShowHidden = {},
            onSaveGroup = { _, _ -> },
            onSetGroupHidden = { _, _ -> },
            onDeleteGroup = {},
            onDismissError = {},
            onNavigate = {},
            onBack = {},
        )
    }
}

@PreviewLightDark
@Composable
private fun CategoriesEmptyPreview() {
    SecuroTheme {
        CategoriesScreen(
            uiState = CategoriesUiState(sections = emptyList()),
            onRefresh = {},
            onShowHidden = {},
            onSaveGroup = { _, _ -> },
            onSetGroupHidden = { _, _ -> },
            onDeleteGroup = {},
            onDismissError = {},
            onNavigate = {},
        )
    }
}

@PreviewLightDark
@Composable
private fun CategoriesLoadingPreview() {
    SecuroTheme {
        CategoriesScreen(
            uiState = CategoriesUiState(),
            onRefresh = {},
            onShowHidden = {},
            onSaveGroup = { _, _ -> },
            onSetGroupHidden = { _, _ -> },
            onDeleteGroup = {},
            onDismissError = {},
            onNavigate = {},
        )
    }
}
