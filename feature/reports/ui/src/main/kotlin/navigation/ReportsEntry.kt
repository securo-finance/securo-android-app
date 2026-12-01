package com.usesecuro.feature.reports.ui.navigation

import com.usesecuro.feature.reports.ui.statement.CategoryStatementRoute
import com.usesecuro.feature.reports.navigation.CategoryStatementKey
import androidx.navigation3.runtime.EntryProviderScope
import androidx.navigation3.runtime.NavKey
import com.usesecuro.feature.reports.navigation.PluginReportKey
import com.usesecuro.feature.reports.navigation.PluginReportsKey
import com.usesecuro.feature.reports.navigation.ReportsKey
import com.usesecuro.feature.reports.ui.plugin.PluginReportRoute
import com.usesecuro.feature.reports.ui.plugin.PluginReportsRoute
import com.usesecuro.feature.reports.ui.ReportsRoute

/** Registers the reports screen (display only) and its statement; [back] closes them. */
internal fun EntryProviderScope<NavKey>.reportsEntry(navigate: (NavKey) -> Unit, back: () -> Unit) {
    entry<ReportsKey> {
        ReportsRoute(
            onBack = back,
            onOpenStatement = { navigate(CategoryStatementKey) },
            onOpenPluginReports = { navigate(PluginReportsKey) },
        )
    }
    entry<CategoryStatementKey> { CategoryStatementRoute(onBack = back) }
    entry<PluginReportsKey> {
        PluginReportsRoute(onBack = back, onOpen = { navigate(PluginReportKey(it.pluginId, it.key)) })
    }
    entry<PluginReportKey> { key -> PluginReportRoute(key.pluginId, key.key, onBack = back) }
}
