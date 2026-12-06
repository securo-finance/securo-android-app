package com.usesecuro.feature.categories.ui

import com.usesecuro.core.designsystem.component.ListItemContainer
import com.usesecuro.core.ui.form.SecuroTextField
import com.usesecuro.core.ui.workspace.LocalWorkspaceAccess
import com.usesecuro.core.designsystem.theme.dims
import com.usesecuro.core.ui.badge.StatusBadge
import com.usesecuro.core.ui.sheet.SecuroBottomSheet
import com.usesecuro.core.ui.sheet.SheetItems
import com.usesecuro.core.ui.dialog.SecuroAlertDialog
import com.usesecuro.core.designsystem.theme.BadgeSky
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.Spacer
import com.usesecuro.core.designsystem.component.COMPACT_TILE_RATIO
import com.usesecuro.core.designsystem.component.atLeastSquare
import com.usesecuro.core.designsystem.component.TileCard
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.usesecuro.core.designsystem.theme.SecuroTheme
import com.usesecuro.core.ui.category.CategoryAvatar
import com.usesecuro.core.ui.category.CategoryIconField
import com.usesecuro.core.ui.color.ColorSwatchPicker
import com.usesecuro.core.ui.form.rememberAutoFocus
import com.usesecuro.feature.categories.repositoryapi.CategoriesError
import com.usesecuro.feature.categories.repositoryapi.Category
import com.usesecuro.feature.categories.repositoryapi.CategoryGroup
import com.usesecuro.feature.categories.repositoryapi.CategoryGroupDraft
import com.usesecuro.core.ui.sheet.SheetTitle
import com.usesecuro.core.ui.sheet.SheetAction

