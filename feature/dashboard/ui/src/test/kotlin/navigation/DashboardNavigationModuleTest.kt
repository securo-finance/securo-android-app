package com.usesecuro.feature.dashboard.ui.navigation

import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.entryProvider
import com.usesecuro.core.navigation.AppNavigator
import com.usesecuro.feature.dashboard.navigation.DashboardChartKey
import com.usesecuro.feature.dashboard.navigation.DashboardKey
import org.junit.Assert.assertNotNull
import org.junit.Test

/** The installer registers every dashboard screen, so navigating to one of its keys never fails at runtime. */
class DashboardNavigationModuleTest {
    @Test
    fun registersEveryScreen() {
        val install = DashboardNavigationModule.dashboardEntries()
        val provider = entryProvider<NavKey> { install(NoNavigation) }
        listOf<NavKey>(
            DashboardKey,
            DashboardChartKey(month = "2026-09"),
        // The provider throws for a key nobody registered.
        ).forEach { key -> assertNotNull(provider(key)) }
    }

    private object NoNavigation : AppNavigator {
        override fun navigate(key: NavKey) = Unit

        override fun back() = Unit
    }
}
