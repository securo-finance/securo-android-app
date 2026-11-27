package com.usesecuro.feature.budgets.ui.navigation

import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.entryProvider
import com.usesecuro.core.navigation.AppNavigator
import com.usesecuro.feature.budgets.navigation.BudgetEditorKey
import com.usesecuro.feature.budgets.navigation.BudgetsKey
import org.junit.Assert.assertNotNull
import org.junit.Test

/** The installer registers every budgets screen, so navigating to one of its keys never fails at runtime. */
class BudgetsNavigationModuleTest {
    @Test
    fun registersEveryScreen() {
        val install = BudgetsNavigationModule.budgetsEntries()
        val provider = entryProvider<NavKey> { install(NoNavigation) }
        listOf<NavKey>(
            BudgetsKey,
            BudgetEditorKey(month = "2026-09"),
        // The provider throws for a key nobody registered.
        ).forEach { key -> assertNotNull(provider(key)) }
    }

    private object NoNavigation : AppNavigator {
        override fun navigate(key: NavKey) = Unit

        override fun back() = Unit
    }
}
