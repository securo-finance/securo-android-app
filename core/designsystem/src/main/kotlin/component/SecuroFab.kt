package com.usesecuro.core.designsystem.component

import com.usesecuro.core.designsystem.theme.dims
import androidx.compose.material3.MaterialTheme
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.RowScope
import androidx.compose.material3.Text
import androidx.compose.foundation.layout.size
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.FloatingActionButtonDefaults
import androidx.compose.material3.MediumExtendedFloatingActionButton
import androidx.compose.material3.MediumFloatingActionButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

/**
 * A screen's "create" button with a label [text] and an optional [icon] before it; Material's
 * medium extended FAB on wide windows, where the standard one looks small.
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
    icon: (@Composable () -> Unit)? = null,
) {
    val content: @Composable RowScope.() -> Unit = {
        if (icon != null) {
            icon()
            Spacer(Modifier.width(MaterialTheme.dims.spacing.m))
        }
        Text(text)
    }
    if (isWideWindow()) {
        MediumExtendedFloatingActionButton(
            onClick = onClick,
            modifier = modifier,
            content = content
        )
    } else {
        ExtendedFloatingActionButton(onClick = onClick, modifier = modifier, content = content)
    }
}

/**
 * An icon-only FAB; Material's medium one on wide windows. [content] gets the icon's size as a
 * modifier, so it grows with the button.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun SecuroFab(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable (iconModifier: Modifier) -> Unit,
) {
    if (isWideWindow()) {
        MediumFloatingActionButton(onClick = onClick, modifier = modifier) {
            content(Modifier.size(FloatingActionButtonDefaults.MediumIconSize))
        }
    } else {
        FloatingActionButton(onClick = onClick, modifier = modifier) { content(Modifier) }
    }
}
