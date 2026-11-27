package com.usesecuro.feature.accounts.ui.navigation

import com.usesecuro.feature.accounts.navigation.LoanBalanceKey
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.entryProvider
import com.usesecuro.core.navigation.AppNavigator
import com.usesecuro.feature.accounts.navigation.AccountDetailKey
import com.usesecuro.feature.accounts.navigation.AccountEditorKey
import com.usesecuro.feature.accounts.navigation.AccountsKey
import org.junit.Assert.assertNotNull
import org.junit.Test

/** The installer registers every accounts screen, so navigating to one of its keys never fails at runtime. */
class AccountsNavigationModuleTest {
    @Test
    fun registersEveryScreen() {
        val install = AccountsNavigationModule.accountsEntries()
        val provider = entryProvider<NavKey> { install(NoNavigation) }
        listOf<NavKey>(
            AccountsKey,
            AccountDetailKey("a1"),
            LoanBalanceKey("a1"),
            AccountEditorKey(),
            // The provider throws for a key nobody registered.
        ).forEach { key -> assertNotNull(provider(key)) }
    }

    private object NoNavigation : AppNavigator {
        override fun navigate(key: NavKey) = Unit

        override fun back() = Unit
    }
}
