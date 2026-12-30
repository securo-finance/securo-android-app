package com.usesecuro.feature.reports.ui.navigation

import com.usesecuro.feature.reports.ui.statement.CategoryStatementRoute
import com.usesecuro.feature.reports.navigation.CategoryStatementKey
import androidx.compose.runtime.LaunchedEffect
import androidx.navigation3.runtime.EntryProviderScope
import androidx.navigation3.runtime.NavKey
import com.usesecuro.feature.reports.navigation.PluginReportKey
import com.usesecuro.feature.reports.navigation.ReportsKey
import com.usesecuro.feature.reports.ui.ReportsRoute

/** Registers the reports screen (display only) and its statement; [back] closes them. */
internal fun EntryProviderScope<NavKey>.reportsEntry(navigate: (NavKey) -> Unit, back: () -> Unit) {
    entry<ReportsKey> {
        ReportsRoute(
            onBack = back,
            onOpenStatement = { navigate(CategoryStatementKey) },
        )
    }
    entry<CategoryStatementKey> { CategoryStatementRoute(onBack = back) }
    // The app doesn't support plugins yet and nothing opens this. It stays registered because a screen
    // stack saved by 0.2.6 may still hold it: it closes itself without asking the server.
    entry<PluginReportKey> { LaunchedEffect(Unit) { back() } }
}
