package com.usesecuro.feature.groups.ui.navigation

import com.usesecuro.feature.groups.navigation.GroupSearchKey
import com.usesecuro.feature.groups.navigation.SettleUpKey
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.entryProvider
import com.usesecuro.core.navigation.AppNavigator
import com.usesecuro.feature.groups.navigation.GroupDetailKey
import com.usesecuro.feature.groups.navigation.GroupEditorKey
import com.usesecuro.feature.groups.navigation.GroupsKey
import org.junit.Assert.assertNotNull
import org.junit.Test

/** The installer registers every groups screen, so navigating to one of its keys never fails at runtime. */
class GroupsNavigationModuleTest {
    @Test
    fun registersEveryScreen() {
        val install = GroupsNavigationModule.groupsEntries()
        val provider = entryProvider<NavKey> { install(NoNavigation) }
        listOf<NavKey>(
            GroupsKey,
            GroupDetailKey("g1"),
            SettleUpKey("g1"),
            GroupEditorKey(),
            GroupSearchKey,
            // The provider throws for a key nobody registered.
        ).forEach { key -> assertNotNull(provider(key)) }
    }

    private object NoNavigation : AppNavigator {
        override fun navigate(key: NavKey) = Unit

        override fun back() = Unit
    }
}
