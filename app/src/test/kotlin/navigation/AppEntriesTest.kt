package com.usesecuro.securoapp.navigation

import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.entryProvider
import com.usesecuro.core.navigation.AppNavigator
import com.usesecuro.feature.auth.navigation.AuthKey
import com.usesecuro.feature.onboarding.navigation.OnboardingKey
import com.usesecuro.feature.settings.navigation.LicensesKey
import com.usesecuro.feature.settings.navigation.PrivacyInfoKey
import com.usesecuro.feature.settings.navigation.SettingsKey
import com.usesecuro.securoapp.DaggerSecuroApplication_HiltComponents_SingletonC
import dagger.hilt.android.internal.modules.ApplicationContextModule
import org.junit.Assert.assertNotNull
import org.junit.Test

/**
 * Every screen the shell can reach has an entry, from the installers Hilt actually collects. A
 * feature whose installer is missing or not on the app's classpath fails here instead of crashing
 * the first time someone opens it; building the provider also fails on a screen registered twice.
 */
class AppEntriesTest {
    @Test
    fun everyReachableScreenHasAnEntry() {
        // The installers need nothing from the graph, so the context is never read.
        val component = DaggerSecuroApplication_HiltComponents_SingletonC.builder()
            .applicationContextModule(ApplicationContextModule(null))
            .build()
        val installers = (component as NavigationEntryPoint).entryInstallers()
        val provider = entryProvider<NavKey> { installers.forEach { install -> install(NoNavigation) } }

        val reachable = TopLevelDestination.entries.flatMap { listOf(it.key) + it.sectionKeys } +
            listOf(SettingsKey, PrivacyInfoKey, LicensesKey, OnboardingKey, AuthKey)
        // The provider throws for a key nobody registered.
        reachable.forEach { key -> assertNotNull(provider(key)) }
    }

    private object NoNavigation : AppNavigator {
        override fun navigate(key: NavKey) = Unit

        override fun back() = Unit
    }
}
