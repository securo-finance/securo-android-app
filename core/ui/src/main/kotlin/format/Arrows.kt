package com.usesecuro.core.ui.format

import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.LayoutDirection
import com.usesecuro.core.ui.R

private const val FORWARD = "→"
private const val BACKWARD = "←"
private val ARROW = Regex("\\s*[$FORWARD$BACKWARD]\\s*")
private const val FIRST_STRONG_ISOLATE = '\u2068'
private const val POP_DIRECTIONAL_ISOLATE = '\u2069'
private const val LEFT_TO_RIGHT_MARK = '\u200E'
private const val RIGHT_TO_LEFT_MARK = '\u200F'
private val DIRECTION_MARKS =
    Regex("[$FIRST_STRONG_ISOLATE$POP_DIRECTIONAL_ISOLATE$LEFT_TO_RIGHT_MARK$RIGHT_TO_LEFT_MARK]")

/**
 * [text] (a name the user typed, an email) set apart so its own direction can't move what is
 * around it. Without it, the arrow in "%1$s → %2$s" joins two Hebrew names and is drawn between
 * them in their order, pointing at the first one: "Salary → Savings" read as money into Salary.
 * Inside the isolates the name keeps its own direction; the arrow follows the screen's.
 */
fun isolate(text: String): String = "$FIRST_STRONG_ISOLATE$text$POP_DIRECTIONAL_ISOLATE"

/**
 * [text] laid out in the screen's direction, whatever its first letter is. A line that starts with
 * a name ("%1$s → %2$s") otherwise takes the name's direction: a Hebrew name on an English screen
 * turned the whole line, arrow included, right to left. Use with [isolate] on the names.
 */
@Composable
@ReadOnlyComposable
fun inLayoutDirection(text: String): String =
    (if (LocalLayoutDirection.current == LayoutDirection.Rtl) RIGHT_TO_LEFT_MARK else LEFT_TO_RIGHT_MARK) + text

/**
 * The arrow from one item to the next in reading order ("A → B", "1 → 4"): "←" in a right-to-left
 * layout (Hebrew), where the next item sits on the left. An arrow character doesn't mirror by
 * itself, so a plain "→" there would point back at the first item.
 */
@Composable
@ReadOnlyComposable
fun forwardArrow(): String = if (LocalLayoutDirection.current == LayoutDirection.Rtl) BACKWARD else FORWARD

/**
 * The word a screen reader says for [forwardArrow] ("to"). TalkBack reads the arrow character
 * itself as "right arrow", so "R$ 39,90 → R$ 44,90" was heard as a symbol name between two prices
 * instead of a change from one to the other. Give it to the arrow with [readAs].
 */
@Composable
@ReadOnlyComposable
fun arrowWord(): String = stringResource(R.string.core_ui_arrow_to)

/**
 * [text] as it should be heard: each arrow becomes [arrowWord] ("Checking → Savings" is read
 * "Checking to Savings"). For a text built with [forwardArrow], with [readAs].
 */
@Composable
@ReadOnlyComposable
fun spokenArrows(text: String): String = speakArrows(text, arrowWord())

/**
 * Has a screen reader read [spoken] as this text instead of what it shows, e.g.
 * `Text(forwardArrow(), Modifier.readAs(arrowWord()))` or `Modifier.readAs(spokenArrows(label))`.
 * Set as text, not as a content description: in a row that merges its children, one child's
 * content description would win over every other child's text and the row would be read as "to".
 */
fun Modifier.readAs(spoken: String): Modifier = clearAndSetSemantics { text = AnnotatedString(spoken) }

/** Replaces each arrow in [text] with [word], one space on each side; no arrow leaves it as is. */
fun speakArrows(text: String, word: String): String {
    val plain = text.replace(DIRECTION_MARKS, "")
    return if (!plain.contains(FORWARD) && !plain.contains(BACKWARD)) {
        plain
    } else {
        plain.replace(ARROW, " $word ").trim()
    }
}
