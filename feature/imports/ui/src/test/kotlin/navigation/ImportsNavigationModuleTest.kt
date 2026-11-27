package com.usesecuro.feature.imports.ui.navigation

import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.entryProvider
import com.usesecuro.core.navigation.AppNavigator
import com.usesecuro.feature.imports.navigation.ImportHistoryKey
import com.usesecuro.feature.imports.navigation.StatementImportKey
import org.junit.Assert.assertNotNull
import org.junit.Test

/** The installer registers every import screen, so navigating to one of its keys never fails at runtime. */
class ImportsNavigationModuleTest {
    @Test
    fun registersEveryScreen() {
        val install = ImportsNavigationModule.importsEntries()
        val provider = entryProvider<NavKey> { install(NoNavigation) }
        listOf<NavKey>(
            StatementImportKey(),
            StatementImportKey(accountId = "acc-1"),
            ImportHistoryKey,
        // The provider throws for a key nobody registered.
        ).forEach { key -> assertNotNull(provider(key)) }
    }

    private object NoNavigation : AppNavigator {
        override fun navigate(key: NavKey) = Unit

        override fun back() = Unit
    }
}
