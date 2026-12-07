package com.usesecuro.core.ui.dialog

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Done
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.BasicAlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.PreviewLightDark
import androidx.compose.ui.window.DialogProperties
import com.usesecuro.core.designsystem.theme.CappedFontScale
import com.usesecuro.core.designsystem.theme.SecuroTheme
import com.usesecuro.core.designsystem.theme.dims
import com.usesecuro.core.ui.R

/**
 * The app's dialog, used instead of Material's `AlertDialog`, drawn like the web app's: a card on
 * the page surface with a thin border, the title in front of an optional mark, and real buttons.
 * - a confirmation: [title], [text], [confirmText] and a dismiss button ([dismissText], "Cancel" by
 *   default); [destructive] paints the confirm button and the mark in the error color (delete, overwrite);
 * - a notice: [dismissText] = `null` leaves only the confirm button ("OK"), full width;
 * - a small form or list: [content] replaces [text];
 * - the end of a long job that worked (an import): [success] paints the mark in the income green,
 *   and it settles in with a small bounce, the same mark as "All caught up".
 *
 * Tapping outside or Back calls [onDismiss]; so does the dismiss button unless [onDismissClick] is given.
 *
 * A form dialog passes [missing] (the labels of required fields still empty) instead of disabling
 * its confirm button: the button stays tappable and the tap says "Still needed: Name" under the
 * content, like the forms' Save. [confirmEnabled] is for work in progress only.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SecuroAlertDialog(
    title: String,
    confirmText: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    text: String? = null,
    dismissText: String? = stringResource(R.string.core_ui_cancel),
    onDismissClick: () -> Unit = onDismiss,
    destructive: Boolean = false,
    confirmEnabled: Boolean = true,
    properties: DialogProperties = DialogProperties(),
    missing: List<String> = emptyList(),
    success: Boolean = false,
    icon: ImageVector? = when {
        destructive -> Icons.Rounded.WarningAmber
        success -> Icons.Rounded.Done
        else -> null
    },
    content: (@Composable () -> Unit)? = null,
) {
    var tried by rememberSaveable { mutableStateOf(false) }
    val showMissing = tried && missing.isNotEmpty()
    BasicAlertDialog(onDismissRequest = onDismiss, modifier = modifier, properties = properties) {
        // A window of its own: the text is capped like the main window's (CappedFontScale).
        CappedFontScale {
            DialogCard {
                DialogHeader(title = title, icon = icon, tone = dialogTone(destructive, success))
                val body: (@Composable () -> Unit)? = content ?: text?.let { value -> { DialogText(value) } }
                if (body != null || showMissing) {
                    Column(
                        modifier = Modifier
                            .weight(1f, fill = false)
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(MaterialTheme.dims.spacing.s),
                    ) {
                        body?.invoke()
                        if (showMissing) StillNeeded(missing)
                    }
                }
                DialogButtons(
                    confirmText = confirmText,
                    onConfirm = { if (missing.isEmpty()) onConfirm() else tried = true },
                    confirmEnabled = confirmEnabled,
                    destructive = destructive,
                    dismissText = dismissText,
                    onDismissClick = onDismissClick,
                )
            }
        }
    }
}

/**
 * The dialog's card, like the web app's: the page surface with a thin border and a soft shadow over
 * the dimmed screen. It settles in from 95% (the web's zoom-in-95) on a spring with no bounce.
 */
@Composable
private fun DialogCard(content: @Composable ColumnScope.() -> Unit) {
    val dims = MaterialTheme.dims
    val enter = remember { Animatable(0f) }
    LaunchedEffect(Unit) { enter.animateTo(1f, spring(ENTER_DAMPING, ENTER_STIFFNESS)) }
    Surface(
        modifier = Modifier.graphicsLayer {
            val scale = ENTER_SCALE + (1f - ENTER_SCALE) * enter.value
            scaleX = scale
            scaleY = scale
            alpha = enter.value.coerceIn(0f, 1f)
        },
        shape = MaterialTheme.shapes.extraLarge,
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        border = BorderStroke(dims.border.thin, MaterialTheme.colorScheme.outlineVariant),
        shadowElevation = dims.component.dialogShadowElevation,
    ) {
        Column(
            modifier = Modifier.padding(dims.spacing.xl),
            verticalArrangement = Arrangement.spacedBy(dims.spacing.l),
            content = content,
        )
    }
}

/**
 * The title, under a mark in a tinted circle (the error color when the action destroys, the income
 * green when a long job worked): stacked, so a two-line title keeps the card's full width instead
 * of wrapping beside the mark. With a mark, both sit on the card's center line (Material 3's
 * dialog with an icon): the mark is the first thing the eye lands on and the title reads as its
 * caption. Without one, the title starts at the edge, like the text under it.
 */
