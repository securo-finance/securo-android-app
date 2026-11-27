package com.usesecuro.core.ui.form

import com.usesecuro.core.designsystem.theme.CappedFontScale
import androidx.compose.ui.platform.LocalFocusManager
import com.usesecuro.core.designsystem.theme.dims
import com.usesecuro.core.ui.topbar.SecuroTopAppBar
import android.os.Build
import android.view.ViewGroup
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuAnchorType
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.WindowCompat
import com.usesecuro.core.ui.R

/**
 * The read-only select field of the pickers: Material's non-editable dropdown anchor, so a tap
 * gives the field's own pressed and focused look (no ripple) and dropdown semantics for TalkBack.
 * [onOpen] shows the full-screen list; no menu is ever shown.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun PickerField(
    value: String,
    label: String,
    expanded: Boolean,
    onOpen: () -> Unit,
    modifier: Modifier = Modifier,
    leadingIcon: (@Composable () -> Unit)? = null,
    enabled: Boolean = true,
    isError: Boolean = false,
    supportingText: (@Composable () -> Unit)? = null,
) {
    // Back from the list, the field lets go of its focus: it stayed outlined as if typed in.
    val focusManager = LocalFocusManager.current
    var wasExpanded by remember { mutableStateOf(expanded) }
    LaunchedEffect(expanded) {
        if (wasExpanded && !expanded) focusManager.clearFocus()
        wasExpanded = expanded
    }
    ExposedDropdownMenuBox(
        expanded = expanded,
        onExpandedChange = { if (enabled && it) onOpen() },
        modifier = modifier,
    ) {
        SecuroTextField(
            value = value,
            onValueChange = {},
            readOnly = true,
            enabled = enabled,
            label = { Text(label) },
            leadingIcon = leadingIcon,
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
            singleLine = true,
            isError = isError,
            supportingText = supportingText,
            modifier = Modifier
                .fillMaxWidth()
                .menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable, enabled),
        )
    }
}

/** A row of a picker list: a group heading or an item. */
private sealed interface PickerEntry<out T> {
    data class Header(val name: String) : PickerEntry<Nothing>

    data class Item<T>(val value: T) : PickerEntry<T>
}

/**
 * The full-screen list behind the app's select fields (currency, category): Back, a title and a
 * search button in the top bar; search turns the title into a field. Items can be grouped under
 * sticky headings ([groupOf], items already in group order). Opens scrolled to the selection.
 * Back leaves search first, then closes. With [create], a search no option is named after
 * ([nameOf], ignoring case and accents) offers "Create “…”" first.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun <T> PickerScreen(
    title: String,
    searchHint: String,
    items: List<T>,
    key: (T) -> Any,
    matches: (item: T, query: String) -> Boolean,
    isSelected: (T) -> Boolean,
    emptyText: (query: String) -> String,
    onSelect: (T) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    searchCapitalization: KeyboardCapitalization = KeyboardCapitalization.Sentences,
    groupOf: ((T) -> String?)? = null,
    create: CreateFromSearch? = null,
    nameOf: (T) -> String? = { null },
    row: @Composable (item: T, selected: Boolean, onClick: () -> Unit) -> Unit,
) {
    val dims = MaterialTheme.dims
    var searching by rememberSaveable { mutableStateOf(false) }
    var query by rememberSaveable { mutableStateOf("") }
    val entries = remember(items, query, groupOf) {
        val visible = items.filter { query.isBlank() || matches(it, query) }
        buildList {
            var lastGroup: String? = null
            visible.forEachIndexed { index, item ->
                val group = groupOf?.invoke(item)
                if (group != null && (index == 0 || group != lastGroup)) add(
                    PickerEntry.Header(
                        group
                    )
                )
                lastGroup = group
                add(PickerEntry.Item(item))
            }
        }
    }
    val createName = if (create != null) nameToCreate(query, items.mapNotNull(nameOf)) else null
    // A failure belongs to the name it was for: a new search (or opening again) forgets it.
    val clearError by rememberUpdatedState(create?.onClearError)
    LaunchedEffect(query) { clearError?.invoke() }
    val listState = rememberLazyListState(
        initialFirstVisibleItemIndex = entries.indexOfFirst {
            it is PickerEntry.Item && isSelected(
                it.value
            )
        }.coerceAtLeast(0),
    )

    fun closeSearch() {
        searching = false
        query = ""
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        ),
    ) {
        // A window of its own: cap the text like the main window (MainActivity's CappedFontScale).
        CappedFontScale {
            BackHandler(enabled = searching) { closeSearch() }

            FullScreenDialogWindow()

            Scaffold(
                modifier = modifier.fillMaxSize(),
                // The page background, like every other screen (rows are transparent).
                containerColor = MaterialTheme.colorScheme.background,
                topBar = {
                    SecuroTopAppBar(
                        title = {
                            if (searching) {
                                SearchField(
                                    query,
                                    onQueryChange = { query = it },
                                    hint = searchHint,
                                    capitalization = searchCapitalization
                                )
                            } else {
                                Text(title)
                            }
                        },
                        onBack = { if (searching) closeSearch() else onDismiss() },
                        actions = {
                            if (!searching) {
                                IconButton(onClick = { searching = true }) {
                                    Icon(
                                        Icons.Rounded.Search,
                                        contentDescription = stringResource(R.string.core_ui_search)
                                    )
                                }
                            } else if (query.isNotEmpty()) {
                                IconButton(onClick = { query = "" }) {
                                    Icon(
                                        Icons.Rounded.Close,
                                        contentDescription = stringResource(R.string.core_ui_clear)
                                    )
                                }
                            }
                        },
                    )
                },
            ) { padding ->
                if (entries.isEmpty() && createName == null) {
                    Text(
                        text = emptyText(query.trim()),
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(padding).padding(dims.spacing.xl),
                    )
                } else {
                    LazyColumn(
                        state = listState,
                        contentPadding = PaddingValues(bottom = padding.calculateBottomPadding()),
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(top = padding.calculateTopPadding())
                            .imePadding(),
                    ) {
                        if (create != null && createName != null) {
                            item(key = CREATE_KEY, contentType = "create") {
                                CreateRow(
                                    createName,
                                    create
                                )
                            }
                        }
                        entries.forEach { entry ->
                            when (entry) {
                                is PickerEntry.Header -> stickyHeader(
                                    key = "header-${entry.name}",
                                    contentType = "header"
                                ) {
                                    GroupHeader(entry.name)
                                }

                                is PickerEntry.Item -> item(
                                    key = key(entry.value),
                                    contentType = "item"
                                ) {
                                    row(
                                        entry.value,
                                        isSelected(entry.value)
                                    ) { onSelect(entry.value) }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * Makes the dialog's window cover the whole screen, behind the status and navigation bars like
 * the app's other screens (the content handles the insets), with bar icons that suit the theme.
 * A dialog window otherwise wraps its content and stops at the system bars.
 */
