package com.usesecuro.core.ui.form

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import com.usesecuro.core.designsystem.theme.ListMotion
import com.usesecuro.core.ui.R

/**
 * Trailing icon for a password field that shows or hides what was typed. Pair it with
 * [passwordTransformation]; keep `KeyboardType.Password` either way so the keyboard never learns
 * the password.
 */
@Composable
fun PasswordVisibilityButton(visible: Boolean, onToggle: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true) {
    IconButton(onClick = onToggle, modifier = modifier, enabled = enabled) {
        AnimatedContent(
            targetState = visible,
            // The two eyes cross-fade on the standard effects spring, like the Hide amounts eye.
            transitionSpec = { fadeIn(ListMotion.fadeIn) togetherWith fadeOut(ListMotion.fadeIn) },
            label = "password-visibility",
        ) { shown ->
            Icon(
                imageVector = if (shown) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                contentDescription = stringResource(
                    if (shown) R.string.core_ui_password_hide else R.string.core_ui_password_show,
                ),
            )
        }
    }
}

/** The field's text as typed when [visible], masked otherwise. */
fun passwordTransformation(visible: Boolean): VisualTransformation =
    if (visible) VisualTransformation.None else PasswordVisualTransformation()