@Composable
private fun DialogHeader(title: String, icon: ImageVector?, tone: DialogTone) {
    val dims = MaterialTheme.dims
    val colors = MaterialTheme.colorScheme
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(dims.spacing.l),
        horizontalAlignment = if (icon != null) Alignment.CenterHorizontally else Alignment.Start,
    ) {
        if (icon != null) {
            val (container, tint) = when (tone) {
                DialogTone.DESTRUCTIVE -> colors.errorContainer to colors.error
                DialogTone.SUCCESS -> SecuroTheme.extendedColors.income.let { it.copy(alpha = SUCCESS_TINT_ALPHA) to it }
                DialogTone.NEUTRAL -> colors.primaryContainer to colors.primary
            }
            // A success lands: the mark grows in with a small bounce once, after the card has settled.
            val scale = remember { Animatable(if (tone == DialogTone.SUCCESS) SUCCESS_START_SCALE else 1f) }
            LaunchedEffect(Unit) {
                if (tone == DialogTone.SUCCESS) scale.animateTo(1f, spring(Spring.DampingRatioMediumBouncy, Spring.StiffnessMediumLow))
            }
            Box(
                modifier = Modifier
                    .size(dims.avatar.large)
                    .graphicsLayer {
                        scaleX = scale.value
                        scaleY = scale.value
                    }
                    .background(container, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    icon,
                    contentDescription = null,
                    tint = tint,
                    modifier = Modifier.size(dims.icon.regular),
                )
            }
        }
        Text(
            title,
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.SemiBold,
            textAlign = if (icon != null) TextAlign.Center else TextAlign.Start,
            modifier = Modifier.semantics { heading() },
        )
    }
}

@Composable
private fun DialogText(text: String) {
    Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
private fun StillNeeded(missing: List<String>) {
    Text(
        stringResource(R.string.core_ui_form_still_needed, missing.joinToString(", ")),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.error,
        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
    )
}

/**
 * Real buttons, not two words in a corner: Cancel outlined and the action filled (the error color
 * when it destroys), each half the width so either is an easy thumb target. A notice's only button
 * takes the whole width.
 */
@Composable
private fun DialogButtons(
    confirmText: String,
    onConfirm: () -> Unit,
    confirmEnabled: Boolean,
    destructive: Boolean,
    dismissText: String?,
    onDismissClick: () -> Unit,
) {
    val dims = MaterialTheme.dims
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = dims.spacing.xs),
        horizontalArrangement = Arrangement.spacedBy(dims.spacing.s),
    ) {
        if (dismissText != null) {
            OutlinedButton(onClick = onDismissClick, modifier = Modifier.weight(1f)) {
                Text(dismissText, textAlign = TextAlign.Center)
            }
        }
        Button(
            onClick = onConfirm,
            enabled = confirmEnabled,
            modifier = Modifier.weight(1f),
            colors = if (destructive) {
                ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.error,
                    contentColor = MaterialTheme.colorScheme.onError,
                )
            } else {
                ButtonDefaults.buttonColors()
            },
        ) { Text(confirmText, textAlign = TextAlign.Center) }
    }
}

/** How the mark reads: a warning before something destroys, a check when a long job worked, or plain. */
internal enum class DialogTone { NEUTRAL, DESTRUCTIVE, SUCCESS }

/** Destroying wins: a dialog that both deletes and reports can't look like good news. */
internal fun dialogTone(destructive: Boolean, success: Boolean): DialogTone = when {
    destructive -> DialogTone.DESTRUCTIVE
    success -> DialogTone.SUCCESS
    else -> DialogTone.NEUTRAL
}

private const val ENTER_SCALE = 0.95f

/** The success mark's tint and first size: the same as the transaction list's "All caught up". */
private const val SUCCESS_TINT_ALPHA = 0.18f
private const val SUCCESS_START_SCALE = 0.6f

/** Material 3 standard spatial spring, fast: no overshoot. */
private const val ENTER_DAMPING = 0.9f
private const val ENTER_STIFFNESS = 1400f

@PreviewLightDark
@Composable
private fun DestructiveDialogPreview() {
    SecuroTheme {
        SecuroAlertDialog(
            title = "Delete account?",
            text = "Its transactions are deleted too. This can't be undone.",
            confirmText = "Delete",
            onConfirm = {},
            onDismiss = {},
            destructive = true,
        )
    }
}

@PreviewLightDark
@Composable
private fun NoticeDialogPreview() {
    SecuroTheme {
        SecuroAlertDialog(
            title = "Import finished",
            text = "12 holdings imported.",
            confirmText = "OK",
            onConfirm = {},
            onDismiss = {},
            dismissText = null
        )
    }
}

@PreviewLightDark
@Composable
private fun SuccessDialogPreview() {
    SecuroTheme {
        SecuroAlertDialog(
            title = "Import finished",
            text = "42 transactions imported\n3 skipped as duplicates",
            confirmText = "Done",
            onConfirm = {},
            onDismiss = {},
            dismissText = "View history",
            success = true,
        )
    }
}
