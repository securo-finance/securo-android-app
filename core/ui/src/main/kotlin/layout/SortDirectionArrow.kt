package com.usesecuro.core.ui.layout

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import com.usesecuro.core.designsystem.theme.ExpandMotion

/**
 * The direction of a sort: up while [ascending], and half a turn on [ExpandMotion] to point down
 * when the order flips, so the eye sees the list's order reverse instead of one arrow being swapped
 * for another in a single frame. Pass a [contentDescription] when nothing else around it says the
 * direction.
 */
@Composable
fun SortDirectionArrow(
    ascending: Boolean,
    modifier: Modifier = Modifier,
    contentDescription: String? = null,
    tint: Color = LocalContentColor.current,
) {
    val rotation by animateFloatAsState(
        if (ascending) 0f else ExpandMotion.OPEN_ROTATION,
        ExpandMotion.turn,
        label = "sortDirection",
    )
    Icon(
        Icons.Rounded.ArrowUpward,
        contentDescription = contentDescription,
        tint = tint,
        modifier = modifier.rotate(rotation),
    )
}
