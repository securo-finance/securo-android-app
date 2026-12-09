package com.usesecuro.core.ui.chip

import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.tooling.preview.PreviewLightDark
import androidx.compose.ui.util.lerp
import com.usesecuro.core.designsystem.theme.SecuroTheme
import com.usesecuro.core.designsystem.theme.SelectMotion
import com.usesecuro.core.designsystem.theme.dims

/**
 * A choice chip whose selection is never told by its tint alone: the selected chip carries a
 * leading check, as Material's filter chips do, so it reads like a ticked box (WCAG 1.4.1).
 *
 * The check grows and fades in on [SelectMotion] while the chip widens on the same spring, and it
 * leaves the same way, so the chips beside it slide instead of jumping. For chips with their own
 * leading glyph (a category, Tune, Sort) or a dropdown arrow, use Material's chip directly.
 */
@Composable
fun SecuroFilterChip(
    selected: Boolean,
    onClick: () -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val target = if (selected) 1f else 0f
    val scale by animateFloatAsState(target, SelectMotion.scale, label = "chipCheckScale")
    val alpha by animateFloatAsState(target, SelectMotion.fade, label = "chipCheckAlpha")
    // The check stays in its slot until it has faded out, so leaving animates too.
    val showCheck = selected || alpha > 0f
    FilterChip(
        selected = selected,
        onClick = onClick,
        label = { Text(label) },
        modifier = modifier.animateContentSize(SelectMotion.size),
        enabled = enabled,
        leadingIcon = if (showCheck) {
            {
                Icon(
                    Icons.Rounded.Check,
                    contentDescription = null,
                    modifier = Modifier
                        .size(FilterChipDefaults.IconSize)
                        .graphicsLayer {
                            val s = lerp(SelectMotion.INITIAL_SCALE, 1f, scale.coerceIn(0f, 1f))
                            scaleX = s
                            scaleY = s
                            this.alpha = alpha.coerceIn(0f, 1f)
                        },
                )
            }
        } else {
            null
        },
    )
}

@PreviewLightDark
@Composable
private fun SecuroFilterChipPreview() {
    SecuroTheme {
        Surface {
            val dims = MaterialTheme.dims
            Row(
                Modifier.padding(dims.spacing.l),
                horizontalArrangement = Arrangement.spacedBy(dims.spacing.s),
            ) {
                SecuroFilterChip(selected = true, onClick = {}, label = "Pending")
                SecuroFilterChip(selected = false, onClick = {}, label = "Flagged")
                SecuroFilterChip(selected = false, onClick = {}, label = "Unpaid", enabled = false)
            }
        }
    }
}
