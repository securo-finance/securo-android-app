package com.usesecuro.core.designsystem.component

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource

/**
 * Whether a screen's FAB shows: it steps aside while the content scrolls down (reading on, so it
 * doesn't sit over amounts) and comes back as soon as it scrolls up, as Material recommends.
 *
 * Put [connection] on the Scaffold with `Modifier.nestedScroll`, so every list inside reports to it
 * (pagers of months included), and pass [visible] to [SecuroFab] / [SecuroExtendedFab].
 */
@Stable
class FabScrollVisibility internal constructor() {

    var visible by mutableStateOf(true)
        private set

    val connection: NestedScrollConnection = object : NestedScrollConnection {
        override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
            // A finger moving up (negative y) scrolls the content down.
            when {
                available.y < 0f -> visible = false
                available.y > 0f -> visible = true
            }
            return Offset.Zero
        }
    }
}

/** A [FabScrollVisibility] kept for this screen; the FAB starts shown. */
@Composable
fun rememberFabScrollVisibility(): FabScrollVisibility = remember { FabScrollVisibility() }
