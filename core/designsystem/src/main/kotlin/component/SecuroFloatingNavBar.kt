package com.usesecuro.core.designsystem.component

import androidx.compose.ui.unit.dp
import androidx.compose.ui.graphics.Color
import com.usesecuro.core.designsystem.theme.AtDefaultSize
import com.usesecuro.core.designsystem.theme.dims
import androidx.annotation.DrawableRes
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.runtime.remember
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import com.usesecuro.core.designsystem.theme.IndicatorMotion
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

@Immutable
data class FloatingNavItem(
    /** The icon while another item is selected: an outline, where the glyph has one. */
    @DrawableRes val icon: Int,
    val label: String,
    /** A count shown on the icon, e.g. changes waiting to sync; `null` or 0 hides it. */
    val badge: Int? = null,
    /** The icon while this item is selected: the filled glyph. */
    @DrawableRes val selectedIcon: Int = icon,
)

/**
 * A floating, pill-shaped navigation bar (Telegram-style): a rounded capsule over the content,
 * which scrolls behind it. The selected item fills its icon, sits on a tinted pill and takes the
 * primary color, so the selection never rests on color alone (WCAG 1.4.1).
 *
 * With a [backdrop] (the content marked with [glassBackdropSource]) the capsule is frosted glass:
 * the content behind it shows through, blurred and tinted with the surface color (Android 12+;
 * older versions get a nearly opaque surface). Without one it is solid.
 */
@Composable
fun SecuroFloatingNavBar(
    items: List<FloatingNavItem>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    backdrop: GlassBackdrop? = null,
) {
    // Fixed chrome: the phone's display and font size settings don't enlarge it (labels have no room).
    AtDefaultSize {
        val dims = MaterialTheme.dims
        val haptics = LocalHapticFeedback.current
        val surface = MaterialTheme.colorScheme.surface
        val glass = if (backdrop != null) {
            Modifier.glassBackground(
                backdrop = backdrop,
                shape = CircleShape,
                tint = surface.copy(alpha = GLASS_TINT_ALPHA),
                fallback = surface.copy(alpha = GLASS_FALLBACK_ALPHA),
                blurRadius = dims.layout.floatingNavBarBlur,
            )
        } else {
            Modifier
        }
        Surface(
            modifier = modifier.fillMaxWidth().height(dims.layout.floatingNavBarHeight).then(glass),
            shape = CircleShape,
            color = if (backdrop != null) Color.Transparent else surface,
            tonalElevation = if (backdrop != null) 0.dp else dims.layout.floatingNavBarTonalElevation,
            shadowElevation = if (backdrop != null) 0.dp else dims.layout.floatingNavBarShadowElevation,
            border = BorderStroke(
                dims.border.thin,
                MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)
            ),
        ) {
            BoxWithConstraints(Modifier.padding(dims.spacing.s)) {
                val itemWidth = maxWidth / items.size.coerceAtLeast(1)
                Row(
                    Modifier.fillMaxSize().selectableGroup(),
                    horizontalArrangement = Arrangement.Start
                ) {
                    items.forEachIndexed { index, item ->
                        NavItem(
                            item = item,
                            selected = index == selectedIndex,
                            onClick = {
                                if (index != selectedIndex) haptics.performHapticFeedback(
                                    HapticFeedbackType.SegmentTick
                                )
                                onSelect(index)
                            },
                            modifier = Modifier.width(itemWidth).fillMaxHeight(),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun NavItem(
    item: FloatingNavItem,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val dims = MaterialTheme.dims
    val color by animateColorAsState(
        if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
        label = "navItemColor",
    )
    val indicatorWidth by animateFloatAsState(
        if (selected) 1f else IndicatorMotion.INITIAL_WIDTH,
        IndicatorMotion.width,
        label = "navIndicatorWidth",
    )
    val indicatorAlpha by animateFloatAsState(
        if (selected) 1f else 0f,
        IndicatorMotion.fade,
        label = "navIndicatorAlpha",
    )
    val indicatorColor = MaterialTheme.colorScheme.primary.copy(alpha = NAV_INDICATOR_ALPHA)
    // The whole item takes the tap (a wide target), but the ripple shows on the pill, where the
    // selection lands, instead of a grey capsule across the item.
    val interactions = remember { MutableInteractionSource() }
    Column(
        modifier = modifier
            .selectable(
                selected = selected,
                role = Role.Tab,
                interactionSource = interactions,
                indication = null,
                onClick = onClick,
            ),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Box(
            Modifier
                .size(dims.layout.navIndicatorWidth, dims.layout.navIndicatorHeight)
                .clip(CircleShape)
                .indication(interactions, ripple())
                .drawBehind {
                    if (indicatorAlpha > 0f) {
                        val width = size.width * indicatorWidth
                        drawRoundRect(
                            color = indicatorColor,
                            topLeft = Offset((size.width - width) / 2, 0f),
                            size = Size(width, size.height),
                            cornerRadius = CornerRadius(size.height / 2),
                            alpha = indicatorAlpha,
                        )
                    }
                },
            contentAlignment = Alignment.Center,
        ) {
            BadgedBox(
                badge = {
                    val count = item.badge ?: 0
                    if (count > 0) Badge { Text(if (count > MAX_BADGE_COUNT) "$MAX_BADGE_COUNT+" else count.toString()) }
                },
            ) {
                Icon(
                    painterResource(if (selected) item.selectedIcon else item.icon),
                    contentDescription = null,
                    tint = color,
                    modifier = Modifier.size(dims.icon.large)
                )
            }
        }
        // Long labels shrink to fit instead of wrapping or cutting off.
        BasicText(
            text = item.label,
            style = MaterialTheme.typography.labelMedium.copy(
                color = color,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            ),
            maxLines = 1,
            autoSize = TextAutoSize.StepBased(minFontSize = 9.sp, maxFontSize = 12.sp),
            modifier = Modifier.padding(
                top = dims.spacing.xxs,
                start = dims.spacing.xxs,
                end = dims.spacing.xxs
            ),
        )
    }
}

/** The selected item's pill: the workspace color, light enough that the icon on it keeps its contrast. */
internal const val NAV_INDICATOR_ALPHA = com.usesecuro.core.designsystem.theme.INDICATOR_TINT_ALPHA

/** Larger counts show as "99+". */
private const val MAX_BADGE_COUNT = 99

/** The surface color over the blurred content: enough to keep the labels readable on any content. */
private const val GLASS_TINT_ALPHA = 0.75f

/** Without blur (below Android 12), the content behind would show sharp: keep it nearly solid. */
private const val GLASS_FALLBACK_ALPHA = 0.94f
