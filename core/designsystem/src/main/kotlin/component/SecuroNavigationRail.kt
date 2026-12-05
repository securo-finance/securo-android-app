package com.usesecuro.core.designsystem.component

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import com.usesecuro.core.designsystem.theme.dims

/**
 * The sections on medium and wide windows (tablets, foldables, desktop): a rail on the start side
 * instead of the floating pill bar, with the same [items]. Like the pill, the selected section is
 * shown by its color alone (no highlight pill), and a section's badge sits on its icon. [header]
 * sits at the top (the profile avatar, which the section top bars then leave out).
 */
@Composable
fun SecuroNavigationRail(
    items: List<FloatingNavItem>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    header: (@Composable ColumnScope.() -> Unit)? = null,
) {
    val dims = MaterialTheme.dims
    val haptics = LocalHapticFeedback.current
    NavigationRail(
        modifier = modifier
            .fillMaxHeight()
            .width(dims.layout.navigationRailWidth),
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
        header = header,
    ) {
        // The sections sit in the middle of the rail's height, like Material's adaptive layouts.
        Column(
            Modifier.fillMaxHeight(),
            verticalArrangement = Arrangement.spacedBy(dims.spacing.m, Alignment.CenterVertically),
        ) {
            items.forEachIndexed { index, item ->
                NavigationRailItem(
                    selected = index == selectedIndex,
                    onClick = {
                        if (index != selectedIndex) haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
                        onSelect(index)
                    },
                    icon = {
                        BadgedBox(
                            badge = {
                                item.badge?.takeIf { it > 0 }?.let { Badge { Text(it.toString()) } }
                            },
                        ) {
                            Icon(
                                painterResource(if (index == selectedIndex) item.selectedIcon else item.icon),
                                contentDescription = null,
                            )
                        }
                    },
                    label = { Text(item.label, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    colors = NavigationRailItemDefaults.colors(
                        selectedIconColor = MaterialTheme.colorScheme.primary,
                        selectedTextColor = MaterialTheme.colorScheme.primary,
                        indicatorColor = MaterialTheme.colorScheme.primary.copy(alpha = NAV_INDICATOR_ALPHA),
                        unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    ),
                )
            }
        }
    }
}