@Composable
internal fun FullScreenDialogWindow() {
    val view = LocalView.current
    val window = (view.parent as? DialogWindowProvider)?.window ?: return
    val lightBars = MaterialTheme.colorScheme.background.luminance() > LIGHT_LUMINANCE
    SideEffect {
        window.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
        window.attributes = window.attributes.apply {
            layoutInDisplayCutoutMode =
                WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) fitInsetsTypes = 0
        }
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) {
            @Suppress("DEPRECATION")
            window.addFlags(WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS)
        }
        WindowCompat.getInsetsController(window, view).apply {
            isAppearanceLightStatusBars = lightBars
            isAppearanceLightNavigationBars = lightBars
        }
    }
}

@Composable
private fun GroupHeader(name: String) {
    val dims = MaterialTheme.dims
    Surface(color = MaterialTheme.colorScheme.background, modifier = Modifier.fillMaxWidth()) {
        Text(
            name,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier
                .padding(horizontal = dims.spacing.l, vertical = dims.spacing.s)
                .semantics { heading() },
        )
    }
}

@Composable
internal fun SearchField(
    query: String,
    onQueryChange: (String) -> Unit,
    hint: String,
    capitalization: KeyboardCapitalization
) {
    val focusRequester = remember { FocusRequester() }
    LaunchedEffect(Unit) { focusRequester.requestFocus() }
    SecuroFilledTextField(
        value = query,
        onValueChange = onQueryChange,
        placeholder = { Text(hint) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(
            capitalization = capitalization,
            autoCorrectEnabled = false,
            imeAction = ImeAction.Search
        ),
        keyboardActions = KeyboardActions(onSearch = { this.defaultKeyboardAction(ImeAction.Done) }),
        colors = TextFieldDefaults.colors(
            focusedContainerColor = Color.Transparent,
            unfocusedContainerColor = Color.Transparent,
            focusedIndicatorColor = Color.Transparent,
            unfocusedIndicatorColor = Color.Transparent,
        ),
        modifier = Modifier
            .fillMaxWidth()
            .focusRequester(focusRequester),
    )
}

/** The list key of the "Create “…”" row (item keys are ids, so it can't clash). */
private const val CREATE_KEY = "create-from-search"

/** Above this the surface is light, so system bars get dark icons. */
private const val LIGHT_LUMINANCE = 0.5f
