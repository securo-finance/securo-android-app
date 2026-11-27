package com.usesecuro.feature.assets.ui.navigation

import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.entryProvider
import com.usesecuro.core.navigation.AppNavigator
import com.usesecuro.feature.assets.navigation.AssetDetailKey
import com.usesecuro.feature.assets.navigation.AssetEditorKey
import com.usesecuro.feature.assets.navigation.AssetImportHistoryKey
import com.usesecuro.feature.assets.navigation.AssetImportKey
import com.usesecuro.feature.assets.navigation.AssetsKey
import com.usesecuro.feature.assets.navigation.AddTradeKey
import com.usesecuro.feature.assets.navigation.TradeEditorKey
import org.junit.Assert.assertNotNull
import org.junit.Test

/** The installer registers every assets screen, so navigating to one of its keys never fails at runtime. */
class AssetsNavigationModuleTest {
    @Test
    fun registersEveryScreen() {
        val install = AssetsNavigationModule.assetsEntries()
        val provider = entryProvider { install(NoNavigation) }
        listOf(
            AssetsKey,
            AssetDetailKey("a1"),
            AssetImportKey,
            AssetImportHistoryKey,
            AddTradeKey,
            TradeEditorKey("a1"),
            AssetEditorKey(),
        // The provider throws for a key nobody registered.
        ).forEach { key -> assertNotNull(provider(key)) }
    }

    private object NoNavigation : AppNavigator {
        override fun navigate(key: NavKey) = Unit

        override fun back() = Unit
    }
}
