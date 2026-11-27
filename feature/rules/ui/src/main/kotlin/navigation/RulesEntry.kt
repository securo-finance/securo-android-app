package com.usesecuro.feature.rules.ui.navigation

import androidx.navigation3.runtime.EntryProviderScope
import androidx.navigation3.runtime.NavKey
import com.usesecuro.feature.rules.navigation.MatchRuleEditorKey
import com.usesecuro.feature.rules.navigation.RuleEditorKey
import com.usesecuro.feature.rules.navigation.RuleSearchKey
import com.usesecuro.feature.rules.navigation.RulesKey
import com.usesecuro.feature.rules.ui.RulesRoute
import com.usesecuro.feature.rules.ui.editor.RuleEditorRoute
import com.usesecuro.feature.rules.ui.matching.editor.MatchRuleEditorRoute
import com.usesecuro.feature.rules.ui.search.RuleSearchRoute

/**
 * Registers the rule screens. The app owns the back stack, so this feature asks it to
 * [navigate] to a key or go [back].
 */
internal fun EntryProviderScope<NavKey>.rulesEntry(
    navigate: (NavKey) -> Unit,
    back: () -> Unit,
) {
    entry<RulesKey> {
        RulesRoute(onNavigate = navigate, onBack = back)
    }
    entry<RuleSearchKey> {
        RuleSearchRoute(onOpenRule = { id -> navigate(RuleEditorKey(id)) }, onBack = back)
    }
    entry<RuleEditorKey> { key ->
        RuleEditorRoute(ruleId = key.ruleId, onDone = back, onBack = back, fromTransaction = key.fromTransaction)
    }
    entry<MatchRuleEditorKey> { key ->
        MatchRuleEditorRoute(node = key.node, ruleId = key.ruleId, onDone = back, onBack = back)
    }
}