@Composable
internal fun SectionHeader(
    section: CategorySection,
    collapsed: Boolean,
    onToggle: () -> Unit,
    onMore: (() -> Unit)?
) {
    // The group's actions sheet only changes things, so viewers don't get it.
    val more = onMore.takeIf { LocalWorkspaceAccess.current.canWrite }
    val dims = MaterialTheme.dims
    val group = section.group
    val expandLabel =
        stringResource(if (collapsed) R.string.feature_categories_ui_expand else R.string.feature_categories_ui_collapse)
    Row(
        // Across the line: the grid centers it, and on wide windows it heads two columns.
        modifier = Modifier.fillMaxWidth()
            .padding(top = dims.spacing.m)
            .clickable(onClickLabel = expandLabel, onClick = onToggle)
            .padding(
                start = dims.spacing.l,
                top = dims.spacing.xs,
                bottom = dims.spacing.xs,
                end = if (more == null) dims.spacing.l else 0.dp
            )
            .semantics { heading() },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(dims.spacing.m),
    ) {
        // List-sized, so the group's name starts where its categories' names do.
        if (group != null) CategoryAvatar(group.icon, group.color)
        Column(Modifier.weight(1f)) {
            Text(
                group?.name ?: stringResource(R.string.feature_categories_ui_ungrouped),
                // At least as large as its categories' names, so the group reads as their heading.
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                pluralStringResource(
                    R.plurals.feature_categories_ui_count,
                    section.categories.size,
                    section.categories.size
                ),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (group?.isHidden == true) StatusBadge(
            stringResource(R.string.feature_categories_ui_badge_hidden),
            MaterialTheme.colorScheme.outline
        )
        Icon(
            if (collapsed) Icons.Rounded.ExpandMore else Icons.Rounded.ExpandLess,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant
        )
        more?.let {
            IconButton(onClick = it) {
                Icon(
                    Icons.Rounded.MoreVert,
                    contentDescription = stringResource(
                        R.string.feature_categories_ui_group_actions,
                        group?.name.orEmpty()
                    )
                )
            }
        }
    }
}

@Composable
internal fun CategoryRow(
    category: Category,
    locked: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val dims = MaterialTheme.dims
    ListItemContainer(asCard = false, modifier) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onClick)
                .padding(
                    // At the list's margin, like a wallet's holdings under their heading in Assets:
                    // the bold heading and its square avatar already set the group apart.
                    start = dims.spacing.l,
                    end = dims.spacing.l,
                    top = dims.spacing.sPlus,
                    bottom = dims.spacing.sPlus
                ),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(dims.spacing.m),
        ) {
            CategoryAvatar(category.icon, category.color)
            Column(
                Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(dims.spacing.xxs)
            ) {
                Text(
                    category.name,
                    style = MaterialTheme.typography.bodyLarge,
                    color = if (category.isHidden) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                CategoryBadges(category)
            }
            if (locked) {
                Icon(
                    Icons.Rounded.Lock,
                    contentDescription = stringResource(R.string.feature_categories_ui_locked),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        HorizontalDivider(
            // Starts under the name, like every list's divider.
            Modifier.padding(start = dims.layout.dividerInset),
            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun GroupActionsSheet(
    group: CategoryGroup,
    onAddCategory: () -> Unit,
    onEdit: () -> Unit,
    onToggleHidden: () -> Unit,
    onDelete: () -> Unit,
    onDismiss: () -> Unit,
) {
    val dims = MaterialTheme.dims
    SecuroBottomSheet(onDismiss = onDismiss) {
        SheetTitle(group.name)
        SheetItems {
            SheetAction(
                Icons.Rounded.Add,
                stringResource(R.string.feature_categories_ui_add_to_group),
                onClick = onAddCategory
            )
            SheetAction(
                Icons.Rounded.Edit,
                stringResource(R.string.feature_categories_ui_edit_group),
                onClick = onEdit
            )
            // Like the web: Securo's own groups can be hidden, the user's can be deleted.
            if (group.isSystem) {
                SheetAction(
                    if (group.isHidden) Icons.Rounded.Visibility else Icons.Rounded.VisibilityOff,
                    stringResource(if (group.isHidden) R.string.feature_categories_ui_show_group else R.string.feature_categories_ui_hide_group),
                    onClick = onToggleHidden,
                )
            } else {
                SheetAction(
                    Icons.Rounded.Delete,
                    stringResource(R.string.feature_categories_ui_delete_group),
                    destructive = true,
                    onClick = onDelete
                )
            }
        }
    }
}


/** Name, icon and color, like the web's group form. */
@Composable
internal fun GroupDialog(
    initial: GroupEdit,
    onSave: (CategoryGroupDraft) -> Unit,
    onDismiss: () -> Unit
) {
    val dims = MaterialTheme.dims
    var name by rememberSaveable { mutableStateOf(initial.name) }
    var icon by rememberSaveable { mutableStateOf(initial.icon) }
    var color by rememberSaveable { mutableStateOf(initial.color) }
    // Save stays tappable: a tap without a name says why instead of doing nothing.
    var nameMissing by rememberSaveable { mutableStateOf(false) }
    SecuroAlertDialog(
        title = stringResource(if (initial.id == null) R.string.feature_categories_ui_new_group else R.string.feature_categories_ui_edit_group),
        confirmText = stringResource(R.string.feature_categories_ui_save),
        onConfirm = {
            if (name.isBlank()) {
                nameMissing = true
            } else {
                onSave(CategoryGroupDraft(name, icon, color))
            }
        },
        onDismiss = onDismiss,
        dismissText = stringResource(R.string.feature_categories_ui_cancel),
        content = {
            Column(verticalArrangement = Arrangement.spacedBy(dims.spacing.l)) {
                val autoFocus = rememberAutoFocus()
                SecuroTextField(
                    value = name,
                    onValueChange = {
                        name = it
                        nameMissing = false
                    },
                    label = { Text(stringResource(R.string.feature_categories_ui_name)) },
                    isError = nameMissing,
                    supportingText = if (nameMissing) {
                        { Text(stringResource(R.string.feature_categories_ui_error_name)) }
                    } else {
                        null
                    },
                    singleLine = true,
                    modifier = Modifier.focusRequester(autoFocus).fillMaxWidth(),
                )
                CategoryIconField(
                    icon = icon,
                    color = color,
                    onSelect = { icon = it },
                    modifier = Modifier.fillMaxWidth()
                )
                ColorSwatches(selected = color, onSelect = { color = it })
            }
        },
    )
}

/** The category presets, a [selected] color that isn't one of them, and "custom" for any color. */
@Composable
internal fun ColorSwatches(selected: String, onSelect: (String) -> Unit) {
    ColorSwatchPicker(presets = CategoryColors, selected = selected, onSelect = onSelect)
}

internal val CategoriesError.messageRes: Int
    get() = when (this) {
        CategoriesError.OFFLINE -> R.string.feature_categories_ui_error_offline
        CategoriesError.UNTRUSTED_CERTIFICATE -> R.string.feature_categories_ui_error_certificate
        CategoriesError.READ_ONLY -> R.string.feature_categories_ui_error_read_only
        CategoriesError.IN_USE -> R.string.feature_categories_ui_error_in_use
        CategoriesError.REJECTED, CategoriesError.NOT_FOUND, CategoriesError.SERVER_ERROR -> R.string.feature_categories_ui_error_server
    }

/** Hidden, counted as a transfer, or left out of reports. */
@Composable
private fun CategoryBadges(category: Category) {
    val dims = MaterialTheme.dims
    val badges = buildList {
        if (category.isHidden) add(stringResource(R.string.feature_categories_ui_badge_hidden) to MaterialTheme.colorScheme.onSurfaceVariant)
        if (category.treatAsTransfer) add(stringResource(R.string.feature_categories_ui_badge_transfer) to BadgeSky)
        if (category.isIgnored) add(stringResource(R.string.feature_categories_ui_badge_ignored) to SecuroTheme.extendedColors.warning)
    }
    if (badges.isEmpty()) return
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(dims.spacing.xs),
        verticalArrangement = Arrangement.spacedBy(dims.spacing.xs)
    ) {
        badges.forEach { (text, color) -> StatusBadge(text, color) }
    }
}

/**
 * One category as a square-like card (wide windows): its icon (and the lock of the one the app keeps
 * for fees), its name and badges; shorter than square, with nothing at its bottom.
 */
@Composable
internal fun CategoryTile(category: Category, locked: Boolean, onClick: () -> Unit) {
    val dims = MaterialTheme.dims
    TileCard {
        Column(
            Modifier
                .fillMaxWidth()
                .atLeastSquare(COMPACT_TILE_RATIO)
                .clickable(onClick = onClick)
                .padding(dims.spacing.l),
            verticalArrangement = Arrangement.spacedBy(dims.spacing.xs),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                CategoryAvatar(category.icon, category.color)
                Spacer(Modifier.weight(1f))
                if (locked) {
                    Icon(
                        Icons.Rounded.Lock,
                        contentDescription = stringResource(R.string.feature_categories_ui_locked),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            Spacer(Modifier.size(dims.spacing.xs))
            Text(
                category.name,
                style = MaterialTheme.typography.titleSmall,
                color = if (category.isHidden) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            CategoryBadges(category)
        }
    }
}
