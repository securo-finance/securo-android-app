package com.usesecuro.core.ui.money

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Icon
import androidx.compose.material3.IconToggleButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.PreviewLightDark
import com.usesecuro.core.designsystem.theme.ListMotion
import com.usesecuro.core.designsystem.theme.SecuroTheme
import com.usesecuro.core.ui.R

/**
 * What the eye in the section top bars does: turn Preferences › Hide amounts on or off. Provided by
 * the app shell; without it (previews, sign-in, onboarding) the bars show no eye.
 */
@Suppress("ComposeCompositionLocalUsage") // Read across the whole tree, like LocalHideAmounts.
val LocalHideAmountsToggle = staticCompositionLocalOf<((Boolean) -> Unit)?> { null }

/**
 * The eye beside the bell: one tap hides every amount (or shows them again), as the web's eye in
 * its header does. It reads its state from [LocalHideAmounts], so it always says what a tap will
 * do, and TalkBack announces it as a switch that's on while amounts are hidden.
 */
@Composable
fun HideAmountsButton(modifier: Modifier = Modifier) {
    val onToggle = LocalHideAmountsToggle.current ?: return
    val hidden = LocalHideAmounts.current
    val haptics = LocalHapticFeedback.current
    IconToggleButton(
        checked = hidden,
        onCheckedChange = {
            haptics.performHapticFeedback(if (it) HapticFeedbackType.ToggleOn else HapticFeedbackType.ToggleOff)
            onToggle(it)
        },
        modifier = modifier,
    ) {
        AnimatedContent(
            targetState = hidden,
            // The two eyes cross-fade on the standard effects spring, like rows fading into a list.
            transitionSpec = { fadeIn(ListMotion.fadeIn) togetherWith fadeOut(ListMotion.fadeIn) },
            label = "hide-amounts",
        ) { isHidden ->
            Icon(
                imageVector = if (isHidden) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                contentDescription = stringResource(
                    if (isHidden) R.string.core_ui_show_amounts else R.string.core_ui_hide_amounts,
                ),
            )
        }
    }
}

@PreviewLightDark
@Composable
private fun HideAmountsButtonPreview() {
    SecuroTheme {
        CompositionLocalProvider(LocalHideAmountsToggle provides {}) {
            HideAmountsButton()
        }
    }
}

@PreviewLightDark
@Composable
private fun HideAmountsButtonHiddenPreview() {
    SecuroTheme {
        CompositionLocalProvider(
            LocalHideAmountsToggle provides {},
            LocalHideAmounts provides true,
        ) {
            HideAmountsButton()
        }
    }
}
