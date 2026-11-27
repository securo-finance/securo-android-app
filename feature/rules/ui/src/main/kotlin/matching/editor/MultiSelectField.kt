package com.usesecuro.feature.rules.ui.matching.editor

import com.usesecuro.core.ui.sheet.SheetTitle
import com.usesecuro.core.ui.form.SecuroTextField
import com.usesecuro.core.designsystem.theme.dims
import com.usesecuro.core.ui.sheet.SecuroBottomSheet
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowDropDown
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import com.usesecuro.feature.rules.ui.R
import com.usesecuro.feature.rules.ui.normalized

/**
 * A read-only field naming what's chosen (or [anyText] when nothing is); tapping it opens a
 * searchable checklist in a bottom sheet.
 */
@Composable
internal fun MultiSelectField(
    label: String,
    anyText: String,
    options: List<PickOption>,
    selected: List<String>,
    onChange: (List<String>) -> Unit,
    modifier: Modifier = Modifier,
) {
    var open by rememberSaveable { mutableStateOf(false) }
    val names = options.associate { it.id to it.label }
    Box(modifier) {
        SecuroTextField(
            value = if (selected.isEmpty()) anyText else selected.joinToString(", ") {
                names[it] ?: "?"
            },
            onValueChange = {},
            readOnly = true,
            singleLine = true,
            label = { Text(label) },
            trailingIcon = { Icon(Icons.Rounded.ArrowDropDown, contentDescription = null) },
            modifier = Modifier.fillMaxWidth(),
        )
        // The field is only a label: the whole of it opens the list.
        Box(
            Modifier
                .matchParentSize()
                .clickable(role = Role.Button, onClickLabel = label) { open = true })
    }
    if (open) {
        ChecklistSheet(title = label, options = options, selected = selected, onDone = { chosen ->
            open = false
            onChange(chosen)
        }, onDismiss = { open = false })
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ChecklistSheet(
    title: String,
    options: List<PickOption>,
    selected: List<String>,
    onDone: (List<String>) -> Unit,
    onDismiss: () -> Unit
) {
    val dims = MaterialTheme.dims
    var chosen by rememberSaveable { mutableStateOf(selected) }
    var query by rememberSaveable { mutableStateOf("") }
    val needle = query.normalized()
    val shown = options.filter { needle.isEmpty() || it.label.normalized().contains(needle) }
    SecuroBottomSheet(onDismiss = onDismiss, expandedOnly = true) {
        Column(
            Modifier
                .navigationBarsPadding()
                .imePadding()
                .padding(bottom = dims.spacing.l),
            verticalArrangement = Arrangement.spacedBy(dims.spacing.s)
        ) {
            SheetTitle(
                title,
                action = if (chosen.isNotEmpty()) {
                    {
                        TextButton(onClick = { chosen = emptyList() }) {
                            Text(stringResource(R.string.feature_rules_ui_match_clear))
                        }
                    }
                } else {
                    null
                },
            )
            if (options.size > SEARCH_FROM) {
                SecuroTextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = { Text(stringResource(R.string.feature_rules_ui_match_search)) },
                    leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                    singleLine = true,
                    shape = RoundedCornerShape(dims.corner.searchField),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = dims.spacing.l),
                )
            }
            LazyColumn(Modifier.weight(1f, fill = false)) {
                items(shown, key = { it.id }) { option ->
                    val checked = option.id in chosen
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .toggleable(
                                value = checked,
                                role = Role.Checkbox,
                                onValueChange = {
                                    chosen = if (it) chosen + option.id else chosen - option.id
                                })
                            .padding(horizontal = dims.spacing.l, vertical = dims.spacing.xs),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Checkbox(
                            checked = checked,
                            onCheckedChange = null,
                            modifier = Modifier.padding(dims.spacing.m)
                        )
                        Text(
                            option.label,
                            style = MaterialTheme.typography.bodyLarge,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
            Button(
                onClick = { onDone(chosen) }, modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = dims.spacing.xl)
            ) { Text(stringResource(R.string.feature_rules_ui_match_done)) }
        }
    }
}

private const val SEARCH_FROM = 8
