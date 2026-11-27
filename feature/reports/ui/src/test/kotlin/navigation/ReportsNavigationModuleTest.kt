package com.usesecuro.feature.reports.ui.navigation

import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.entryProvider
import com.usesecuro.core.navigation.AppNavigator
import com.usesecuro.feature.reports.navigation.ReportsKey
import org.junit.Assert.assertNotNull
import org.junit.Test

/** The installer registers every reports screen, so navigating to one of its keys never fails at runtime. */
class ReportsNavigationModuleTest {
    @Test
    fun registersEveryScreen() {
        val install = ReportsNavigationModule.reportsEntries()
        val provider = entryProvider<NavKey> { install(NoNavigation) }
        listOf<NavKey>(
            ReportsKey,
        // The provider throws for a key nobody registered.
        ).forEach { key -> assertNotNull(provider(key)) }
    }

    private object NoNavigation : AppNavigator {
        override fun navigate(key: NavKey) = Unit

        override fun back() = Unit
    }
}
