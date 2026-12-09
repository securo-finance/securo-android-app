package com.usesecuro.core.ui.sheet

import com.usesecuro.core.ui.form.FormSectionTitle
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.selection.selectable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.ui.res.stringResource
import com.usesecuro.core.ui.R
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import com.usesecuro.core.designsystem.theme.dims

/*
 * The pieces every bottom sheet is built from, so all of them share one layout: content starts at
 * the sheet's side margin (spacing.xl, where Material's drag handle and a ListItem's icon line up),
 * the title is a titleMedium heading, menus are icon rows, single choices are radio rows.
 */

/** Lines a title may take before it's cut (a long goal or file name). */
private const val SHEET_TITLE_MAX_LINES = 2

/**
 * A sheet's title (a heading for TalkBack), with an optional [supportingText] under it and an
 * optional [action] at the end of its line, such as "Clear filters".
 */
@Composable
fun SheetTitle(
    text: String,
    modifier: Modifier = Modifier,
    supportingText: String? = null,
    action: (@Composable () -> Unit)? = null,
) {
    val dims = MaterialTheme.dims
    val close = LocalSheetClose.current
    Row(
        modifier
            .fillMaxWidth()
            // The Close button's icon ends on the sheet's side margin: its 48 dp target overhangs it.
            .padding(start = dims.spacing.xl, end = if (close != null) dims.spacing.m else dims.spacing.xl)
            .padding(vertical = dims.spacing.s),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(dims.spacing.xs)) {
            Text(
                text,
                style = MaterialTheme.typography.titleMedium,
                maxLines = SHEET_TITLE_MAX_LINES,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.semantics { heading() },
            )
            supportingText?.let {
                Text(
                    it,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        action?.invoke()
        close?.let {
            IconButton(onClick = it) {
                Icon(Icons.Rounded.Close, contentDescription = stringResource(R.string.core_ui_close))
            }
        }
    }
}

/**
 * A sheet's body that isn't a list (filter chips, a small form): the side margin, room at the
 * bottom, and spacing.m between its parts, like a form. It scrolls when it's taller than the sheet
 * can open (landscape, a small phone, the keyboard up): a sheet stops at the screen's height, and
 * whatever didn't fit was cut off with no way to reach it.
 */
@Composable
fun SheetBody(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    val dims = MaterialTheme.dims
    Column(
        modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = dims.spacing.xl)
            .padding(bottom = dims.spacing.xl),
        verticalArrangement = Arrangement.spacedBy(dims.spacing.m),
        content = content,
    )
}

/**
 * The rows of a menu or single-choice sheet ([SheetAction]s, [SheetChoice]s): room at the bottom,
 * and scrolling when there are more than the sheet can show (see [SheetBody]). A long list, or one
 * with a search, is a `LazyColumn` instead.
 */
@Composable
fun SheetItems(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(bottom = MaterialTheme.dims.spacing.l),
        content = content,
    )
}

/** One action of a menu sheet: an icon and a label; a [destructive] one (Delete) in the error color. */
@Composable
fun SheetAction(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    destructive: Boolean = false,
) {
    val dims = MaterialTheme.dims
    val colors = MaterialTheme.colorScheme
    ListItem(
        modifier = modifier
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = dims.spacing.s),
        leadingContent = { Icon(icon, contentDescription = null) },
        colors = ListItemDefaults.colors(
            containerColor = Color.Transparent,
            headlineColor = if (destructive) colors.error else colors.onSurface,
            leadingIconColor = if (destructive) colors.error else colors.onSurfaceVariant,
        ),
        content = { Text(label) },
    )
}

/**
 * One option of a single-choice sheet: a radio button, an optional [leading] (a category's
 * avatar), the label (one line), an optional [supportingText] and an optional [trailing] (a sort
 * direction). Put the rows in a `selectableGroup()`.
 */
@Composable
fun SheetChoice(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    supportingText: String? = null,
    leading: (@Composable () -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
) {
    val dims = MaterialTheme.dims
    Row(
        modifier
            .fillMaxWidth()
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
            .padding(horizontal = dims.spacing.xl, vertical = dims.spacing.m),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(dims.spacing.l),
    ) {
        RadioButton(selected = selected, onClick = null)
        leading?.invoke()
        Column(Modifier.weight(1f)) {
            Text(
                label,
                style = MaterialTheme.typography.bodyLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            supportingText?.let {
                Text(
                    it,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        trailing?.invoke()
    }
}

/**
 * One group of a filter sheet: its title (a [FormSectionTitle]) over its chips, which wrap. Groups
 * go in a [SheetBody], which spaces them.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SheetChipGroup(
    title: String,
    modifier: Modifier = Modifier,
    chips: @Composable () -> Unit,
) {
    val dims = MaterialTheme.dims
    Column(modifier, verticalArrangement = Arrangement.spacedBy(dims.spacing.xs)) {
        FormSectionTitle(title)
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(dims.spacing.s),
            verticalArrangement = Arrangement.spacedBy(dims.spacing.xs),
        ) { chips() }
    }
}
