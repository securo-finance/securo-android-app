package com.usesecuro.feature.rules.ui.search

import com.usesecuro.core.designsystem.theme.LargeTextPreview
import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.PreviewLightDark
import com.usesecuro.core.designsystem.theme.SecuroTheme
import com.usesecuro.feature.categories.repositoryapi.Category
import com.usesecuro.feature.rules.repositoryapi.ActionOp
import com.usesecuro.feature.rules.repositoryapi.ConditionField
import com.usesecuro.feature.rules.repositoryapi.ConditionOp
import com.usesecuro.feature.rules.repositoryapi.JoinOp
import com.usesecuro.feature.rules.repositoryapi.Rule
import com.usesecuro.feature.rules.repositoryapi.RuleAction
import com.usesecuro.feature.rules.repositoryapi.RuleCondition
import com.usesecuro.feature.rules.ui.RuleNames

private val PreviewTransport = Category(
    id = "cat-transport", name = "Transport", icon = "car", color = "#3B82F6", groupId = null,
    isSystem = false, isHidden = false, treatAsTransfer = false, isIgnored = false,
)

private val PreviewNames = RuleNames(categories = mapOf(PreviewTransport.id to PreviewTransport))

private val PreviewMatches = listOf(
    Rule(
        id = "rule-uber",
        name = "Uber rides",
        conditionsOp = JoinOp.AND,
        conditions = listOf(
            RuleCondition(
                ConditionField.DESCRIPTION.wireName,
                ConditionOp.CONTAINS.wireName,
                "UBER"
            )
        ),
        actions = listOf(RuleAction(ActionOp.SET_CATEGORY.wireName, PreviewTransport.id)),
        priority = 10,
        isActive = true,
    ),
    Rule(
        id = "rule-uber-eats",
        name = "Uber Eats",
        conditionsOp = JoinOp.AND,
        conditions = listOf(
            RuleCondition(
                ConditionField.DESCRIPTION.wireName,
                ConditionOp.STARTS_WITH.wireName,
                "UBER EATS"
            )
        ),
        actions = listOf(RuleAction(ActionOp.SET_DESCRIPTION.wireName, "Uber Eats delivery")),
        priority = 5,
        isActive = false,
    ),
)

private const val PreviewRuleCount = 12

@PreviewLightDark
@LargeTextPreview
@Composable
private fun RuleSearchScreenResultsPreview() {
    SecuroTheme {
        RuleSearchScreen(
            query = "uber",
            results = RuleSearchResults(PreviewMatches, PreviewNames, total = PreviewRuleCount),
            onQueryChange = {},
            onOpenRule = {},
            onBack = {},
        )
    }
}

@PreviewLightDark
@Composable
private fun RuleSearchScreenNoMatchPreview() {
    SecuroTheme {
        RuleSearchScreen(
            query = "netflix",
            results = RuleSearchResults(emptyList(), PreviewNames, total = PreviewRuleCount),
            onQueryChange = {},
            onOpenRule = {},
            onBack = {},
        )
    }
}

@PreviewLightDark
@Composable
private fun RuleSearchScreenNoRulesPreview() {
    SecuroTheme {
        RuleSearchScreen(
            query = "",
            results = RuleSearchResults(emptyList(), RuleNames(), total = 0),
            onQueryChange = {},
            onOpenRule = {},
            onBack = {},
        )
    }
}

@PreviewLightDark
@Composable
private fun RuleSearchScreenLoadingPreview() {
    SecuroTheme {
        RuleSearchScreen(
            query = "",
            results = null,
            onQueryChange = {},
            onOpenRule = {},
            onBack = {})
    }
}
