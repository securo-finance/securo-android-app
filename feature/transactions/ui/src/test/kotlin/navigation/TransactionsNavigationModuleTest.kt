package com.usesecuro.feature.transactions.ui.navigation

import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.entryProvider
import com.usesecuro.core.navigation.AppNavigator
import com.usesecuro.feature.transactions.navigation.TransactionEditorKey
import com.usesecuro.feature.transactions.navigation.TransactionSearchKey
import com.usesecuro.feature.transactions.navigation.TransactionsFilterKey
import com.usesecuro.feature.transactions.navigation.TransactionsKey
import org.junit.Assert.assertNotNull
import org.junit.Test

/** The installer registers every transactions screen, so navigating to one of its keys never fails at runtime. */
class TransactionsNavigationModuleTest {
    @Test
    fun registersEveryScreen() {
        val install = TransactionsNavigationModule.transactionsEntries()
        val provider = entryProvider<NavKey> { install(NoNavigation) }
        listOf<NavKey>(
            TransactionsKey,
            TransactionsFilterKey(month = "2026-09"),
            TransactionSearchKey,
            TransactionEditorKey(),
        // The provider throws for a key nobody registered.
        ).forEach { key -> assertNotNull(provider(key)) }
    }

    private object NoNavigation : AppNavigator {
        override fun navigate(key: NavKey) = Unit

        override fun back() = Unit
    }
}
