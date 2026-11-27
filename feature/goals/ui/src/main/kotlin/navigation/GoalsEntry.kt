package com.usesecuro.feature.goals.ui.navigation

import androidx.navigation3.runtime.EntryProviderScope
import androidx.navigation3.runtime.NavKey
import com.usesecuro.feature.goals.navigation.GoalEditorKey
import com.usesecuro.feature.goals.navigation.GoalsKey
import com.usesecuro.feature.goals.ui.GoalsRoute
import com.usesecuro.feature.goals.ui.editor.GoalEditorRoute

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
    entry<GoalEditorKey> { key ->
        GoalEditorRoute(goalId = key.goalId, onDone = back, onBack = back)
    }
}
