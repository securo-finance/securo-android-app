package com.usesecuro.core.ui.form

import androidx.compose.ui.graphics.Color
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import com.usesecuro.core.common.text.normalizedForSearch
import com.usesecuro.core.designsystem.theme.dims
import com.usesecuro.core.ui.R

/** Why creating from a picker's search failed. */
enum class CreateFailure {
    OFFLINE,
    READ_ONLY,
    FAILED,
}

/** Where a picker's "Create “…”" stands: running, or failed with an optional server [detail]. */
@Immutable
data class CreateStatus(
    val isCreating: Boolean = false,
    val failure: CreateFailure? = null,
    val detail: String? = null,
)

/**
 * Lets a searchable picker offer "Create “<search>”" when no option has that name (Securo 0.16.2).
 * [onCreate] gets the trimmed name; the picker stays open (showing [status]) until the field's
 * selection changes, which the host does once the item exists. [onClearError] forgets a failure
 * when the search changes or the picker closes.
 */
@Immutable
class CreateFromSearch(
    val status: CreateStatus,
    val onCreate: (name: String) -> Unit,
    val onClearError: () -> Unit = {},
)

/**
 * The name a picker offers to create for [query], or `null`: the search is blank, or an option
 * already has that name, ignoring case and accents (creating it would only make a duplicate).
 */
fun nameToCreate(query: String, existingNames: Iterable<String>): String? {
    val name = query.trim()
    if (name.isEmpty()) return null
    val wanted = name.normalizedForSearch()
    return name.takeIf { existingNames.none { it.normalizedForSearch() == wanted } }
}

/** The "Create “…”" row: a spinner while it runs, the reason under it when it failed. */
@Composable
internal fun CreateRow(name: String, create: CreateFromSearch, modifier: Modifier = Modifier) {
    val dims = MaterialTheme.dims
    val status = create.status
    ListItem(
        // Transparent over the picker's page background.
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
        modifier = modifier.clickable(
            enabled = !status.isCreating,
            role = Role.Button
        ) { create.onCreate(name) },
        leadingContent = {
            if (status.isCreating) {
                CircularProgressIndicator(
                    Modifier.size(dims.progress.medium),
                    strokeWidth = dims.progress.stroke
                )
            } else {
                Icon(
                    Icons.Rounded.Add,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
            }
        },
        supportingContent = status.failure?.let { failure ->
            { Text(failureText(failure, status.detail), color = MaterialTheme.colorScheme.error) }
        },
        content = {
            Text(
                stringResource(R.string.core_ui_create_named, name),
                color = MaterialTheme.colorScheme.primary
            )
        },
    )
}

@Composable
@ReadOnlyComposable
private fun failureText(failure: CreateFailure, detail: String?): String = when (failure) {
    CreateFailure.OFFLINE -> stringResource(R.string.core_ui_create_offline)
    CreateFailure.READ_ONLY -> stringResource(R.string.core_ui_create_read_only)
    CreateFailure.FAILED -> detail ?: stringResource(R.string.core_ui_create_failed)
}
