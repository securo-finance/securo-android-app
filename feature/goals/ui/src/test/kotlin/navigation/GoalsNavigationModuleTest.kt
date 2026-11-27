package com.usesecuro.feature.goals.ui.navigation

import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.entryProvider
import com.usesecuro.core.navigation.AppNavigator
import com.usesecuro.feature.goals.navigation.GoalEditorKey
import com.usesecuro.feature.goals.navigation.GoalsKey
import org.junit.Assert.assertNotNull
import org.junit.Test

/** The installer registers every goals screen, so navigating to one of its keys never fails at runtime. */
class GoalsNavigationModuleTest {
    @Test
    fun registersEveryScreen() {
        val install = GoalsNavigationModule.goalsEntries()
        val provider = entryProvider<NavKey> { install(NoNavigation) }
        listOf<NavKey>(
            GoalsKey,
            GoalEditorKey(),
        // The provider throws for a key nobody registered.
        ).forEach { key -> assertNotNull(provider(key)) }
    }

    private object NoNavigation : AppNavigator {
        override fun navigate(key: NavKey) = Unit

        override fun back() = Unit
    }
}
