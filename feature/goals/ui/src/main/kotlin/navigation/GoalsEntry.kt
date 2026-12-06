package com.usesecuro.feature.goals.ui.navigation

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.navigation3.runtime.EntryProviderScope
import androidx.navigation3.runtime.NavKey
import com.usesecuro.core.ui.transition.ContainerTransform
import com.usesecuro.feature.goals.navigation.GoalEditorKey
import com.usesecuro.feature.goals.navigation.GoalsKey
import com.usesecuro.feature.goals.ui.GoalsRoute
import com.usesecuro.feature.goals.ui.editor.GoalEditorRoute

/** The goals as a pane of the Plan section, under its bar and switch. */
@Composable
fun GoalsPane(navigate: (NavKey) -> Unit, modifier: Modifier = Modifier) {
    GoalsRoute(onOpenEditor = navigate, embedded = true, modifier = modifier)
}

/**
 * Registers the goal screens. The app owns the back stack, so this feature asks it to
 * [navigate] to a key or go [back].
 */
internal fun EntryProviderScope<NavKey>.goalsEntry(
    navigate: (NavKey) -> Unit,
    back: () -> Unit,
) {
    entry<GoalsKey> {
        GoalsRoute(onOpenEditor = navigate, onBack = back)
    }
    // A saved goal's editor grows out of its row in Plan; a new goal slides in as usual.
    entry<GoalEditorKey>(
        metadata = { key ->
            key.goalId?.let { ContainerTransform.target(ContainerTransform.goal(it)) } ?: emptyMap()
        },
    ) { key ->
        GoalEditorRoute(goalId = key.goalId, onDone = back, onBack = back)
    }
}
