package com.usesecuro.core.ui.badge

import androidx.compose.foundation.layout.PaddingValues
import com.usesecuro.core.designsystem.theme.dims
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.tooling.preview.PreviewLightDark
import com.usesecuro.core.designsystem.theme.SecuroTheme

/** Opacity of a tinted badge's background behind its colored label. */
const val BADGE_TINT_ALPHA = 0.14f

/** A badge's padding and text style. */
enum class BadgeSize {
    /** In list rows, next to a name ("Synced", "Inactive", "p:3"). */
    Small,

    /** A label that stands on its own ("Coming soon", a goal's status, a suggestion's kind). */
    Regular,

    /** A status at the top of a card ("Over budget"). */
    Large,
}

/**
 * The app's pill-shaped badge, used everywhere a short status or tag sits next to content.
 *
 * Tinted by default: [text] in [color] over a light tint of it. For a neutral badge, pass a
 * container color ([containerColor] = `surfaceContainerHighest`, [color] = `onSurfaceVariant`).
 */
@Composable
fun StatusBadge(
    text: String,
    color: Color,
    modifier: Modifier = Modifier,
    containerColor: Color = color.copy(alpha = BADGE_TINT_ALPHA),
    size: BadgeSize = BadgeSize.Small,
) {
    val spacing = MaterialTheme.dims.spacing
    val style: TextStyle =
        if (size == BadgeSize.Large) MaterialTheme.typography.labelMedium else MaterialTheme.typography.labelSmall
    val padding = when (size) {
        BadgeSize.Small -> PaddingValues(horizontal = spacing.xsPlus, vertical = spacing.hairline)
        BadgeSize.Regular -> PaddingValues(horizontal = spacing.s, vertical = spacing.xxs)
        BadgeSize.Large -> PaddingValues(horizontal = spacing.sPlus, vertical = spacing.xs)
    }
    Surface(shape = CircleShape, color = containerColor, modifier = modifier) {
        Text(
            text,
            style = style,
            color = color,
            maxLines = 1,
            softWrap = false,
            modifier = Modifier.padding(padding)
        )
    }
}

@PreviewLightDark
@Composable
private fun StatusBadgePreview() {
    val dims = MaterialTheme.dims
    SecuroTheme {
        Surface {
            Row(
                Modifier.padding(dims.spacing.l),
                horizontalArrangement = Arrangement.spacedBy(dims.spacing.s)
            ) {
                StatusBadge("Synced", SecuroTheme.extendedColors.income)
                StatusBadge(
                    "Inactive",
                    MaterialTheme.colorScheme.onSurfaceVariant,
                    containerColor = MaterialTheme.colorScheme.surfaceContainerHighest
                )
                StatusBadge("Paused", SecuroTheme.extendedColors.warning, size = BadgeSize.Regular)
                StatusBadge("Over budget", MaterialTheme.colorScheme.error, size = BadgeSize.Large)
            }
        }
    }
}
