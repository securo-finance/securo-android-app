package com.usesecuro.feature.recurring.ui.navigation

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.navigation3.runtime.EntryProviderScope
import androidx.navigation3.runtime.NavKey
import com.usesecuro.feature.recurring.navigation.RecurringEditorKey
import com.usesecuro.feature.recurring.navigation.RecurringKey
import com.usesecuro.feature.recurring.ui.RecurringRoute
import com.usesecuro.feature.recurring.ui.editor.RecurringEditorRoute

/** Recurring bills and income (list and calendar) as a pane of the Plan section. */
@Composable
fun RecurringPane(navigate: (NavKey) -> Unit, modifier: Modifier = Modifier) {
    RecurringRoute(onOpenEditor = navigate, embedded = true, modifier = modifier)
}

/**
 * Registers the recurring screens. The app owns the back stack, so this feature asks it to
 * [navigate] to a key or go [back].
 */
internal fun EntryProviderScope<NavKey>.recurringEntry(
    navigate: (NavKey) -> Unit,
    back: () -> Unit,
) {
    entry<RecurringKey> {
        RecurringRoute(onOpenEditor = navigate, onBack = back)
    }
    entry<RecurringEditorKey> { key ->
        RecurringEditorRoute(recurringId = key.recurringId, onDone = back, onBack = back)
    }
}
