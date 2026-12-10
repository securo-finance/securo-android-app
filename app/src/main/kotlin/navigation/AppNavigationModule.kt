package com.usesecuro.securoapp.navigation

import com.usesecuro.core.navigation.EntryProviderInstaller
import com.usesecuro.feature.settings.navigation.LicensesKey
import com.usesecuro.feature.settings.ui.LicensesScreen
import com.usesecuro.securoapp.ui.OpenSourceLicenses
import com.usesecuro.securoapp.ui.PlanPaneRequest
import com.usesecuro.securoapp.ui.PlanSectionScreen
import com.usesecuro.securoapp.ui.TransactionsSectionScreen
import com.usesecuro.securoapp.ui.WealthSectionScreen
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.IntoSet

/**
 * The app's own screens: the Transactions, Plan and Wealth sections, and the licenses list
 * (generated into this module at build time, shown in the settings feature's `LicensesScreen`).
 */
@Module
@InstallIn(SingletonComponent::class)
internal object AppNavigationModule {
    @Provides
    @IntoSet
    fun appEntries(sectionBar: SectionBarState, planPane: PlanPaneRequest): EntryProviderInstaller = { navigator ->
        entry<TransactionsSectionKey> {
            TransactionsSectionScreen(
                navigator::navigate,
                onSelectingChange = { sectionBar.hiddenBySelection = it },
            )
        }
        entry<PlanKey> {
            PlanSectionScreen(navigator::navigate, requested = planPane.pane, onRequestShown = planPane::shown)
        }
        entry<WealthKey> {
            WealthSectionScreen(navigator::navigate)
        }
        entry<LicensesKey> {
            LicensesScreen(
                onBack = navigator::back,
                content = { modifier -> OpenSourceLicenses(modifier) })
        }
    }
}
