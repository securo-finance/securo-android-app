package com.usesecuro.securoapp.navigation

import com.usesecuro.core.navigation.EntryProviderInstaller
import com.usesecuro.feature.settings.navigation.LicensesKey
import com.usesecuro.feature.settings.ui.LicensesScreen
import com.usesecuro.securoapp.R
import com.usesecuro.securoapp.ui.AccountsHubScreen
import com.usesecuro.securoapp.ui.HubScreen
import com.usesecuro.securoapp.ui.OpenSourceLicenses
import com.usesecuro.securoapp.ui.SetupGroups
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.IntoSet

/**
 * The app's own screens: the Accounts and Setup hubs, and the licenses list (generated into this
 * module at build time, shown in the settings feature's `LicensesScreen`).
 */
@Module
@InstallIn(SingletonComponent::class)
internal object AppNavigationModule {
    @Provides
    @IntoSet
    fun appEntries(sectionBar: SectionBarState): EntryProviderInstaller = { navigator ->
        entry<AccountsHubKey> {
            AccountsHubScreen(
                navigator::navigate,
                onSelectingChange = { sectionBar.hiddenBySelection = it },
            )
        }
        entry<SetupKey> {
            HubScreen(
                R.string.app_nav_setup,
                SetupGroups,
                onOpen = navigator::navigate
            )
        }
        entry<LicensesKey> {
            LicensesScreen(
                onBack = navigator::back,
                content = { modifier -> OpenSourceLicenses(modifier) })
        }
    }
}
