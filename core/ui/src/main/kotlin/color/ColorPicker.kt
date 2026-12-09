package com.usesecuro.core.ui.color

import com.usesecuro.core.ui.sheet.SheetTitle
import androidx.compose.foundation.layout.offset
import androidx.compose.material3.LocalMinimumInteractiveComponentSize
import androidx.compose.material3.minimumInteractiveComponentSize
import com.usesecuro.core.designsystem.theme.dims
import com.usesecuro.core.ui.sheet.SecuroBottomSheet
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.util.lerp
import com.usesecuro.core.designsystem.theme.SelectMotion
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import com.usesecuro.core.ui.R
import com.usesecuro.core.ui.category.parseCategoryColor

/** The hues around the color wheel, for the custom swatch and the hue bar. */
private val Rainbow =
    listOf(0f, 60f, 120f, 180f, 240f, 300f, 360f).map { Color.hsv(it % 360f, 1f, 1f) }

/**
 * A color field's swatches: the [presets], then a last "custom" swatch that opens a spectrum to pick
 * any color. A [selected] color that isn't a preset (picked there, or set on the web) shows first.
 */
@Composable
fun ColorSwatchPicker(
    presets: List<String>,
    selected: String,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier,
    swatchSize: Dp = MaterialTheme.dims.component.swatch,
) {
    val dims = MaterialTheme.dims
    var picking by rememberSaveable { mutableStateOf(false) }
    val colors = if (presets.any {
            it.equals(
                selected,
                ignoreCase = true
            )
        }) presets else listOf(selected) + presets
    // Each swatch is a 48 dp touch target (Android's minimum) around its smaller circle; the
    // targets sit edge to edge, so the circles keep a gap of 48 dp minus their size.
    val touch = LocalMinimumInteractiveComponentSize.current
    FlowRow(
        // Back by half the touch margin, so the first circle lines up with the form's fields.
        modifier
            .offset(x = -(touch - swatchSize) / 2)
            .selectableGroup(),
    ) {
        // Keyed by color, so each swatch keeps its own check animation when a custom color joins
        // or leaves the front of the row.
        colors.forEachIndexed { index, hex -> key(hex) {
            val isSelected = hex.equals(selected, ignoreCase = true)
            // "Blue, 3 of 12": the hex code alone said nothing, and a custom color may share a preset's name.
            val name = colorNameOf(hex)?.let { stringResource(it.labelRes) } ?: hex
            val description =
                stringResource(R.string.core_ui_color_swatch, name, index + 1, colors.size)
            Box(
                Modifier
                    .minimumInteractiveComponentSize()
                    .clip(CircleShape)
                    .selectable(
                        selected = isSelected,
                        role = Role.RadioButton,
                        onClick = { onSelect(hex) })
                    .semantics { contentDescription = description },
                contentAlignment = Alignment.Center,
            ) {
                SwatchCircle(
                    color = parseCategoryColor(hex) ?: MaterialTheme.colorScheme.outline,
                    isSelected = isSelected,
                    size = swatchSize,
                )
            }
        } }
        val customLabel = stringResource(R.string.core_ui_color_custom)
        Box(
            Modifier
                .minimumInteractiveComponentSize()
                .clip(CircleShape)
                .selectable(selected = false, role = Role.Button, onClick = { picking = true })
                .semantics { contentDescription = customLabel },
            contentAlignment = Alignment.Center,
        ) {
            Box(
                Modifier
                    .size(swatchSize)
                    .clip(CircleShape)
                    .background(Brush.sweepGradient(Rainbow)),
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    Modifier.size(swatchSize * CHECK_RATIO)
                        .background(Color.Black.copy(alpha = CHECK_SCRIM_ALPHA), CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        Icons.Rounded.Add,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(swatchSize / 2)
                    )
                }
            }
        }
    }
    if (picking) {
        ColorSpectrumSheet(
            initial = selected,
            onPick = {
                picking = false
                onSelect(it)
            },
            onDismiss = { picking = false },
        )
    }
}

