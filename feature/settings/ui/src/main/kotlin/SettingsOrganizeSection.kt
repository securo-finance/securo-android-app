package com.usesecuro.feature.settings.ui

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.graphics.painter.Painter
import com.usesecuro.core.designsystem.icon.SecuroIcons
import com.usesecuro.core.designsystem.theme.SECTION_TILE_TINT_ALPHA
import com.usesecuro.core.designsystem.theme.dims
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
    /** The section's own glyph, the one its empty state and Wealth's list show. */
    @DrawableRes val icon: Int,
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
        SecuroIcons.Categories,
    ),
    OrganizeItem(
        PayeesKey,
        R.string.feature_settings_ui_organize_payees,
        R.string.feature_settings_ui_organize_payees_body,
        WorkspaceModules.PAYEES,
        SecuroIcons.Payees,
    ),
    OrganizeItem(
        RulesKey,
        R.string.feature_settings_ui_organize_rules,
        R.string.feature_settings_ui_organize_rules_body,
        WorkspaceModules.RULES,
        SecuroIcons.Rules,
    ),
    OrganizeItem(
        StatementImportKey(),
        R.string.feature_settings_ui_organize_import,
        R.string.feature_settings_ui_organize_import_body,
        WorkspaceModules.IMPORT,
        SecuroIcons.Import,
    ),
    // Securo lists bank connections on its Accounts page, behind the same module.
    OrganizeItem(
        ConnectionsKey,
        R.string.feature_settings_ui_organize_connections,
        R.string.feature_settings_ui_organize_connections_body,
        WorkspaceModules.ACCOUNTS,
        SecuroIcons.Bank,
    ),
)

/** Preferences › Organize: the items the workspace [shows]. */
internal fun LazyListScope.organizeSection(shows: (String) -> Boolean, onOpen: (NavKey) -> Unit) {
    val shown = OrganizeItems.filter { shows(it.module) }
    shown.forEach { entry ->
        item(key = entry.title) {
            OrganizeRow(entry) { onOpen(entry.key) }
        }
    }
}

/**
 * One Organize destination: its section glyph on the tinted tile Wealth's rows use, the name and
 * what it's for, and a chevron. The glyph lets the eye find a screen by shape; the chevron tells a
 * row that opens a screen from the plain rows around it that open a dialog or flip a switch.
 */
@Composable
private fun OrganizeRow(item: OrganizeItem, onClick: () -> Unit) {
    NavigationRow(
        icon = painterResource(item.icon),
        title = stringResource(item.title),
        body = stringResource(item.body),
        onClick = onClick,
    )
}

/**
 * A row that opens a screen: its glyph on a tinted tile, the name and what's inside, and a
 * chevron. Organize's destinations and Preferences' groups share it, so every row that leads
 * somewhere reads the same.
 */
@Composable
internal fun NavigationRow(icon: Painter, title: String, body: String, onClick: () -> Unit) {
    val dims = MaterialTheme.dims
    val tint = MaterialTheme.colorScheme.primary
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = dims.spacing.l, vertical = dims.spacing.m),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(dims.spacing.l),
    ) {
        Box(
            Modifier
                .size(dims.avatar.large)
                .background(tint.copy(alpha = SECTION_TILE_TINT_ALPHA), RoundedCornerShape(dims.corner.mediumLarge)),
            contentAlignment = Alignment.Center,
        ) { Icon(icon, contentDescription = null, tint = tint) }
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Text(
                body,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Icon(
            // Mirrors in right-to-left layouts, like the back arrows.
            Icons.AutoMirrored.Rounded.KeyboardArrowRight,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
