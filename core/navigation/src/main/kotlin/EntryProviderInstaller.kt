package com.usesecuro.core.navigation

import androidx.navigation3.runtime.EntryProviderScope
import androidx.navigation3.runtime.NavKey

/**
 * Navigation of the back stack an entry is shown in: one per section, plus the onboarding and
 * sign-in flow. The app routes both through that stack's guard against double taps.
 */
interface AppNavigator {
    /** Pushes [key] onto the stack. */
    fun navigate(key: NavKey)

    /** Pops the top screen. */
    fun back()
}

/**
 * A feature's contribution to the app's entries. Each feature provides one into a Hilt set
 * (`@Provides @IntoSet`, in its `navigation/XxxNavigationModule.kt`); the app builds every back
 * stack's entry provider from the set, passing that stack's [AppNavigator].
 */
typealias EntryProviderInstaller = EntryProviderScope<NavKey>.(navigator: AppNavigator) -> Unit
