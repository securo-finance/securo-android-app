package com.usesecuro.core.designsystem.component

import com.usesecuro.core.designsystem.theme.dims
import androidx.compose.material3.MaterialTheme
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.RowScope
import androidx.compose.material3.Text
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material3.Icon
import androidx.compose.foundation.layout.size
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.FloatingActionButtonDefaults
import androidx.compose.material3.MediumExtendedFloatingActionButton
import androidx.compose.material3.MediumFloatingActionButton
import androidx.compose.material3.animateFloatingActionButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier

/**
 * A screen's "create" button with a label [text] and an [icon] before it; Material's medium
 * extended FAB on wide windows, where the standard one looks small.
 *
 * The icon defaults to the plus: a tinted pill with only a word reads as a chip or a filter, and
 * the plus is the glyph people already know for "create". Pass another icon only when the action
 * isn't "add" (settling up in a group).
 *
 * Built on the extended FAB's content form (a row we fill): with its `text` / `icon` slots,
 * Material 3 1.5.0-rc01 leaves the text out of the accessibility tree, so screen readers announced
 * only "Button".
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun SecuroExtendedFab(
    onClick: () -> Unit,
    text: String,
    modifier: Modifier = Modifier,
    visible: Boolean = true,
    icon: @Composable () -> Unit = { Icon(Icons.Rounded.Add, contentDescription = null) },
) {
    // Shrinks into its corner when [visible] turns false (see FabScrollVisibility).
    val fabModifier = modifier.animateFloatingActionButton(visible, Alignment.BottomEnd)
    val content: @Composable RowScope.() -> Unit = {
        icon()
        Spacer(Modifier.width(MaterialTheme.dims.spacing.m))
        Text(text)
    }
    if (isWideWindow()) {
        MediumExtendedFloatingActionButton(
            onClick = onClick,
            modifier = fabModifier,
            content = content
        )
    } else {
        ExtendedFloatingActionButton(onClick = onClick, modifier = fabModifier, content = content)
    }
}

/**
 * An icon-only FAB; Material's medium one on wide windows. [content] gets the icon's size as a
 * modifier, so it grows with the button. Shrinks into its corner when [visible] turns false.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun SecuroFab(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    visible: Boolean = true,
    content: @Composable (iconModifier: Modifier) -> Unit,
) {
    val fabModifier = modifier.animateFloatingActionButton(visible, Alignment.BottomEnd)
    if (isWideWindow()) {
        MediumFloatingActionButton(onClick = onClick, modifier = fabModifier) {
            content(Modifier.size(FloatingActionButtonDefaults.MediumIconSize))
        }
    } else {
        FloatingActionButton(onClick = onClick, modifier = fabModifier) { content(Modifier) }
    }
}
