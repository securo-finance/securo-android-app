package com.usesecuro.feature.transactions.ui.editor

import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.PreviewLightDark
import com.usesecuro.core.designsystem.theme.SecuroTheme

@PreviewLightDark
@Composable
private fun AddToRuleContentPreview() {
    SecuroTheme {
        Surface {
            AddToRuleContent(
                uiState = AddToRuleUiState(
                    isLoading = false,
                    groups = listOf(
                        RuleChoiceGroup(
                            categoryName = "Transport",
                            groupName = "Everyday",
                            rules = listOf(RuleChoice("uber", "Ride sharing", "UBER, LYFT"), RuleChoice("fuel", "Fuel", "SHELL")),
                        ),
                        RuleChoiceGroup(categoryName = "Groceries", groupName = null, rules = listOf(RuleChoice("market", "Supermarket", "WALMART"))),
                    ),
                ),
                onPick = {},
            )
        }
    }
}

@PreviewLightDark
@Composable
private fun AddToRuleContentEmptyPreview() {
    SecuroTheme {
        Surface {
            AddToRuleContent(uiState = AddToRuleUiState(isLoading = false), onPick = {})
        }
    }
}
