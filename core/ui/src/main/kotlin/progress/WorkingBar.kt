package com.usesecuro.core.ui.progress

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.usesecuro.core.designsystem.theme.EffectsMotion

/**
 * The thin indeterminate line that says a screen is waiting on the server (a close, a reopen, a
 * currency change). It is drawn over the top edge of the content, under the top bar, and takes no
 * room: put it last in a `Box` around the content, aligned to the top. Showing or hiding it never
 * moves the page, so a button doesn't slide away from a thumb that is about to tap it. It fades in
 * on the default effects spring and out on the fast one.
 */
@Composable
fun WorkingBar(working: Boolean, modifier: Modifier = Modifier) {
    AnimatedVisibility(
        visible = working,
        modifier = modifier.fillMaxWidth(),
        enter = fadeIn(EffectsMotion.fade),
        exit = fadeOut(EffectsMotion.fadeOut),
    ) {
        LinearProgressIndicator(Modifier.fillMaxWidth())
    }
}
