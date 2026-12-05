package com.usesecuro.core.ui.snackbar

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarData
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.SnackbarVisuals
import androidx.compose.material3.Surface
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import com.usesecuro.core.designsystem.theme.CappedFontScale
import com.usesecuro.core.designsystem.theme.SecuroTheme
import com.usesecuro.core.designsystem.theme.dims

/** What a message is about: it picks the mark in front of the text. */
enum class SnackbarTone {
    /** Plain news ("Copied", "Prices refreshed"): text only. */
    Neutral,

    /** Something the user asked for is done ("Restored", "Recurring transaction created"). */
    Success,

    /** Something failed or was refused: the error color, so it isn't read as done. */
    Error,
}

/** A message with a [tone] and, optionally, its own [icon] (e.g. a bin on "Transaction deleted"). */
@Stable
class SecuroSnackbarVisuals(
    override val message: String,
    val tone: SnackbarTone = SnackbarTone.Neutral,
    override val actionLabel: String? = null,
    override val duration: SnackbarDuration =
        if (actionLabel == null) SnackbarDuration.Short else SnackbarDuration.Long,
    val icon: ImageVector? = null,
) : SnackbarVisuals {
    override val withDismissAction: Boolean = false
}

/** Shows [message] in the app's snackbar; same result as Material's `showSnackbar`. */
suspend fun SnackbarHostState.showSnackbar(
    message: String,
    tone: SnackbarTone,
    actionLabel: String? = null,
    icon: ImageVector? = null,
): SnackbarResult = showSnackbar(SecuroSnackbarVisuals(message, tone, actionLabel, icon = icon))

/**
 * The app's snackbar host, used instead of Material's `SnackbarHost`. It keeps Material's timing
 * (including the longer time the accessibility settings ask for) and draws [SecuroSnackbar].
 */
@Composable
fun SecuroSnackbarHost(hostState: SnackbarHostState, modifier: Modifier = Modifier) {
    SnackbarHost(hostState, modifier) { data -> SecuroSnackbar(data) }
}

/**
 * A message floating over the screen, in the web app's toast style: a card on the popover surface
 * with a thin border and the app's corner, a mark for its tone, and the action as a pill. It rises
 * a little as it comes in (no bounce: it is news, not a confirmation) and a sideways swipe sends it
 * away, which counts as dismissed (an Undo is not taken).
 */
@Composable
fun SecuroSnackbar(data: SnackbarData, modifier: Modifier = Modifier) {
    val swipe = rememberSwipeToDismissBoxState()
    LaunchedEffect(swipe.currentValue) {
        if (swipe.currentValue != SwipeToDismissBoxValue.Settled) data.dismiss()
    }
    val rise = rememberRise()
    SwipeToDismissBox(
        state = swipe,
        backgroundContent = {},
        modifier = modifier.graphicsLayer { translationY = rise.value },
    ) {
        val visuals = data.visuals
        SnackbarCard(
            message = visuals.message,
            tone = (visuals as? SecuroSnackbarVisuals)?.tone ?: SnackbarTone.Neutral,
            icon = (visuals as? SecuroSnackbarVisuals)?.icon,
            actionLabel = visuals.actionLabel,
            onAction = data::performAction,
        )
    }
}

@Composable
private fun rememberRise(): Animatable<Float, AnimationVector1D> {
    val offset = with(LocalDensity.current) { MaterialTheme.dims.component.snackbarEnterOffset.toPx() }
    val rise = remember { Animatable(offset) }
    LaunchedEffect(Unit) { rise.animateTo(0f, spring(RISE_DAMPING, RISE_STIFFNESS)) }
    return rise
}

/** The snackbar's card, without the host's timing: also what previews and screenshots draw. */
@Composable
fun SnackbarCard(
    message: String,
    modifier: Modifier = Modifier,
    tone: SnackbarTone = SnackbarTone.Neutral,
    icon: ImageVector? = null,
    actionLabel: String? = null,
    onAction: () -> Unit = {},
) {
    val dims = MaterialTheme.dims
    val colors = MaterialTheme.colorScheme
    val mark = icon ?: tone.icon()
    val markColor = tone.color()
    CappedFontScale {
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            Surface(
                modifier = modifier
                    .padding(horizontal = dims.spacing.l, vertical = dims.spacing.s)
                    .widthIn(max = dims.layout.formMaxWidth)
                    .fillMaxWidth(),
                shape = MaterialTheme.shapes.large,
                // Light: white over the grey page, like the web's popover. Dark: a step lighter than
                // the list, so the card still lifts off it.
                color = if (colors.background.luminance() < DARK_LUMINANCE) colors.surfaceContainerHigh else colors.surfaceContainerLowest,
                contentColor = colors.onSurface,
                border = BorderStroke(dims.border.thin, colors.outlineVariant),
                shadowElevation = dims.component.snackbarShadowElevation,
            ) {
                Row(
                    modifier = Modifier.padding(
                        start = dims.spacing.l,
                        end = if (actionLabel != null) dims.spacing.s else dims.spacing.l,
                        top = dims.spacing.s,
                        bottom = dims.spacing.s,
                    ),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(dims.spacing.m),
                ) {
                    if (mark != null) {
                        Icon(mark, contentDescription = null, tint = markColor, modifier = Modifier.size(dims.icon.regular))
                    }
                    Text(
                        text = message,
                        style = MaterialTheme.typography.bodyMedium,
                        maxLines = MAX_LINES,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .weight(1f)
                            .padding(vertical = dims.spacing.s),
                    )
                    if (actionLabel != null) {
                        FilledTonalButton(
                            onClick = onAction,
                            shape = CircleShape,
                            contentPadding = PaddingValues(horizontal = dims.spacing.l),
                            colors = ButtonDefaults.filledTonalButtonColors(
                                containerColor = colors.primaryContainer,
                                contentColor = colors.onPrimaryContainer,
                            ),
                        ) { Text(actionLabel, fontWeight = FontWeight.SemiBold) }
                    }
                }
            }
        }
    }
}

private fun SnackbarTone.icon(): ImageVector? = when (this) {
    SnackbarTone.Neutral -> null
    SnackbarTone.Success -> Icons.Rounded.CheckCircle
    SnackbarTone.Error -> Icons.Rounded.ErrorOutline
}

@Composable
private fun SnackbarTone.color(): Color = when (this) {
    SnackbarTone.Neutral -> MaterialTheme.colorScheme.onSurfaceVariant
    SnackbarTone.Success -> SecuroTheme.extendedColors.income
    SnackbarTone.Error -> MaterialTheme.colorScheme.error
}

private const val MAX_LINES = 3

/** Below this background luminance the theme is dark. */
private const val DARK_LUMINANCE = 0.5f

/** Material 3 standard spatial spring, default speed: no overshoot. */
private const val RISE_DAMPING = 0.9f
private const val RISE_STIFFNESS = 700f
