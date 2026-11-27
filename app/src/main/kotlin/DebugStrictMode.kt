package com.usesecuro.securoapp

import android.app.Application
import android.content.pm.ApplicationInfo
import android.os.StrictMode

/**
 * ANDROID_CLEAN_CODE_RULES.md, Stability rule 2: in debuggable builds, disk and network access on
 * the main thread (and leaked streams or cursors) are logged under the `StrictMode` tag, so heavy
 * work that should run on a dispatcher shows up while using the app. Release builds aren't
 * debuggable, so this does nothing there; nothing crashes, it only logs.
 */
internal fun Application.enableStrictModeWhenDebuggable() {
    if (applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE == 0) return
    StrictMode.setThreadPolicy(
        StrictMode.ThreadPolicy.Builder()
            .detectDiskReads()
            .detectDiskWrites()
            .detectNetwork()
            .penaltyLog()
            .build(),
    )
    StrictMode.setVmPolicy(
        StrictMode.VmPolicy.Builder()
            .detectLeakedClosableObjects()
            .detectLeakedSqlLiteObjects()
            .penaltyLog()
            .build(),
    )
}
