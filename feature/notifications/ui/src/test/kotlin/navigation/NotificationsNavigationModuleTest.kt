package com.usesecuro.feature.notifications.ui.navigation

import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.entryProvider
import com.usesecuro.core.navigation.AppNavigator
import com.usesecuro.feature.notifications.navigation.NotificationSettingsKey
import com.usesecuro.feature.notifications.navigation.NotificationsKey
import org.junit.Assert.assertNotNull
import org.junit.Test

/** The installer registers the notifications screen, so the bell never navigates to a missing entry. */
class NotificationsNavigationModuleTest {

    @Test
    fun registersEveryScreen() {
        val install = NotificationsNavigationModule.notificationsEntries()
        val provider = entryProvider<NavKey> { install(NoNavigation) }

        // The provider throws for a key nobody registered.
        assertNotNull(provider(NotificationsKey))
        assertNotNull(provider(NotificationSettingsKey))
    }

    private object NoNavigation : AppNavigator {
        override fun navigate(key: NavKey) = Unit
        override fun back() = Unit
    }
}
