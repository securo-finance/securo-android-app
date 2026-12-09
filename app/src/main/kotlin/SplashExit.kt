package com.usesecuro.securoapp

import android.animation.ValueAnimator
import android.os.Build
import android.view.animation.PathInterpolator
import android.window.SplashScreenView
import androidx.annotation.RequiresApi

/**
 * How the Android 12+ splash screen leaves: the Securo mark grows a little and fades while the
 * splash's background dissolves into the first screen, already drawn underneath. The system's own
 * exit plays a darkening reveal on some devices, a flash between two light screens; owning the
 * exit makes the hand-over one continuous move, like opening a door rather than cutting a scene.
 * With "Remove animations" on, the splash goes at once.
 */
@RequiresApi(Build.VERSION_CODES.S)
internal object SplashExit {
    fun play(splash: SplashScreenView) {
        // The system's own splash window stays on top until the app has drawn this copy once;
        // starting on the next frame keeps the move from running unseen underneath it.
        splash.postOnAnimation { splash.postOnAnimation { start(splash) } }
    }

    private fun start(splash: SplashScreenView) {
        if (!animated(ValueAnimator.areAnimatorsEnabled())) {
            splash.remove()
            return
        }
        splash.iconView?.animate()
            ?.scaleX(ICON_END_SCALE)
            ?.scaleY(ICON_END_SCALE)
            ?.alpha(0f)
            ?.setDuration(ICON_MILLIS)
            ?.setInterpolator(EmphasizedDecelerate)
            ?.start()
        splash.animate()
            .alpha(0f)
            .setStartDelay(FADE_DELAY_MILLIS)
            .setDuration(FADE_MILLIS)
            .setInterpolator(EmphasizedDecelerate)
            .withEndAction(splash::remove)
            .start()
    }

    /** Whether the exit animates; with animations removed it would only delay the first screen. */
    fun animated(animatorsEnabled: Boolean): Boolean = animatorsEnabled

    /** The whole exit, from the first frame to the splash gone. */
    val TOTAL_MILLIS: Long get() = maxOf(ICON_MILLIS, FADE_DELAY_MILLIS + FADE_MILLIS)

    /** The mark lifts toward the person, never past a tenth more, so it reads as a release, not a zoom. */
    const val ICON_END_SCALE = 1.1f

    /** M3 short4: the mark is a small element and should leave first. */
    const val ICON_MILLIS = 200L

    /** The background waits a beat so the mark's move reads before the screen shows through. */
    const val FADE_DELAY_MILLIS = 50L

    /** M3 medium2, the standard length for a full-screen change. */
    const val FADE_MILLIS = 300L
}

/** M3 emphasized decelerate: quick out of the gate, a long gentle landing. */
private val EmphasizedDecelerate = PathInterpolator(0.05f, 0.7f, 0.1f, 1f)
