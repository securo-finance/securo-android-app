package com.usesecuro.feature.rules.ui.navigation

import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.entryProvider
import com.usesecuro.core.navigation.AppNavigator
import com.usesecuro.feature.rules.navigation.MatchRuleEditorKey
import com.usesecuro.feature.rules.navigation.RuleEditorKey
import com.usesecuro.feature.rules.navigation.RuleFromTransaction
import com.usesecuro.feature.rules.navigation.RuleSearchKey
import com.usesecuro.feature.rules.navigation.RulesKey
import org.junit.Assert.assertNotNull
import org.junit.Test

/** The installer registers every rules screen, so navigating to one of its keys never fails at runtime. */
class RulesNavigationModuleTest {
    @Test
    fun registersEveryScreen() {
        val install = RulesNavigationModule.rulesEntries()
        val provider = entryProvider<NavKey> { install(NoNavigation) }
        listOf<NavKey>(
            RulesKey,
            RuleSearchKey,
            RuleEditorKey(),
            RuleEditorKey(ruleId = "rule", fromTransaction = RuleFromTransaction(description = "UBER")),
            MatchRuleEditorKey(node = "reconciliation.match_transfer"),
        // The provider throws for a key nobody registered.
        ).forEach { key -> assertNotNull(provider(key)) }
    }

    private object NoNavigation : AppNavigator {
        override fun navigate(key: NavKey) = Unit

        override fun back() = Unit
    }
}
