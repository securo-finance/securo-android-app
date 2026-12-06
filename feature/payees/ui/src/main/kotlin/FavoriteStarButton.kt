package com.usesecuro.feature.payees.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarBorder
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.PreviewLightDark
import com.usesecuro.core.designsystem.theme.ConfirmMotion
import com.usesecuro.core.designsystem.theme.FavoriteStar
import com.usesecuro.core.designsystem.theme.ListMotion
import com.usesecuro.core.designsystem.theme.SecuroTheme

/**
 * The star that adds a payee to the favorites or takes it out, wherever it can be tapped (list rows,
 * grid tiles, the payee's top bar).
 *
 * Favoriting is something the user did that landed, so the filled amber star grows in on the
 * confirmation spring ([ConfirmMotion], the app's one overshoot) while the outline fades out.
 * Taking a favorite out is not celebrated: the outline only cross-fades back. Each tap ticks like
 * the other toggles (the Hide amounts eye). The labels still say what a tap will do.
 */
@Composable
internal fun FavoriteStarButton(
    isFavorite: Boolean,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val haptics = LocalHapticFeedback.current
    IconButton(
        onClick = {
            haptics.performHapticFeedback(if (isFavorite) HapticFeedbackType.ToggleOff else HapticFeedbackType.ToggleOn)
            onToggle()
        },
        modifier = modifier,
        enabled = enabled,
    ) {
        AnimatedContent(
            targetState = isFavorite,
            transitionSpec = {
                if (targetState) {
                    (fadeIn(ConfirmMotion.fadeIn) + scaleIn(ConfirmMotion.bounce, ConfirmMotion.INITIAL_SCALE)) togetherWith
                        fadeOut(ConfirmMotion.fadeOut)
                } else {
                    fadeIn(ListMotion.fadeIn) togetherWith fadeOut(ConfirmMotion.fadeOut)
                }
            },
            label = "favorite-star",
        ) { favorite ->
            Icon(
                if (favorite) Icons.Rounded.Star else Icons.Rounded.StarBorder,
                contentDescription = stringResource(
                    if (favorite) R.string.feature_payees_ui_unfavorite else R.string.feature_payees_ui_favorite,
                ),
                tint = if (favorite) FavoriteStar else MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@PreviewLightDark
@Composable
private fun FavoriteStarButtonPreview() {
    SecuroTheme { FavoriteStarButton(isFavorite = false, onToggle = {}) }
}

@PreviewLightDark
@Composable
private fun FavoriteStarButtonOnPreview() {
    SecuroTheme { FavoriteStarButton(isFavorite = true, onToggle = {}) }
}
