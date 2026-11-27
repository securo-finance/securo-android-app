package com.usesecuro.core.ui.workspace

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.usesecuro.core.designsystem.theme.dims
import com.usesecuro.core.ui.R

/**
 * What the active workspace lets the user do (spec rules 12 and 13). [canWrite] is false for
 * Securo's viewer role, whose changes the server refuses. [modules] are Securo's module ids
 * (`enabled_modules`: "transactions", "budgets", "split_groups", ...); `null` until known, or when
 * the server doesn't send them, which shows every module.
 */
@Immutable
data class WorkspaceAccess(val canWrite: Boolean = true, val modules: Set<String>? = null) {
    fun shows(module: String): Boolean = modules?.contains(module) ?: true
}

/** Provided by the app shell from the active workspace; full access until it's known. */
@Suppress("ComposeCompositionLocalUsage") // Read across the whole tree, like Material's own locals.
val LocalWorkspaceAccess = staticCompositionLocalOf { WorkspaceAccess() }

/** Shown in an editor instead of Save and Delete when the workspace is view-only. */
@Composable
fun ReadOnlyNotice(modifier: Modifier = Modifier) {
    val dims = MaterialTheme.dims
    Card(
        modifier = modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
    ) {
        Row(
            Modifier.padding(dims.spacing.l),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(dims.spacing.m),
        ) {
            Icon(
                Icons.Rounded.Visibility,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                stringResource(R.string.core_ui_read_only_workspace),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
