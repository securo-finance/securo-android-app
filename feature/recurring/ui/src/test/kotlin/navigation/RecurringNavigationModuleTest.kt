package com.usesecuro.feature.recurring.ui.navigation

import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.entryProvider
import com.usesecuro.core.navigation.AppNavigator
import com.usesecuro.feature.recurring.navigation.RecurringEditorKey
import com.usesecuro.feature.recurring.navigation.RecurringKey
import org.junit.Assert.assertNotNull
import org.junit.Test

/** The installer registers every recurring screen, so navigating to one of its keys never fails at runtime. */
class RecurringNavigationModuleTest {
    @Test
    fun registersEveryScreen() {
        val install = RecurringNavigationModule.recurringEntries()
        val provider = entryProvider<NavKey> { install(NoNavigation) }
        listOf<NavKey>(
            RecurringKey,
            RecurringEditorKey(),
        // The provider throws for a key nobody registered.
        ).forEach { key -> assertNotNull(provider(key)) }
    }

    private object NoNavigation : AppNavigator {
        override fun navigate(key: NavKey) = Unit

        override fun back() = Unit
    }
}
