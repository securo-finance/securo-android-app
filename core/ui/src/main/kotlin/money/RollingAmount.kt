package com.usesecuro.core.ui.money

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.isSpecified
import com.usesecuro.core.designsystem.theme.NumberMotion
import java.math.BigDecimal

/**
 * Which characters of [from] and of [to] roll when one amount becomes the other. The two are lined
 * up from the end, so the cents sit over the cents and the units over the units whatever the number
 * of digits ("R$ 999,00" becoming "R$ 1.000,00"); a position rolls when its characters differ or
 * one side has none there.
 */
internal data class RollMask(val from: Set<Int>, val to: Set<Int>)

/** The amount a [RollingAmount] last settled on: its text and its exact value. */
internal data class ShownAmount(val text: String, val amount: BigDecimal)

/** Saves a [ShownAmount] as two strings, the value in plain notation so it comes back exact. */
internal val ShownAmountSaver: Saver<ShownAmount, Any> = listSaver(
    save = { listOf(it.text, it.amount.toPlainString()) },
    restore = { ShownAmount(it[0], BigDecimal(it[1])) },
)

internal fun rollMask(from: String, to: String): RollMask {
    val old = mutableSetOf<Int>()
    val new = mutableSetOf<Int>()
    repeat(maxOf(from.length, to.length)) { fromEnd ->
        val i = from.length - 1 - fromEnd
        val j = to.length - 1 - fromEnd
        if (from.getOrNull(i) != to.getOrNull(j)) {
            if (i >= 0) old += i
            if (j >= 0) new += j
        }
    }
    return RollMask(old, new)
}

/**
 * [text] (the formatted [amount]) that, when the amount changes, rolls the characters that changed
 * (up when it grew, down when it fell) on [NumberMotion]. At rest it is the plain text [content]
 * draws, so a long headline amount still shrinks to fit. While rolling it draws whole texts in
 * layers at the size that text settled on (what stays, the old characters leaving, the new ones
 * arriving), each with the others transparent, so every character keeps the exact place it has at
 * rest (tracking and kerning included) and nothing shifts when the roll ends. Screen readers read
 * only the final amount.
 */
@Composable
internal fun RollingAmount(
    text: String,
    amount: BigDecimal,
    style: TextStyle,
    color: Color,
    modifier: Modifier = Modifier,
    content: @Composable (onSize: (TextUnit) -> Unit) -> Unit,
) {
    // Saved with the screen, so an amount that changed while another screen was on top (the form
    // that saved a transaction) rolls from what was last seen when its screen comes back.
    var lastSeen by rememberSaveable(stateSaver = ShownAmountSaver) { mutableStateOf(ShownAmount(text, amount)) }
    val settled = lastSeen.text
    val settledAmount = lastSeen.amount
    var from by remember { mutableStateOf<String?>(null) }
    var up by remember { mutableStateOf(true) }
    var settledSize by remember { mutableStateOf(style.fontSize) }
    val progress = remember { Animatable(1f) }
    // Before the effect below starts, a new value shows its old characters, never a flash of the new ones.
    val changing = text != settled && amount.compareTo(settledAmount) != 0
    LaunchedEffect(text) {
        if (text == settled) return@LaunchedEffect
        val moved = amount.compareTo(settledAmount)
        if (moved != 0) {
            from = settled
            up = moved > 0
            progress.snapTo(0f)
        }
        lastSeen = ShownAmount(text, amount)
        if (moved != 0) {
            progress.animateTo(1f, NumberMotion.roll)
            from = null
        }
    }
    val rollingFrom = if (changing) settled else from
    if (rollingFrom == null) {
        Box(modifier) { content { settledSize = it } }
        return
    }
    val shown = if (changing) 0f else progress.value
    val rollStyle = if (settledSize.isSpecified) style.copy(fontSize = settledSize) else style
    val mask = rollMask(rollingFrom, text)
    // New characters come from below as the value grows (an odometer turning forward), from above as it falls.
    val direction = if (up) 1f else -1f
    // Laid out left to right and lined up at the end, like the mask: the units stay over the units.
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        Box(
            modifier.clipToBounds().clearAndSetSemantics { contentDescription = text },
            contentAlignment = Alignment.BottomEnd,
        ) {
            AmountText(only(text, mask.to, keep = false, color), rollStyle, color)
            AmountText(
                only(rollingFrom, mask.from, keep = true, color),
                rollStyle,
                color,
                Modifier.graphicsLayer {
                    translationY = -direction * size.height * shown
                    alpha = 1f - shown
                },
            )
            AmountText(
                only(text, mask.to, keep = true, color),
                rollStyle,
                color,
                Modifier.graphicsLayer {
                    translationY = direction * size.height * (1f - shown)
                    alpha = shown
                },
            )
        }
    }
}

/** [text] with only the characters at [indices] visible ([keep]) or all but them, laid out as the whole text. */
private fun only(text: String, indices: Set<Int>, keep: Boolean, color: Color): AnnotatedString =
    buildAnnotatedString {
        text.forEachIndexed { index, char ->
            if ((index in indices) == keep) {
                withStyle(SpanStyle(color = color)) { append(char) }
            } else {
                withStyle(SpanStyle(color = Color.Transparent)) { append(char) }
            }
        }
    }
