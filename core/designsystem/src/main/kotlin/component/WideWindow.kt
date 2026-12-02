package com.usesecuro.core.designsystem.component

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.Alignment
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.Dp
import com.usesecuro.core.designsystem.theme.dims

/**
 * Whether the window is wide enough for the navigation rail (tablets, unfolded foldables): the app
 * shell shows the rail from the same width, the FABs grow to Material's medium size and filter rows
 * center.
 */
@Composable
@ReadOnlyComposable
fun isWideWindow(): Boolean {
    val width = with(LocalDensity.current) { LocalWindowInfo.current.containerSize.width.toDp() }
    return width >= MaterialTheme.dims.layout.navigationRailMinWindowWidth
}

/**
 * Whether the window is expanded (a tablet in landscape): wide enough for the two-column and tile
 * layouts, where an empty page's message centers in the page instead of sitting at its top.
 */
@Composable
@ReadOnlyComposable
fun isExpandedWindow(): Boolean {
    val width = with(LocalDensity.current) { LocalWindowInfo.current.containerSize.width.toDp() }
    return width >= MaterialTheme.dims.layout.twoColumnMinWidth
}

/**
 * A filter row's chips, [spacing] apart: centered on wide windows (they'd hug the start of a wide
 * column otherwise), from the start on phones. A row too long to fit scrolls either way.
 */
@Composable
@ReadOnlyComposable
fun filterRowArrangement(spacing: Dp): Arrangement.Horizontal =
    Arrangement.spacedBy(
        spacing,
        if (isWideWindow()) Alignment.CenterHorizontally else Alignment.Start
    )
