package com.usesecuro.core.designsystem.component

import com.usesecuro.core.designsystem.theme.listItemMotion
import com.usesecuro.core.designsystem.theme.dims
import com.usesecuro.core.designsystem.theme.contentWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.OutlinedCard
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridItemSpanScope
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.usesecuro.core.designsystem.theme.Dims

/*
 * Lists as grids: one column on phones and narrow windows (as a centered list), two once the
 * content is wide (a tablet in landscape), headings and cards across both. A screen's list is a
 * `LazyVerticalGrid(GridCells.Fixed(dims.listColumns(maxWidth)))` inside a `BoxWithConstraints`,
 * padded by [listSidePadding], with [fullLineItem] (or `stickyHeader`, which spans the line) for
 * what isn't a row.
 */

/** Columns for a screen's list: two from `twoColumnMinWidth` of content, else one. */
fun Dims.listColumns(width: Dp): Int = if (width >= layout.twoColumnMinWidth) 2 else 1

/**
 * Side padding that centers a list of [columns] in [width]: at most `contentMaxWidth` wide for one
 * column (0 on phones), `twoColumnMaxWidth` for two, whose cards keep a margin from the edges.
 */
fun Dims.listSidePadding(width: Dp, columns: Int): Dp {
    val max = if (columns > 1) layout.twoColumnMaxWidth else layout.contentMaxWidth
    val least = if (columns > 1) spacing.l else 0.dp
    return ((width - max) / 2).coerceAtLeast(least)
}

/** Room between two columns of rows. */
fun Dims.listColumnGap(columns: Int): Dp = if (columns > 1) spacing.l else 0.dp

/** A grid item across every column. */
val FullLineSpan: LazyGridItemSpanScope.() -> GridItemSpan = { GridItemSpan(maxLineSpan) }

/**
 * A line across a grid of tiles whose content pads itself like a list's ([side] on each side):
 * drawn out over the grid's own [side] padding, so the content's edges line up with the tiles'.
 * [moving] lines glide with the rows around them when the list changes ([listItemMotion]).
 */
fun LazyGridScope.edgeToEdgeItem(key: Any, side: Dp, moving: Boolean = false, content: @Composable () -> Unit) {
    item(key = key, span = FullLineSpan) {
        Column(
            (if (moving) listItemMotion() else Modifier)
                .fillMaxWidth()
                .layout { measurable, constraints ->
                    val bleed = side.roundToPx()
                    val width = constraints.maxWidth + bleed * 2
                    val placeable = measurable.measure(constraints.copy(minWidth = width, maxWidth = width))
                    layout(constraints.maxWidth, placeable.height) { placeable.place(-bleed, 0) }
                },
        ) { content() }
    }
}

/**
 * A heading, card or message across every column, centered in the line like a list's. [moving]
 * lines glide with the rows around them when the list changes ([listItemMotion]).
 */
fun LazyGridScope.fullLineItem(
    key: Any,
    contentType: Any? = null,
    moving: Boolean = false,
    content: @Composable () -> Unit,
) {
    item(key = key, span = FullLineSpan, contentType = contentType) {
        Box(
            (if (moving) listItemMotion() else Modifier).fillMaxWidth(),
            contentAlignment = Alignment.TopCenter,
        ) { content() }
    }
}

/**
 * A list item: a row with its divider in a list, or a card (no divider) in a two-column grid,
 * where rows side by side would read as one wide row. [content] leaves its divider out when
 * [asCard].
 */
@Composable
fun ListItemContainer(
    asCard: Boolean,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    if (asCard) {
        // Outlined on a raised surface: surfaceContainerLow is the page's own color in dark themes.
        OutlinedCard(
            modifier = modifier
                .fillMaxWidth()
                .padding(vertical = MaterialTheme.dims.spacing.xs),
            colors = CardDefaults.outlinedCardColors(
                containerColor = MaterialTheme.colorScheme.surfaceContainer,
                contentColor = MaterialTheme.colorScheme.onSurface,
            ),
            border = BorderStroke(
                MaterialTheme.dims.border.thin,
                MaterialTheme.colorScheme.outlineVariant
            ),
            content = content,
        )
    } else {
        Column(modifier.contentWidth(), content = content)
    }
}

/**
 * A square-like tile in a grid of tiles (Transactions and Accounts on wide windows): an outlined
 * card like [ListItemContainer]'s, highlighted when [selected]. [content] fills the card, so a
 * click on [content] covers all of it; put [atLeastSquare] on it to keep the tile square-like.
 */
@Composable
fun TileCard(
    modifier: Modifier = Modifier,
    selected: Boolean = false,
    content: @Composable ColumnScope.() -> Unit,
) {
    val dims = MaterialTheme.dims
    OutlinedCard(
        modifier = modifier.fillMaxWidth(),
        colors = CardDefaults.outlinedCardColors(
            containerColor = if (selected) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceContainer,
            contentColor = MaterialTheme.colorScheme.onSurface,
        ),
        border = BorderStroke(
            if (selected) dims.border.selected else dims.border.thin,
            if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
        ),
        content = content,
    )
}

/**
 * At least [heightRatio] × its width tall (1, a square), and taller when the content needs it. In a
 * lazy grid the height is unbounded, so this minimum is what a `weight` inside fills up to: content
 * after a weighted spacer ends at the bottom of the tile. A tile with nothing at its bottom takes a
 * lower ratio ([SHORT_TILE_RATIO]), so it isn't left half empty.
 */
fun Modifier.atLeastSquare(heightRatio: Float = 1f): Modifier = layout { measurable, constraints ->
    val minHeight = (constraints.maxWidth * heightRatio).toInt()
    // Never above the height it may take: a bounded parent with less room left would throw.
    val placeable = measurable.measure(
        constraints.copy(minHeight = maxOf(constraints.minHeight, minHeight).coerceAtMost(constraints.maxHeight)),
    )
    layout(placeable.width, placeable.height) { placeable.place(0, 0) }
}

/** A tile with only text at its top (a hub's module, a plugin's report): a bit shorter than square. */
const val SHORT_TILE_RATIO = 0.8f

/** A tile with little more than a name (a category, a payee): shorter still, so it isn't half empty. */
const val COMPACT_TILE_RATIO = 0.6f

/**
 * A list's empty or no-match message: on expanded windows (a tablet in landscape) centered in the
 * page, both ways, instead of at the list's top; elsewhere where the list puts it.
 */
fun LazyListScope.emptyStateItem(key: Any, content: @Composable () -> Unit) {
    item(key = key) {
        if (isExpandedWindow()) {
            Box(Modifier.fillParentMaxSize(), contentAlignment = Alignment.Center) { content() }
        } else {
            content()
        }
    }
}

/**
 * A grid's empty or no-match message across every column: on expanded windows centered in the page
 * ([pageHeight], the grid's own height), elsewhere at the top like a list's.
 */
fun LazyGridScope.emptyStateItem(key: Any, pageHeight: Dp, content: @Composable () -> Unit) {
    item(key = key, span = FullLineSpan) {
        val expanded = isExpandedWindow()
        Box(
            if (expanded) Modifier.fillMaxWidth().heightIn(min = pageHeight) else Modifier.fillMaxWidth(),
            contentAlignment = if (expanded) Alignment.Center else Alignment.TopCenter,
        ) { content() }
    }
}
