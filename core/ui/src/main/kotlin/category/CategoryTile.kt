package com.usesecuro.core.ui.category

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import com.usesecuro.core.designsystem.theme.dims
import com.usesecuro.core.ui.color.readableOn

/**
 * The round tile behind a category's icon: two tones of its color, stronger at the top-start and
 * fading toward the bottom-end, inside a faint ring of the same color. The tonal step gives the tile
 * volume without a shadow (surfaces stay flat at rest), and the ring keeps its edge visible when the
 * color is pale or the page is dark. [content] gets the glyph color, which is the category's own
 * color adjusted to read at 3:1 on the tile (WCAG's minimum for graphics).
 */
@Composable
internal fun CategoryTile(
    color: Color,
    size: Dp,
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.(glyph: Color) -> Unit,
) {
    val surface = MaterialTheme.colorScheme.surface
    val glyph = remember(color, surface) {
        readableOn(color, color.copy(alpha = TILE_TOP_ALPHA), surface, MIN_GLYPH_CONTRAST)
    }
    val brush = remember(color) {
        Brush.linearGradient(listOf(color.copy(alpha = TILE_TOP_ALPHA), color.copy(alpha = TILE_BOTTOM_ALPHA)))
    }
    Box(
        modifier = modifier
            .size(size)
            .background(brush, CircleShape)
            .border(MaterialTheme.dims.border.thin, color.copy(alpha = TILE_RING_ALPHA), CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        content(glyph)
    }
}

/** The tile's tint where it is strongest (top-start). */
private const val TILE_TOP_ALPHA = 0.26f

/** The tile's tint where it fades (bottom-end). */
private const val TILE_BOTTOM_ALPHA = 0.10f

/** The ring that draws the tile's edge. */
private const val TILE_RING_ALPHA = 0.22f

/** WCAG 2.x non-text contrast minimum, for the glyph against the tile. */
private const val MIN_GLYPH_CONTRAST = 3f
