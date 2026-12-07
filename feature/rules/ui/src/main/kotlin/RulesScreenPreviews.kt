package com.usesecuro.feature.rules.ui

import com.usesecuro.core.designsystem.theme.LargeTextPreview
import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.PreviewLightDark
import com.usesecuro.core.designsystem.theme.SecuroTheme
import com.usesecuro.feature.categories.repositoryapi.Category
import com.usesecuro.feature.rules.repositoryapi.ActionOp
import com.usesecuro.feature.rules.repositoryapi.AmountCondition
import com.usesecuro.feature.rules.repositoryapi.ConditionField
import com.usesecuro.feature.rules.repositoryapi.ConditionOp
import com.usesecuro.feature.rules.repositoryapi.JoinOp
import com.usesecuro.feature.rules.repositoryapi.MatchConditions
import com.usesecuro.feature.rules.repositoryapi.MatchRule
import com.usesecuro.feature.rules.repositoryapi.MatchingNodes
import com.usesecuro.feature.rules.repositoryapi.MatchingSet
import com.usesecuro.feature.rules.repositoryapi.Rule
import com.usesecuro.feature.rules.repositoryapi.RuleAction
import com.usesecuro.feature.rules.repositoryapi.RuleCondition
import com.usesecuro.feature.rules.repositoryapi.RuleConditionGroup
import com.usesecuro.feature.rules.ui.matching.MatchingUiState

private val PreviewTransport = Category(
    id = "cat-transport", name = "Transport", icon = "car", color = "#3B82F6", groupId = null,
    isSystem = false, isHidden = false, treatAsTransfer = false, isIgnored = false,
)

private val PreviewGroceries = Category(
    id = "cat-groceries",
    name = "Groceries",
    icon = "shopping-cart",
    color = "#F59E0B",
    groupId = null,
    isSystem = false,
    isHidden = false,
    treatAsTransfer = false,
    isIgnored = false,
)

private val PreviewRuleNames = RuleNames(
    categories = mapOf(
        PreviewTransport.id to PreviewTransport,
        PreviewGroceries.id to PreviewGroceries
    ),
    payees = mapOf("payee-uber" to "Uber"),
    accounts = mapOf("acc-checking" to "Checking"),
)

private val PreviewRules = listOf(
    Rule(
        id = "rule-rides",
        name = "Ride sharing",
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
                        "99POP"
                    ),
                ),
            ),
        ),
        actions = listOf(RuleAction(ActionOp.SET_CATEGORY.wireName, PreviewTransport.id)),
        priority = 10,
        isActive = true,
    ),
    Rule(
        id = "rule-market",
        name = "Supermarket",
        conditionsOp = JoinOp.AND,
        conditions = listOf(
            RuleCondition(
                ConditionField.DESCRIPTION.wireName,
                ConditionOp.STARTS_WITH.wireName,
                "WHOLE FOODS"
            ),
            RuleCondition(ConditionField.AMOUNT.wireName, ConditionOp.GT.wireName, "20"),
        ),
        actions = listOf(
            RuleAction(ActionOp.SET_CATEGORY.wireName, PreviewGroceries.id),
            RuleAction(ActionOp.APPEND_NOTES.wireName, "Weekly shop"),
        ),
        priority = 20,
        isActive = true,
    ),
    Rule(
        id = "rule-ignore",
        name = "Internal moves",
        conditionsOp = JoinOp.OR,
        conditions = listOf(
            RuleCondition(
                ConditionField.DESCRIPTION.wireName,
                ConditionOp.CONTAINS.wireName,
                "TRANSFER"
            )
        ),
        actions = listOf(RuleAction(ActionOp.IGNORE.wireName, null)),
        priority = 30,
        isActive = false,
    ),
)

private val PreviewMatching = MatchingUiState(
    sets = listOf(
        MatchingSet(
            node = MatchingNodes.TRANSFER,
            active = true,
            rules = listOf(
                MatchRule(
                    id = "exact_amount_nearby",
                    node = MatchingNodes.TRANSFER,
                    name = null,
                    origin = "default",
                    customised = false,
                    enabled = true,
                    outcome = "link",
                    trigger = "money_arrives",
                    conditions = MatchConditions(
                        amount = AmountCondition(),
                        beforeDays = 3,
                        afterDays = 3,
                        differentAccount = true
                    ),
                    position = 0,
                ),
                MatchRule(
                    id = "custom_card_payment",
                    node = MatchingNodes.TRANSFER,
                    name = "Card payment",
                    origin = "custom",
                    customised = true,
                    enabled = true,
                    outcome = "suggest",
                    trigger = "money_arrives",
                    conditions = MatchConditions(
                        accountTypes = listOf("credit_card"),
                        textContains = listOf("PAYMENT")
                    ),
                    position = 1,
                ),
            ),
            discarded = emptyList(),
        ),
    ),
    suggestions = emptyList(),
    events = emptyList(),
)

@PreviewLightDark
@LargeTextPreview
@Composable
private fun RulesScreenLoadedPreview() {
    SecuroTheme {
        RulesScreen(
            uiState = RulesUiState(
                rules = PreviewRules,
                all = PreviewRules,
                names = PreviewRuleNames
            ),
            actions = RulesActions(),
            onNavigate = {},
            onBack = {},
            matching = PreviewMatching,
        )
    }
}

@PreviewLightDark
@Composable
private fun RulesScreenEmptyPreview() {
    SecuroTheme {
        RulesScreen(
            uiState = RulesUiState(rules = emptyList()),
            actions = RulesActions(),
            onNavigate = {},
            onBack = {},
            matching = MatchingUiState(
                sets = emptyList(),
                suggestions = emptyList(),
                events = emptyList()
            ),
        )
    }
}

@PreviewLightDark
@Composable
private fun RulesScreenNoMatchPreview() {
    SecuroTheme {
        RulesScreen(
            uiState = RulesUiState(
                rules = emptyList(),
                names = PreviewRuleNames,
                filters = RuleFilters(action = ActionOp.SET_CATEGORY, categoryId = PreviewGroceries.id),
            ),
            actions = RulesActions(),
            onNavigate = {},
            onBack = {},
        )
    }
}

@PreviewLightDark
@Composable
private fun RulesScreenLoadingPreview() {
    SecuroTheme {
        RulesScreen(
            uiState = RulesUiState(),
            actions = RulesActions(),
            onNavigate = {},
            onBack = {})
    }
}
