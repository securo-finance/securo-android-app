package com.usesecuro.core.ui.category

import com.usesecuro.core.designsystem.theme.CappedFontScale
import com.usesecuro.core.designsystem.theme.dims
import com.usesecuro.core.ui.form.FullScreenDialogWindow
import com.usesecuro.core.ui.form.SearchField
import com.usesecuro.core.ui.topbar.SecuroTopAppBar
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.selection.selectable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.usesecuro.core.ui.R
import java.text.Normalizer

/**
 * The form's icon field: the current icon on its color, with "Change icon"; tapping opens the
 * full-screen [CategoryIconScreen].
 */
@Composable
fun CategoryIconField(
    icon: String?,
    color: String,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val dims = MaterialTheme.dims
    var open by rememberSaveable { mutableStateOf(false) }
    Row(
        modifier = modifier.clickable { open = true }.padding(vertical = dims.spacing.xs),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(dims.spacing.l),
    ) {
        CategoryAvatar(icon, color, size = dims.avatar.xxl)
        Column(Modifier.weight(1f)) {
            Text(
                stringResource(R.string.core_ui_icon_picker_title),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            val label =
                CategoryIconSections.flatMap { it.icons }.firstOrNull { it.name == icon }?.label
            Text(
                when {
                    label != null -> stringResource(label)
                    isEmojiIcon(icon) -> stringResource(R.string.core_ui_icon_emoji)
                    !icon.isNullOrBlank() -> icon
                    else -> stringResource(R.string.core_ui_icon_none)
                },
                style = MaterialTheme.typography.bodyLarge,
            )
        }
        TextButton(onClick = { open = true }) { Text(stringResource(R.string.core_ui_icon_change)) }
    }
    if (open) {
        CategoryIconScreen(
            selected = icon,
            color = color,
            onSelect = {
                open = false
                onSelect(it)
            },
            onDismiss = { open = false },
        )
    }
}

/**
 * The full-screen icon picker: a top bar with the title and a search button (which turns the title
 * into a field), an Icons/Emoji toggle, and the grid. Icons are the web's lucide set, searchable by
 * name or label; emoji are a curated set searchable by keyword.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CategoryIconScreen(
    selected: String?,
    color: String,
    onSelect: (String) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    val dims = MaterialTheme.dims
    var searching by rememberSaveable { mutableStateOf(false) }
    var query by rememberSaveable { mutableStateOf("") }
    var emojiMode by rememberSaveable { mutableStateOf(isEmojiIcon(selected)) }
    val tint = parseCategoryColor(color) ?: MaterialTheme.colorScheme.primary
    val labels =
        CategoryIconSections.flatMap { it.icons }.associate { it.name to stringResource(it.label) }
    // Both tabs' section titles: the emoji tab adds Sport and Travel, which the icons don't have.
    val sectionTitles = (CategoryIconSections.map { it.title } + CategoryEmojiSections.map { it.title })
        .distinct().associateWith { stringResource(it) }
    val needle = query.normalized()
    val sections = CategoryIconSections.mapNotNull { section ->
        val icons = section.icons.filter {
            needle.isEmpty() || it.name.normalized().contains(needle) || labels.getValue(it.name)
                .normalized().contains(needle)
        }
        if (icons.isEmpty()) null else section to icons
    }
    val emojiSections = CategoryEmojiSections.mapNotNull { section ->
        val found =
            section.emojis.filter { needle.isEmpty() || it.keywords.normalized().contains(needle) }
        if (found.isEmpty()) null else section to found
    }
    val searchHint = stringResource(
        if (emojiMode) R.string.core_ui_icon_search_emoji else R.string.core_ui_icon_search
    )

    fun closeSearch() {
        searching = false
        query = ""
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) {
        CappedFontScale {
            BackHandler(enabled = searching) { closeSearch() }
            FullScreenDialogWindow()
            Scaffold(
                modifier = modifier.fillMaxSize(),
                containerColor = MaterialTheme.colorScheme.background,
                topBar = {
                    SecuroTopAppBar(
                        title = {
                            if (searching) {
                                SearchField(query, { query = it }, searchHint, KeyboardCapitalization.None)
                            } else {
                                Text(stringResource(R.string.core_ui_icon_picker_title))
                            }
                        },
                        onBack = { if (searching) closeSearch() else onDismiss() },
                        actions = {
                            if (searching) {
                                if (query.isNotEmpty()) {
                                    IconButton(onClick = { query = "" }) {
                                        Icon(
                                            Icons.Rounded.Close,
                                            contentDescription = stringResource(R.string.core_ui_clear)
                                        )
                                    }
                                }
                            } else {
                                IconButton(onClick = { searching = true }) {
                                    Icon(
                                        Icons.Rounded.Search,
                                        contentDescription = stringResource(R.string.core_ui_search)
                                    )
                                }
                            }
                        },
                    )
                },
            ) { padding ->
                Column(
                    Modifier.fillMaxSize().padding(top = padding.calculateTopPadding())
                ) {
                    SingleChoiceSegmentedButtonRow(
                        Modifier.fillMaxWidth()
                            .padding(horizontal = dims.spacing.xl, vertical = dims.spacing.s)
                    ) {
                        SegmentedButton(
                            selected = !emojiMode,
                            onClick = { emojiMode = false },
                            shape = SegmentedButtonDefaults.itemShape(0, 2),
                        ) { Text(stringResource(R.string.core_ui_icon_mode_icons)) }
                        SegmentedButton(
                            selected = emojiMode,
                            onClick = { emojiMode = true },
                            shape = SegmentedButtonDefaults.itemShape(1, 2),
                        ) { Text(stringResource(R.string.core_ui_icon_emoji)) }
                    }
                    if (if (emojiMode) emojiSections.isEmpty() else sections.isEmpty()) {
                        Text(
                            stringResource(R.string.core_ui_icon_none_found, query),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(dims.spacing.xl),
                        )
                    }
                    // Each tab keeps its own place: it opens at the chosen item's section (heading
                    // and selection in view) or at its top, and switching tabs never carries one
                    // tab's scroll into the other.
                    val iconGrid = rememberLazyGridState(
                        initialFirstVisibleItemIndex = pickerStartIndex(emojiMode = false, selected)
                    )
                    val emojiGrid = rememberLazyGridState(
                        initialFirstVisibleItemIndex = pickerStartIndex(emojiMode = true, selected)
                    )
                    val gridState = if (emojiMode) emojiGrid else iconGrid
                    // A new search shows its results from the first match.
                    LaunchedEffect(needle) {
                        if (needle.isNotEmpty()) {
                            iconGrid.requestScrollToItem(0)
                            emojiGrid.requestScrollToItem(0)
                        }
                    }
                    LazyVerticalGrid(
                        state = gridState,
                        columns = GridCells.Adaptive(dims.component.iconGridCell),
                        contentPadding = PaddingValues(
                            start = dims.spacing.xl,
                            end = dims.spacing.xl,
                            bottom = padding.calculateBottomPadding() + dims.spacing.xl
                        ),
                        horizontalArrangement = Arrangement.spacedBy(dims.spacing.s),
                        verticalArrangement = Arrangement.spacedBy(dims.spacing.s),
                    ) {
                        if (emojiMode) {
                            emojiSections.forEach { (section, emojis) ->
                                item(
                                    key = "emoji-section-${section.title}",
                                    span = { GridItemSpan(maxLineSpan) },
                                ) {
                                    SectionLabel(sectionTitles.getValue(section.title))
                                }
                                items(emojis, key = { "emoji-${it.emoji}" }) { item ->
                                    PickerCell(
                                        isSelected = item.emoji == selected,
                                        tint = tint,
                                        description = item.emoji,
                                        onClick = { onSelect(item.emoji) },
                                    ) {
                                        Text(item.emoji, style = MaterialTheme.typography.headlineSmall)
                                    }
                                }
                            }
                        } else {
                            sections.forEach { (section, icons) ->
                                item(
                                    key = "section-${section.title}",
                                    span = { GridItemSpan(maxLineSpan) }
                                ) {
                                    SectionLabel(sectionTitles.getValue(section.title))
                                }
                                items(icons, key = { section.title.toString() + it.name }) { icon ->
                                    val isSelected = icon.name == selected
                                    PickerCell(
                                        isSelected = isSelected,
                                        tint = tint,
                                        description = labels.getValue(icon.name),
                                        onClick = { onSelect(icon.name) },
                                    ) {
                                        Icon(
                                            icon.vector,
                                            contentDescription = null,
                                            tint = if (isSelected) Color.White else MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

/** A section heading spanning the grid's width. */
@Composable
private fun SectionLabel(title: String) {
    val dims = MaterialTheme.dims
    Text(
        title,
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(top = dims.spacing.m, bottom = dims.spacing.xs)
            .semantics { heading() },
    )
}

/**
 * Where a tab opens: the flat grid index of the heading of the section holding [selected] (each
 * heading counts as one item before its cells), so the heading and the selection are both in view,
 * or 0 (the tab's top) when [selected] isn't in that tab.
 */
internal fun pickerStartIndex(emojiMode: Boolean, selected: String?): Int {
    if (selected == null) return 0
    val sections = if (emojiMode) {
        CategoryEmojiSections.map { section -> section.emojis.map { it.emoji } }
    } else {
        CategoryIconSections.map { section -> section.icons.map { it.name } }
    }
    var heading = 0
    for (items in sections) {
        if (selected in items) return heading
        heading += 1 + items.size
    }
    return 0
}

/** A square selectable grid cell (icon or emoji): tinted and outlined when chosen. */
@Composable
private fun PickerCell(
    isSelected: Boolean,
    tint: Color,
    description: String,
    onClick: () -> Unit,
    content: @Composable () -> Unit,
) {
    val dims = MaterialTheme.dims
    Box(
        Modifier
            .aspectRatio(1f)
            .background(
                if (isSelected) tint else MaterialTheme.colorScheme.surfaceContainerHighest,
                RoundedCornerShape(dims.corner.mediumLarge)
            )
            .then(
                if (isSelected) Modifier.border(
                    dims.border.selected,
                    MaterialTheme.colorScheme.onSurface,
                    RoundedCornerShape(dims.corner.mediumLarge)
                ) else Modifier
            )
            .selectable(selected = isSelected, role = Role.RadioButton, onClick = onClick)
            .semantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) { content() }
}

private fun String.normalized(): String =
    Normalizer.normalize(trim().lowercase(), Normalizer.Form.NFD).replace(Regex("\\p{M}+"), "")
