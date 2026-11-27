package com.usesecuro.feature.categories.ui.navigation

import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.entryProvider
import com.usesecuro.core.navigation.AppNavigator
import com.usesecuro.feature.categories.navigation.CategoriesKey
import com.usesecuro.feature.categories.navigation.CategoryEditorKey
import org.junit.Assert.assertNotNull
import org.junit.Test

/** The installer registers every categories screen, so navigating to one of its keys never fails at runtime. */
class CategoriesNavigationModuleTest {
    @Test
    fun registersEveryScreen() {
        val install = CategoriesNavigationModule.categoriesEntries()
        val provider = entryProvider<NavKey> { install(NoNavigation) }
        listOf<NavKey>(
            CategoriesKey,
            CategoryEditorKey(),
        // The provider throws for a key nobody registered.
        ).forEach { key -> assertNotNull(provider(key)) }
    }

    private object NoNavigation : AppNavigator {
        override fun navigate(key: NavKey) = Unit

        override fun back() = Unit
    }
}
