package com.usesecuro.core.ui.refresh

import androidx.compose.runtime.staticCompositionLocalOf

/**
 * Told whether a [SecuroPullToRefreshBox] inside is pulled down (its indicator showing, not yet
 * refreshing). Something above the list that also reacts to scrolling (the month header that
 * slides away) sees the drag first: while a pull shows, moving back up has to reach the pull, so
 * it can be put back without refreshing.
 */
internal fun interface PullListener {
    fun pulled(pulled: Boolean)
}

internal val LocalPullListener = staticCompositionLocalOf<PullListener?> { null }
