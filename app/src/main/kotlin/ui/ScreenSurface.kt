package com.usesecuro.securoapp.ui

import androidx.compose.animation.SharedTransitionScope
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.navigation3.runtime.NavEntryDecorator
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.ui.LocalNavAnimatedContentScope
import com.usesecuro.core.ui.transition.ContainerTransform
import com.usesecuro.core.ui.transition.ContainerTransformScope
import com.usesecuro.core.ui.transition.LocalContainerTransformScope
import com.usesecuro.core.ui.transition.containerTransformContent
import com.usesecuro.core.ui.transition.containerTransformTarget

/**
 * Paints every screen on the app's background, so a screen is a solid sheet: while a back gesture
 * pulls the top screen away, the one underneath shows around it, never through it. Screens drew
 * on the window until now, so two of them in a transition mixed their text into one.
 *
 * It also gives each screen its [ContainerTransformScope] (the stack's [shared] layout and the
 * screen's own transition), and a screen whose entry asks for it ([ContainerTransform.target])
 * grows its sheet out of the button that opened it.
 */
@Composable
internal fun rememberScreenSurfaceDecorator(shared: SharedTransitionScope): NavEntryDecorator<NavKey> =
    remember(shared) {
        NavEntryDecorator(
            decorate = { entry ->
                val screen = LocalNavAnimatedContentScope.current
                val scope = remember(screen) { ContainerTransformScope(shared, screen) }
                CompositionLocalProvider(LocalContainerTransformScope provides scope) {
                    val growsFrom = entry.metadata[ContainerTransform.METADATA_KEY] as? String
                    val grows = if (growsFrom != null) containerTransformTarget(growsFrom) else Modifier
                    val content = if (growsFrom != null) containerTransformContent() else Modifier
                    Box(grows.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
                        Box(content.fillMaxSize()) { entry.Content() }
                    }
                }
            },
        )
    }
