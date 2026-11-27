package com.usesecuro.core.ui.form

import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.layout
import androidx.compose.ui.text.style.TextOverflow
import com.usesecuro.core.designsystem.theme.dims

/**
 * A segmented button's label: one line, shrinking (to [MIN_SCALE] of its size) before it's cut,
 * so a long label ("Nicht angegeben", large text) neither wraps the button taller nor spills
 * out of its segment.
 *
 * Material measures the label with the segment's whole width and then puts the check icon's
 * slot beside it (`SegmentedButtonContentMeasurePolicy`), so the label is measured that much
 * narrower here; otherwise it believed it fit and the icon pushed it past the edge.
 */
@Composable
fun SegmentedLabel(text: String, modifier: Modifier = Modifier) {
    val size = LocalTextStyle.current.fontSize
    val iconSlot = SegmentedButtonDefaults.IconSize + MaterialTheme.dims.spacing.s
    Text(
        text,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        autoSize = TextAutoSize.StepBased(minFontSize = size * MIN_SCALE, maxFontSize = size),
        modifier = modifier.layout { measurable, constraints ->
            val narrowed = if (constraints.hasBoundedWidth) {
                constraints.copy(
                    minWidth = 0,
                    maxWidth = (constraints.maxWidth - iconSlot.roundToPx()).coerceAtLeast(0),
                )
            } else {
                constraints
            }
            val placeable = measurable.measure(narrowed)
            layout(placeable.width, placeable.height) { placeable.place(0, 0) }
        },
    )
}

/** How far a segmented label may shrink (a share of its size). */
private const val MIN_SCALE = 0.7f
