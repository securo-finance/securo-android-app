package com.usesecuro.core.ui.form

import androidx.compose.foundation.selection.selectableGroup
import com.usesecuro.core.ui.sheet.SheetChoice
import com.usesecuro.core.designsystem.theme.dims
import com.usesecuro.core.ui.sheet.SecuroBottomSheet
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import com.usesecuro.core.common.text.normalizedForSearch
import com.usesecuro.core.ui.R
import com.usesecuro.core.ui.sheet.SheetTitle

/**
 * One choice of a [SheetSelectField], with an optional [leading] icon or avatar. [onEdit], when set,
 * adds a trailing pencil that edits this option in place (the transaction form's payees, Securo 0.22).
 */
class SheetOption(
    val id: String,
    val label: String,
    val onEdit: (() -> Unit)? = null,
    val leading: (@Composable () -> Unit)? = null,
)

/**
 * A read-only select field (like the other pickers) that opens a bottom sheet with its [options];
 * picking one closes it. [searchHint] adds a search field over the options (labels, ignoring case
 * and accents), and [create] then offers "Create “…”" for a search no option is named after; the
 * sheet stays open until [selectedId] changes to the new one. The sheet opens at full height, like
 * every sheet with a list (a sheet dragged from half to full height stops taking taps).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SheetSelectField(
    label: String,
    options: List<SheetOption>,
    selectedId: String,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    searchHint: String? = null,
    create: CreateFromSearch? = null,
) {
    var open by rememberSaveable { mutableStateOf(false) }
    // The selection the sheet opened with: a different one while it's open is a created option.
    var openedWith by rememberSaveable { mutableStateOf(selectedId) }
    LaunchedEffect(selectedId) { if (selectedId != openedWith) open = false }
    val selected = options.firstOrNull { it.id == selectedId }
    PickerField(
        value = selected?.label.orEmpty(),
        label = label,
        expanded = open,
        onOpen = {
            openedWith = selectedId
            open = true
        },
        modifier = modifier,
        leadingIcon = selected?.leading,
        enabled = enabled,
    )
    if (open) {
        SecuroBottomSheet(
            onDismiss = { open = false },
            expandedOnly = true
        ) {
            SheetOptionsList(
                label = label,
                options = options,
                selectedId = selectedId,
                onSelect = { id ->
                    open = false
                    onSelect(id)
                },
                searchHint = searchHint,
                create = create.takeIf { searchHint != null },
            )
        }
    }
}

/**
 * The sheet's content: its title, the search field when there is one, and the options. Also used on
 * its own, inside a [SecuroBottomSheet], by fields that only suggest values (the card brand).
 */
@Composable
fun SheetOptionsList(
    label: String,
    options: List<SheetOption>,
    selectedId: String,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier,
    searchHint: String? = null,
    create: CreateFromSearch? = null,
    initialQuery: String = "",
) {
    val dims = MaterialTheme.dims
    var query by rememberSaveable { mutableStateOf(initialQuery) }
    val visible = if (query.isBlank()) options else options.filter {
        it.label.normalizedForSearch().contains(query.normalizedForSearch())
    }
    val createName = if (create != null) nameToCreate(query, options.map { it.label }) else null
    // A failure belongs to the name it was for: a new search (or opening again) forgets it.
    val clearError by rememberUpdatedState(create?.onClearError)
    LaunchedEffect(query) { clearError?.invoke() }
    Column(modifier) {
        SheetTitle(label)
        if (searchHint != null) {
            SecuroTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { Text(searchHint) },
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                trailingIcon = if (query.isNotEmpty()) {
                    {
                        IconButton(onClick = { query = "" }) {
                            Icon(
                                Icons.Rounded.Close,
                                contentDescription = stringResource(R.string.core_ui_clear)
                            )
                        }
                    }
                } else {
                    null
                },
                singleLine = true,
                keyboardOptions = KeyboardOptions(
                    capitalization = KeyboardCapitalization.Words,
                    autoCorrectEnabled = false,
                    imeAction = ImeAction.Search
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = dims.spacing.xl, vertical = dims.spacing.xs),
            )
        }
        LazyColumn(
            Modifier.selectableGroup().navigationBarsPadding().padding(bottom = dims.spacing.l)
        ) {
            if (create != null && createName != null) {
                item(key = CREATE_KEY) {
                    CreateRow(
                        createName,
                        create,
                        Modifier.padding(horizontal = dims.spacing.s)
                    )
                }
            }
            if (visible.isEmpty() && createName == null) {
                item(key = EMPTY_KEY) {
                    Text(
                        stringResource(R.string.core_ui_no_matches, query.trim()),
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(
                            horizontal = dims.spacing.xl,
                            vertical = dims.spacing.m
                        ),
                    )
                }
            }
            items(visible, key = { it.id }) { option ->
                // A radio button first, like every single-choice sheet.
                SheetChoice(
                    option.label,
                    selected = option.id == selectedId,
                    onClick = { onSelect(option.id) },
                    leading = option.leading,
                    trailing = option.onEdit?.let { edit ->
                        {
                            IconButton(onClick = edit) {
                                Icon(
                                    Icons.Rounded.Edit,
                                    contentDescription = stringResource(R.string.core_ui_edit),
                                )
                            }
                        }
                    },
                )
            }
        }
    }
}

/** List keys of the "Create “…”" and "Nothing matches" rows (option ids can't clash with them). */
private const val CREATE_KEY = "create-from-search"
private const val EMPTY_KEY = "no-matches"
