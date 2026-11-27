package com.usesecuro.core.ui.topbar

import androidx.compose.runtime.staticCompositionLocalOf

/**
 * Whether the screen is shown beside its list (an expanded window's side panel), set by the app
 * shell for each item it opens there. Its top bar then has no back arrow: picking another item,
 * or Back on the pair, is how one leaves it. A local because only the shell knows where an entry is
 * drawn and every feature's detail screen draws a [SecuroTopAppBar] (DEVELOPMENT_RULES: nothing
 * else reaches every screen without threading a parameter through all of them).
 */
@Suppress("ComposeCompositionLocalUsage") // Set once per entry by the shell, read by the top bar.
val LocalSidePane = staticCompositionLocalOf { false }
