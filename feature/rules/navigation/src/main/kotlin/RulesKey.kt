package com.usesecuro.feature.rules.navigation

import androidx.navigation3.runtime.NavKey
import kotlinx.serialization.Serializable

/** Opens the categorization rules. Other features navigate here with this key. */
@Serializable
data object RulesKey : NavKey

/**
 * Opens the rule form: a new rule when [ruleId] is `null`. With [fromTransaction], a new rule starts
 * from that transaction (Securo's "Create rule"), and an existing one gets a condition matching its
 * description (Securo's "Add to existing rule").
 */
@Serializable
data class RuleEditorKey(val ruleId: String? = null, val fromTransaction: RuleFromTransaction? = null) : NavKey

/** What a rule takes from a saved transaction: the values its conditions and actions start with. */
@Serializable
data class RuleFromTransaction(
    val description: String,
    val payeeId: String? = null,
    val categoryId: String? = null,
    /** Its `#tags` become an "append notes" action. */
    val notes: String? = null,
)

/** Opens a matching rule of the set [node] (e.g. `reconciliation.match_transfer`): a new one when [ruleId] is `null`. */
@Serializable
data class MatchRuleEditorKey(val node: String, val ruleId: String? = null) : NavKey

/** Opens the full-screen search over the categorization rules. */
@Serializable
data object RuleSearchKey : NavKey
