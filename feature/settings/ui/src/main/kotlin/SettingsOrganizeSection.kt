package com.usesecuro.feature.settings.ui

import androidx.annotation.StringRes
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.ui.res.stringResource
import androidx.navigation3.runtime.NavKey
import com.usesecuro.core.ui.workspace.WorkspaceModules
import com.usesecuro.feature.categories.navigation.CategoriesKey
import com.usesecuro.feature.connections.navigation.ConnectionsKey
import com.usesecuro.feature.imports.navigation.StatementImportKey
import com.usesecuro.feature.payees.navigation.PayeesKey
import com.usesecuro.feature.rules.navigation.RulesKey

/** A screen of the Organize section; [module] is Securo's module id, hidden where the workspace has it off. */
internal data class OrganizeItem(
    val key: NavKey,
    @StringRes val title: Int,
    @StringRes val body: Int,
    val module: String,
)

/**
 * What sets the workspace up rather than what is used every week: kept behind the profile avatar
 * so the four sections hold only frequent tasks.
 */
internal val OrganizeItems = listOf(
    OrganizeItem(
        CategoriesKey,
        R.string.feature_settings_ui_organize_categories,
        R.string.feature_settings_ui_organize_categories_body,
        WorkspaceModules.CATEGORIES,
    ),
    OrganizeItem(
        PayeesKey,
        R.string.feature_settings_ui_organize_payees,
        R.string.feature_settings_ui_organize_payees_body,
        WorkspaceModules.PAYEES,
    ),
    OrganizeItem(
        RulesKey,
        R.string.feature_settings_ui_organize_rules,
        R.string.feature_settings_ui_organize_rules_body,
        WorkspaceModules.RULES,
    ),
    OrganizeItem(
        StatementImportKey(),
        R.string.feature_settings_ui_organize_import,
        R.string.feature_settings_ui_organize_import_body,
        WorkspaceModules.IMPORT,
    ),
    // Securo lists bank connections on its Accounts page, behind the same module.
    OrganizeItem(
        ConnectionsKey,
        R.string.feature_settings_ui_organize_connections,
        R.string.feature_settings_ui_organize_connections_body,
        WorkspaceModules.ACCOUNTS,
    ),
)

/** The Organize section: the items the workspace [shows], or nothing when it shows none. */
internal fun LazyListScope.organizeSection(shows: (String) -> Boolean, onOpen: (NavKey) -> Unit) {
    val shown = OrganizeItems.filter { shows(it.module) }
    if (shown.isEmpty()) return
    item { SectionTitle(R.string.feature_settings_ui_section_organize) }
    shown.forEach { entry ->
        item(key = entry.title) {
            ActionRow(entry.title, subtitle = stringResource(entry.body)) { onOpen(entry.key) }
        }
    }
}
