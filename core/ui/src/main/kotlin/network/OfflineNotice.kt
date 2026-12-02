package com.usesecuro.core.ui.network

import androidx.compose.runtime.staticCompositionLocalOf

/**
 * Whether a screen should say it couldn't reach the server. While the server doesn't answer, a
 * banner above every screen says so; the first screen that hits it also says it once, the others
 * stay quiet instead of repeating it each time they open.
 */
fun interface OfflineNotice {
    /** `true` when the screen should show its "can't reach your server" message now. */
    fun claim(): Boolean
}

/** Previews and tests always say it. The app answers from the server's reachability. */
val LocalOfflineNotice = staticCompositionLocalOf { OfflineNotice { true } }

/**
 * Whether to show [message] now: anything but [offlineMessage] always; [offlineMessage] once per
 * outage, while the banner says it.
 */
fun OfflineNotice.shouldShow(message: String, offlineMessage: String): Boolean = message != offlineMessage || claim()
