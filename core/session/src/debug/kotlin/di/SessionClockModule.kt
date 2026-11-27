package com.usesecuro.core.session.di

import android.content.Context
import com.usesecuro.core.common.unit.MILLIS_PER_SECOND
import com.usesecuro.core.session.EpochSecondsClock
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import java.io.File

/**
 * Debug builds only: seconds added to the session's clock, read from this file in the app's files
 * folder, so a session can be tested as expired without waiting for its token to run out:
 * `adb shell run-as <package> sh -c "echo 31536000 > files/debug-session-clock-offset"`, then
 * restart the app (the token's expiry is checked at start). Delete the file to go back.
 */
private const val CLOCK_OFFSET_FILE = "debug-session-clock-offset"

@Module
@InstallIn(SingletonComponent::class)
internal object SessionClockModule {
    @Provides
    fun providesEpochSecondsClock(@ApplicationContext context: Context): EpochSecondsClock =
        EpochSecondsClock {
            // off-main: the clock is read by SessionManager under its mutex, on the app scope.
            val offset = runCatching {
                File(context.filesDir, CLOCK_OFFSET_FILE).readText().trim().toLong()
            }.getOrDefault(0L)
            System.currentTimeMillis() / MILLIS_PER_SECOND + offset
        }
}
