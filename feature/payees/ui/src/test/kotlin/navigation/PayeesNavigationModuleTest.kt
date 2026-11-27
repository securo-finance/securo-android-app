package com.usesecuro.feature.payees.ui.navigation

import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.entryProvider
import com.usesecuro.core.navigation.AppNavigator
import com.usesecuro.feature.payees.navigation.PayeeDetailKey
import com.usesecuro.feature.payees.navigation.PayeeEditorKey
import com.usesecuro.feature.payees.navigation.PayeeSearchKey
import com.usesecuro.feature.payees.navigation.PayeesKey
import org.junit.Assert.assertNotNull
import org.junit.Test

/** The installer registers every payees screen, so navigating to one of its keys never fails at runtime. */
class PayeesNavigationModuleTest {
    @Test
    fun registersEveryScreen() {
        val install = PayeesNavigationModule.payeesEntries()
        val provider = entryProvider<NavKey> { install(NoNavigation) }
        listOf<NavKey>(
            PayeesKey,
            PayeeDetailKey("p1"),
            PayeeEditorKey(),
            PayeeSearchKey,
        // The provider throws for a key nobody registered.
        ).forEach { key -> assertNotNull(provider(key)) }
    }

    private object NoNavigation : AppNavigator {
        override fun navigate(key: NavKey) = Unit

        override fun back() = Unit
    }
}
