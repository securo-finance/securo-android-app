package com.usesecuro.core.ui.layout

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import com.usesecuro.core.designsystem.theme.ExpandMotion

/**
 * The chevron of a part that opens and closes in place: it points down while closed and turns half
 * a turn on [ExpandMotion] to point up while [expanded], so the movement shows the answer to the
 * tap. Decorative: the row it sits in says whether the part is open (a state description, or the
 * visible content).
 */
@Composable
fun ExpandChevron(
    expanded: Boolean,
    modifier: Modifier = Modifier,
    tint: Color = LocalContentColor.current,
) {
    val rotation by animateFloatAsState(
        if (expanded) ExpandMotion.OPEN_ROTATION else 0f,
        ExpandMotion.turn,
        label = "expandChevron",
    )
    Icon(
        Icons.Rounded.ExpandMore,
        contentDescription = null,
        tint = tint,
        modifier = modifier.rotate(rotation),
    )
}