/**
 * Any color: a saturation × brightness panel for the chosen hue, the hue bar under it, a preview,
 * and "Use color". Dragging inside the sheet moves the pickers, not the sheet.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ColorSpectrumSheet(
    initial: String,
    onPick: (String) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    val dims = MaterialTheme.dims
    val start = hsvOf(initial) ?: DefaultCustomColor
    var hue by rememberSaveable { mutableFloatStateOf(start.hue) }
    var saturation by rememberSaveable { mutableFloatStateOf(start.saturation) }
    var value by rememberSaveable { mutableFloatStateOf(start.value) }
    val hex = Hsv(hue, saturation, value).toHex()
    SecuroBottomSheet(
        onDismiss = onDismiss,
        modifier = modifier,
        expandedOnly = true,
        gesturesEnabled = false
    ) {
        SheetTitle(stringResource(R.string.core_ui_color_pick_title))
        Column(
            Modifier.padding(horizontal = dims.spacing.xl).padding(bottom = dims.spacing.xl)
                .navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(dims.spacing.l),
        ) {
            val shadeLabel = stringResource(R.string.core_ui_color_shade)
            Canvas(
                Modifier
                    .fillMaxWidth()
                    .height(dims.component.colorPanelHeight)
                    .clip(RoundedCornerShape(dims.corner.mediumLarge))
                    .semantics { contentDescription = shadeLabel }
                    .pointerInput(Unit) {
                        trackPointer { position, size ->
                            saturation = (position.x / size.width).coerceIn(0f, 1f)
                            value = 1f - (position.y / size.height).coerceIn(0f, 1f)
                        }
                    },
            ) {
                // The hue at full strength, washed to white to the left and darkened to black downwards.
                drawRect(Color.hsv(hue, 1f, 1f))
                drawRect(Brush.horizontalGradient(listOf(Color.White, Color.Transparent)))
                drawRect(Brush.verticalGradient(listOf(Color.Transparent, Color.Black)))
                val thumb = Offset(saturation * size.width, (1f - value) * size.height)
                drawCircle(
                    Color.White,
                    radius = dims.component.colorThumbRadius.toPx(),
                    center = thumb,
                    style = Stroke(dims.component.colorThumbRing.toPx())
                )
                drawCircle(
                    Color.Black.copy(alpha = 0.4f),
                    radius = dims.component.colorThumbOutlineRadius.toPx(),
                    center = thumb,
                    style = Stroke(dims.component.colorThumbOutline.toPx())
                )
            }
            val hueLabel = stringResource(R.string.core_ui_color_hue)
            Canvas(
                Modifier
                    .fillMaxWidth()
                    .height(dims.component.hueBarHeight)
                    .semantics { contentDescription = hueLabel }
                    .pointerInput(Unit) {
                        trackPointer { position, size ->
                            hue = (position.x / size.width).coerceIn(0f, 1f) * MAX_HUE
                        }
                    },
            ) {
                drawRoundRect(
                    Brush.horizontalGradient(Rainbow),
                    cornerRadius = CornerRadius(size.height / 2)
                )
                val thumb = Offset(hue / HUE_DEGREES * size.width, size.height / 2)
                drawCircle(Color.hsv(hue, 1f, 1f), radius = size.height / 2, center = thumb)
                drawCircle(
                    Color.White,
                    radius = size.height / 2,
                    center = thumb,
                    style = Stroke(dims.component.colorThumbRing.toPx())
                )
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(dims.spacing.m)
            ) {
                Box(
                    Modifier.size(dims.component.colorPreview)
                        .background(Color.hsv(hue, saturation, value), CircleShape).border(
                            dims.border.thin,
                            MaterialTheme.colorScheme.outlineVariant,
                            CircleShape
                        )
                )
                Text(
                    hex,
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.weight(1f)
                )
                Button(onClick = { onPick(hex) }) { Text(stringResource(R.string.core_ui_color_use)) }
            }
        }
    }
}

/**
 * One swatch's circle. Its check and ring follow the choice: the new one grows in while the old one
 * shrinks away on [SelectMotion], so the eye sees the selection move from one color to the other
 * instead of a check jumping in one frame. The check is white on deep colors and a deep shade of the
 * swatch's hue on light ones ([markOn]), so it reads on every color.
 */
