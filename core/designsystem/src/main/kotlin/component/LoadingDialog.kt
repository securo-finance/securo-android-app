package com.usesecuro.core.designsystem.component

import com.usesecuro.core.designsystem.theme.CappedFontScale
import com.usesecuro.core.designsystem.theme.dims
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.usesecuro.core.designsystem.theme.SecuroTheme
import kotlinx.coroutines.delay
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TimeMark
import kotlin.time.TimeSource

/**
 * Shows a loading indicator only when loading takes long enough to notice, modeled on the View
 *
 * - The indicator appears after [minDelayDuration] of [isLoading]; work that finishes sooner never
 *   shows it.
 * - Once shown, it stays at least [minShowDuration], counted from when it appeared, so it never
 *   flashes.
 *
 * @param showLoadingDialog `true` shows a [LoadingDialog] that blocks the screen; `false` shows a
 * [LoadingContent] that fills the space given by [modifier].
 * @param text optional message next to the indicator in the dialog.
 */
@Composable
fun ContentLoadingProgressIndicator(
    isLoading: Boolean,
    modifier: Modifier = Modifier,
    minDelayDuration: Duration = 500.milliseconds,
    minShowDuration: Duration = 500.milliseconds,
    showLoadingDialog: Boolean = false,
    text: String? = null,
) {
    val visibility =
        rememberSaveable(saver = ContentLoadingVisibility.Saver) { ContentLoadingVisibility() }
    LaunchedEffect(visibility, isLoading) {
        visibility.follow(
            isLoading,
            minDelayDuration,
            minShowDuration
        )
    }

    if (visibility.isVisible) {
        if (showLoadingDialog) LoadingDialog(text = text) else LoadingContent(modifier)
    }
}

/**
 * A small modal the size of its progress indicator. Taps outside are ignored until the caller stops
 * showing it.
 *
 * @param cancelText when set, a button with this label (and Back) calls [onCancel]. Give it to work
 * that can run past ~10 s, so nobody is held by a wait they can't leave. Without it, Back is ignored.
 * @param slowText when set, a quieter line that fades in under [text] once the wait passes
 * [slowAfter]. Past ~10 s people start to wonder whether anything is still happening; a line saying
 * it is, and roughly how long, keeps them from leaving work that was about to finish.
 */
@Composable
fun LoadingDialog(
    modifier: Modifier = Modifier,
    text: String? = null,
    cancelText: String? = null,
    onCancel: () -> Unit = {},
    slowText: String? = null,
    slowAfter: Duration = SlowWaitAfter,
) {
    val dims = MaterialTheme.dims
    val cancellable = cancelText != null
    var slow by rememberSaveable { mutableStateOf(slowAfter == Duration.ZERO) }
    if (slowText != null && !slow) {
        LaunchedEffect(slowAfter) {
            delay(slowAfter)
            slow = true
        }
    }
    val spoken = loadingDescription(text, slowText, slow)
    Dialog(
        onDismissRequest = { if (cancellable) onCancel() },
        // securePolicy keeps its default (inherit), so FLAG_SECURE also covers the dialog window.
        properties = DialogProperties(dismissOnBackPress = cancellable, dismissOnClickOutside = false),
    ) {
        // A window of its own: cap the text like the main window (MainActivity's CappedFontScale).
        CappedFontScale {
            Surface(
                modifier = modifier
                    .semantics {
                        contentDescription = spoken
                        liveRegion = LiveRegionMode.Polite
                    },
                shape = MaterialTheme.shapes.large,
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
            ) {
                Column(
                    modifier = Modifier.padding(dims.spacing.l),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    CircularProgressIndicator(strokeCap = StrokeCap.Round)
                    if (text != null) Text(
                        text = text,
                        modifier = Modifier.padding(end = dims.spacing.s)
                    )
                    if (slowText != null) {
                        AnimatedVisibility(visible = slow, enter = fadeIn() + expandVertically()) {
                            Text(
                                text = slowText,
                                modifier = Modifier.padding(top = dims.spacing.xs),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center,
                            )
                        }
                    }
                    if (cancelText != null) {
                        TextButton(onClick = onCancel, modifier = Modifier.padding(top = dims.spacing.s)) {
                            Text(cancelText)
                        }
                    }
                }
            }
        }
    }
}

/** How long a wait runs before [LoadingDialog] says it is still going. */
private val SlowWaitAfter = 10.seconds

/**
 * What a screen reader says for [LoadingDialog]: the dialog is a polite live region, so once the
 * slow line shows, its new description is read out too, and nobody waits in silence.
 */
internal fun loadingDescription(text: String?, slowText: String?, slow: Boolean): String =
    listOfNotNull(text, slowText?.takeIf { slow }).joinToString(" ")

/** A progress indicator centered in the available space, for loading in place of content. */
@Composable
fun LoadingContent(modifier: Modifier = Modifier) {
    Box(modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        CircularProgressIndicator(strokeCap = StrokeCap.Round)
    }
}

/** The show and hide timing of [ContentLoadingProgressIndicator], free of UI so it can be tested. */
@Stable
internal class ContentLoadingVisibility(
    initiallyVisible: Boolean = false,
    private val timeSource: TimeSource = TimeSource.Monotonic,
) {
    var isVisible by mutableStateOf(initiallyVisible)
        private set

    // Unknown after the state is restored: the indicator has then been up long enough already.
    private var shownAt: TimeMark? = null

    /** Moves toward [isLoading]; cancelled and called again whenever [isLoading] changes. */
    suspend fun follow(isLoading: Boolean, minDelay: Duration, minShow: Duration) {
        if (isLoading) {
            if (!isVisible) {
                delay(minDelay)
                shownAt = timeSource.markNow()
                isVisible = true
            }
        } else if (isVisible) {
            val remaining = minShow - (shownAt?.elapsedNow() ?: minShow)
            if (remaining.isPositive()) delay(remaining)
            shownAt = null
            isVisible = false
        }
    }

    companion object {
        val Saver = Saver<ContentLoadingVisibility, Boolean>(
            save = { it.isVisible },
            restore = { ContentLoadingVisibility(initiallyVisible = it) },
        )
    }
}

@Preview
@Composable
private fun LoadingDialogPreview() {
    SecuroTheme { LoadingDialog() }
}

@Preview
@Composable
private fun LoadingDialogWithTextPreview() {
    SecuroTheme { LoadingDialog(text = "Saving…") }
}

@Preview
@Composable
private fun LoadingDialogCancellablePreview() {
    SecuroTheme { LoadingDialog(text = "Reading the receipt…", cancelText = "Cancel") }
}

@Preview
@Composable
private fun LoadingDialogSlowPreview() {
    SecuroTheme {
        LoadingDialog(
            text = "Reading the receipt…",
            cancelText = "Cancel",
            slowText = "Still reading. This can take a minute.",
            slowAfter = Duration.ZERO,
        )
    }
}

@Preview(showBackground = true)
@Composable
private fun LoadingContentPreview() {
    SecuroTheme { LoadingContent() }
}
