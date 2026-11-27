package com.usesecuro.feature.auth.ui.navigation

import androidx.navigation3.runtime.EntryProviderScope
import androidx.navigation3.runtime.NavKey
import com.usesecuro.feature.auth.navigation.AuthKey
import com.usesecuro.feature.auth.ui.signin.SignInRoute

/**
 * Registers the sign-in flow. When sign-in completes the session becomes signed in and the app
 * switches to its main destinations, so no completion callback is needed.
 */
internal fun EntryProviderScope<NavKey>.authEntry() {
    entry<AuthKey> {
        SignInRoute()
    }
}
