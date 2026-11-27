package com.usesecuro.securoapp.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.remember
import androidx.navigation3.runtime.NavEntryDecorator
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.ui.LocalNavAnimatedContentScope
import com.usesecuro.core.ui.form.LocalScreenEntered
import com.usesecuro.core.ui.transition.isSettledOnScreen

/**
 * Tells each screen when its enter transition is over ([LocalScreenEntered]), so forms open the
 * keyboard only then (`rememberAutoFocus`).
 */
@Composable
internal fun rememberScreenEnteredDecorator(): NavEntryDecorator<NavKey> = remember {
    NavEntryDecorator(
        decorate = { entry ->
            val transition = LocalNavAnimatedContentScope.current.transition
            val entered = remember(transition) {
                derivedStateOf { transition.isSettledOnScreen }
            }
            CompositionLocalProvider(LocalScreenEntered provides entered) { entry.Content() }
        },
    )
}
