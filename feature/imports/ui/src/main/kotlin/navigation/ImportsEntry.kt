package com.usesecuro.feature.imports.ui.navigation

import androidx.navigation3.runtime.EntryProviderScope
import androidx.navigation3.runtime.NavKey
import com.usesecuro.feature.imports.navigation.ImportHistoryKey
import com.usesecuro.feature.imports.navigation.StatementImportKey
import com.usesecuro.feature.imports.ui.StatementImportRoute
import com.usesecuro.feature.imports.ui.history.ImportHistoryRoute

/**
 * Registers the statement import screens. The app owns the back stack, so this feature asks it to
 * [navigate] to a key or go [back].
 */
internal fun EntryProviderScope<NavKey>.importsEntry(
    navigate: (NavKey) -> Unit,
    back: () -> Unit,
) {
    entry<StatementImportKey> { key ->
        StatementImportRoute(
            accountId = key.accountId,
            onOpenHistory = { navigate(ImportHistoryKey) },
            onBack = back,
        )
    }
    entry<ImportHistoryKey> {
        ImportHistoryRoute(onBack = back)
    }
}