@Composable
private fun SwatchCircle(color: Color, isSelected: Boolean, size: Dp) {
    val dims = MaterialTheme.dims
    val target = if (isSelected) 1f else 0f
    val markScale by animateFloatAsState(target, SelectMotion.scale, label = "swatch-check-scale")
    val markAlpha by animateFloatAsState(target, SelectMotion.fade, label = "swatch-check-alpha")
    val ring = MaterialTheme.colorScheme.onSurface
    Box(
        Modifier
            .size(size)
            .clip(CircleShape)
            .background(color)
            .border(dims.border.selected, ring.copy(alpha = ring.alpha * markAlpha), CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        if (markAlpha > 0f) {
            Icon(
                Icons.Rounded.Check,
                contentDescription = null,
                // White on deep colors; a deep shade of the swatch's own hue on light ones, where a
                // white check fell under 3:1 (yellow 1.9:1).
                tint = markOn(color),
                modifier = Modifier
                    .size(size / 2)
                    .graphicsLayer {
                        val scale = lerp(SelectMotion.INITIAL_SCALE, 1f, markScale)
                        scaleX = scale
                        scaleY = scale
                        alpha = markAlpha
                    },
            )
        }
    }
}

/** Calls [onPosition] where the pointer goes down and wherever it is dragged. */
private suspend fun androidx.compose.ui.input.pointer.PointerInputScope.trackPointer(onPosition: (Offset, IntSize) -> Unit) {
    awaitEachGesture {
        val down = awaitFirstDown()
        onPosition(down.position, size)
        down.consume()
        drag(down.id) { change ->
            onPosition(change.position, size)
            change.consume()
        }
    }
}

/** The selected swatch's check: a dark circle this share of the swatch. */
private const val CHECK_RATIO = 0.6f
private const val CHECK_SCRIM_ALPHA = 0.35f

/** Where the spectrum starts when the current color isn't a hex one: a mid blue. */
private val DefaultCustomColor = Hsv(hue = 210f, saturation = 0.8f, value = 0.9f)

/** Just under a full turn, so the end of the bar doesn't wrap back to red. */
private const val MAX_HUE = HUE_DEGREES - 0.1f

/** The name's text, for a swatch's description. */
private val ColorName.labelRes: Int
    get() = when (this) {
        ColorName.RED -> R.string.core_ui_color_name_red
        ColorName.ORANGE -> R.string.core_ui_color_name_orange
        ColorName.AMBER -> R.string.core_ui_color_name_amber
        ColorName.YELLOW -> R.string.core_ui_color_name_yellow
        ColorName.LIME -> R.string.core_ui_color_name_lime
        ColorName.GREEN -> R.string.core_ui_color_name_green
        ColorName.EMERALD -> R.string.core_ui_color_name_emerald
        ColorName.TEAL -> R.string.core_ui_color_name_teal
        ColorName.CYAN -> R.string.core_ui_color_name_cyan
        ColorName.LIGHT_BLUE -> R.string.core_ui_color_name_light_blue
        ColorName.BLUE -> R.string.core_ui_color_name_blue
        ColorName.INDIGO -> R.string.core_ui_color_name_indigo
        ColorName.VIOLET -> R.string.core_ui_color_name_violet
        ColorName.PURPLE -> R.string.core_ui_color_name_purple
        ColorName.PINK -> R.string.core_ui_color_name_pink
        ColorName.GRAY -> R.string.core_ui_color_name_gray
    }
