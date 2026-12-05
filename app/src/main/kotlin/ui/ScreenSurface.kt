package com.usesecuro.securoapp.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.navigation3.runtime.NavEntryDecorator
import androidx.navigation3.runtime.NavKey

/**
 * Paints every screen on the app's background, so a screen is a solid sheet: while a back gesture
 * pulls the top screen away, the one underneath shows around it, never through it. Screens drew
 * on the window until now, so two of them in a transition mixed their text into one.
 */
@Composable
internal fun rememberScreenSurfaceDecorator(): NavEntryDecorator<NavKey> = remember {
    NavEntryDecorator(
        decorate = { entry ->
            Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
                entry.Content()
            }
        },
    )
}
