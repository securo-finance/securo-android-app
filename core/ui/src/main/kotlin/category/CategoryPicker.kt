package com.usesecuro.core.ui.category

import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.runtime.remember
import com.usesecuro.core.designsystem.theme.dims
import com.usesecuro.core.designsystem.theme.AVATAR_ICON_RATIO
import com.usesecuro.core.ui.color.parseHexColor
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import com.usesecuro.core.ui.R
import com.usesecuro.core.common.text.normalizedForSearch
import com.usesecuro.core.ui.form.CreateFromSearch
import com.usesecuro.core.ui.form.PickerField
import com.usesecuro.core.ui.form.PickerScreen

/** A category as pickers show it; features map their own models to this. */
@Immutable
data class CategoryOption(
    val id: String,
    val name: String,
    /** `#RRGGBB`. */
    val color: String,
    val groupName: String? = null,
    /** Lucide name, as Securo stores it. */
    val icon: String? = null,
)

/**
 * Category field. It shows the selected category; tapping it opens a full-screen list grouped
 * like the web's category select (`<optgroup>` per group), searchable by name ignoring case and
 * accents. [emptyText] is shown when nothing matches. With [create], a search no category is named
 * after offers to create it; the list stays open until [selectedId] changes to the new one.
 */
@Composable
fun CategoryPicker(
    selectedId: String?,
    options: List<CategoryOption>,
    onSelect: (CategoryOption) -> Unit,
    label: String,
    searchHint: String,
    emptyText: String,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    isError: Boolean = false,
    supportingText: (@Composable () -> Unit)? = null,
    title: String = stringResource(R.string.core_ui_category_title),
    create: CreateFromSearch? = null,
) {
    val dims = MaterialTheme.dims
    var open by rememberSaveable { mutableStateOf(false) }
    // The selection the list opened with: a different one while it's open is a created category.
    var openedWith by rememberSaveable { mutableStateOf(selectedId) }
    LaunchedEffect(selectedId) { if (selectedId != openedWith) open = false }
    val selected = options.firstOrNull { it.id == selectedId }

    PickerField(
        value = selected?.name.orEmpty(),
        label = label,
        expanded = open,
        onOpen = {
            openedWith = selectedId
            open = true
        },
        modifier = modifier,
        leadingIcon = selected?.let { option ->
            {
                CategoryAvatar(
                    option.icon,
                    option.color,
                    size = dims.avatar.tiny
                )
            }
        },
        enabled = enabled,
        isError = isError,
        supportingText = supportingText,
    )

    if (open) {
        CategoryListScreen(
            selectedId = selectedId,
            options = options,
            onSelect = { option ->
                option?.let(onSelect)
                open = false
            },
            onDismiss = { open = false },
            searchHint = searchHint,
            emptyText = emptyText,
            title = title,
            create = create,
        )
    }
}

/**
 * The full-screen category list [CategoryPicker] opens, on its own: for screens that pick a
 * category without a form field (a filter). Grouped like the web's select and searchable ignoring
 * case and accents. [allLabel] adds a first row with no category ("All categories"), which selects
 * `null`; it's the selected one when [selectedId] is `null`.
 */
@Composable
fun CategoryListScreen(
    selectedId: String?,
    options: List<CategoryOption>,
    onSelect: (CategoryOption?) -> Unit,
    onDismiss: () -> Unit,
    searchHint: String,
    emptyText: String,
    modifier: Modifier = Modifier,
    title: String = stringResource(R.string.core_ui_category_title),
    allLabel: String? = null,
    create: CreateFromSearch? = null,
) {
    // A heading starts wherever the group changes, so each group's categories must sit together
    // (in the order given; groups in the order they first appear).
    val items: List<CategoryOption?> = remember(options, allLabel) {
        val grouped = options.groupBy { it.groupName }.values.flatten()
        if (allLabel != null) listOf(null) + grouped else grouped
    }
    PickerScreen(
        title = title,
        searchHint = searchHint,
        items = items,
        key = { it?.id ?: ALL_KEY },
        matches = { option, query ->
            (option?.name ?: allLabel.orEmpty()).normalizedForSearch()
                .contains(query.normalizedForSearch())
        },
        isSelected = { it?.id == selectedId && (it != null || allLabel != null) },
        emptyText = { emptyText },
        onSelect = onSelect,
        onDismiss = onDismiss,
        groupOf = { it?.groupName },
        create = create,
        nameOf = { it?.name },
        modifier = modifier,
    ) { option, isSelected, onClick ->
        ListItem(
            // Transparent over the picker's page background.
            colors = ListItemDefaults.colors(containerColor = Color.Transparent),
            modifier = Modifier.clickable(onClick = onClick),
            leadingContent = option?.let { { CategoryAvatar(it.icon, it.color) } },
            trailingContent = if (isSelected) {
                {
                    Icon(
                        Icons.Rounded.Check,
                        contentDescription = stringResource(R.string.core_ui_selected)
                    )
                }
            } else {
                null
            },
            content = { Text(option?.name ?: allLabel.orEmpty()) },
        )
    }
}

/** The list key of the "All categories" row (category ids are UUIDs, so it can't clash). */
private const val ALL_KEY = "all-categories"

/** The category's icon on a tint of its color, like the web's category badge; an emoji is drawn as text. */
@Composable
fun CategoryAvatar(
    icon: String?,
    color: String,
    modifier: Modifier = Modifier,
    size: Dp = MaterialTheme.dims.avatar.medium
) {
    val tint = parseCategoryColor(color) ?: MaterialTheme.colorScheme.outline
    if (isEmojiIcon(icon)) {
        EmojiAvatar(icon.orEmpty(), tint, modifier, size)
    } else {
        TintedAvatar(categoryIcon(icon), tint, modifier, size)
    }
}

/** An emoji category icon, drawn as text on the same tinted circle as [TintedAvatar]. */
@Composable
private fun EmojiAvatar(
    emoji: String,
    color: Color,
    modifier: Modifier = Modifier,
    size: Dp = MaterialTheme.dims.avatar.medium
) {
    Box(
        modifier = modifier
            .size(size)
            .background(color.copy(alpha = AVATAR_TINT_ALPHA), CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            emoji,
            fontSize = with(LocalDensity.current) { (size * EMOJI_AVATAR_RATIO).toSp() },
        )
    }
}

/**
 * An icon on a tint of [color] in a circle: the look of every list avatar (categories, goals), so
 * a row with its own icon set still matches them.
 */
@Composable
fun TintedAvatar(
    icon: ImageVector,
    color: Color,
    modifier: Modifier = Modifier,
    size: Dp = MaterialTheme.dims.avatar.medium
) {
    Box(
        modifier = modifier
            .size(size)
            .background(color.copy(alpha = AVATAR_TINT_ALPHA), CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            icon,
            contentDescription = null,
            tint = color,
            modifier = Modifier.size(size * AVATAR_ICON_RATIO)
        )
    }
}

/** How strong an avatar's background tint is. */
private const val AVATAR_TINT_ALPHA = 0.18f

/** Emoji carry internal padding, so they sit a touch larger than a Material icon's ratio. */
private const val EMOJI_AVATAR_RATIO = 0.62f

/** `#RRGGBB` to a color, or `null`. */
fun parseCategoryColor(hex: String?): Color? = parseHexColor(hex)
