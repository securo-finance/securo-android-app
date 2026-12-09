package com.usesecuro.securoapp

import android.view.View
import android.view.ViewTreeObserver
import kotlin.time.Duration

/**
 * Keeps the system splash screen (the app icon on the theme's background) until the first real
 * screen can draw, so the icon hands over straight to it instead of to an empty window first.
 * It never holds longer than [maxHold]: a slow start then shows the app's own loading state.
 *
 * @param now the time in milliseconds (uptime), so tests can move it.
 */
internal class SplashHold(maxHold: Duration, private val now: () -> Long) {
    private val deadline = now() + maxHold.inWholeMilliseconds

    @Volatile
    private var ready = false

    /** The first screen has what it needs (preferences, session, the workspace's color). */
    fun release() {
        ready = true
    }

    /** Whether the window may draw: the first screen is ready, or the hold ran out. */
    fun canDraw(): Boolean = ready || now() >= deadline

    /** Holds [content]'s frames (and so the splash, which leaves on the first one) until [canDraw]. */
    fun attach(content: View) {
        content.viewTreeObserver.addOnPreDrawListener(
            object : ViewTreeObserver.OnPreDrawListener {
                override fun onPreDraw(): Boolean {
                    if (!canDraw()) return false
                    content.viewTreeObserver.removeOnPreDrawListener(this)
                    return true
                }
            },
        )
    }
}
