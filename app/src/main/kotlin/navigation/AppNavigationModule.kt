package com.usesecuro.securoapp.navigation

import com.usesecuro.core.navigation.EntryProviderInstaller
import com.usesecuro.feature.settings.navigation.LicensesKey
import com.usesecuro.feature.settings.ui.LicensesScreen
import com.usesecuro.securoapp.R
import com.usesecuro.securoapp.ui.HubScreen
import com.usesecuro.securoapp.ui.OpenSourceLicenses
import com.usesecuro.securoapp.ui.PlanGroups
import com.usesecuro.securoapp.ui.TransactionsSectionScreen
import com.usesecuro.securoapp.ui.WealthGroups
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.IntoSet

/**
 * The app's own screens: the Transactions section, the Plan and Wealth hubs, and the licenses list
 * (generated into this module at build time, shown in the settings feature's `LicensesScreen`).
 */
@Module
@InstallIn(SingletonComponent::class)
internal object AppNavigationModule {
    @Provides
    @IntoSet
    fun appEntries(sectionBar: SectionBarState): EntryProviderInstaller = { navigator ->
        entry<TransactionsSectionKey> {
            TransactionsSectionScreen(
                navigator::navigate,
                onSelectingChange = { sectionBar.hiddenBySelection = it },
            )
        }
        entry<PlanKey> {
            HubScreen(R.string.app_nav_plan, PlanGroups, onOpen = navigator::navigate)
        }
        entry<WealthKey> {
            HubScreen(R.string.app_nav_wealth, WealthGroups, onOpen = navigator::navigate)
        }
        entry<LicensesKey> {
            LicensesScreen(
                onBack = navigator::back,
                content = { modifier -> OpenSourceLicenses(modifier) })
        }
    }
}
