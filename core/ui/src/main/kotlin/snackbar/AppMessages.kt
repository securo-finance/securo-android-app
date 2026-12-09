package com.usesecuro.core.ui.snackbar

import android.annotation.SuppressLint
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.staticCompositionLocalOf
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/**
 * Messages that outlive the screen that sends them: a form says "Transaction duplicated" as it
 * closes, and the message shows over the screen it closed to. The app shell holds one ([rememberAppMessages])
 * and draws its [hostState] with [SecuroSnackbarHost] above the section bar; screens read it with
 * [LocalAppMessages]. Used instead of Android's toast, which has the system's look, not the app's.
 */
@Stable
class AppMessages(val hostState: SnackbarHostState, private val scope: CoroutineScope) {
    /** Shows [message] on the shell's scope, so it stays when the sending screen leaves. */
    fun show(message: String, tone: SnackbarTone = SnackbarTone.Neutral) {
        scope.launch { hostState.showSnackbar(message, tone) }
    }
}

/** For the app shell: one [AppMessages] for the whole session. */
@Composable
fun rememberAppMessages(): AppMessages {
    val scope = rememberCoroutineScope()
    return remember(scope) { AppMessages(SnackbarHostState(), scope) }
}

/** The shell's [AppMessages]; previews and tests get one that shows nothing. */
@SuppressLint("ComposeCompositionLocalUsage")
val LocalAppMessages = staticCompositionLocalOf<AppMessages?> { null }
