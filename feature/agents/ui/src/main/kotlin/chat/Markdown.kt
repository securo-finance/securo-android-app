package com.usesecuro.feature.agents.ui.chat

import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle

/**
 * The agent writes Markdown (like the web shows it). The chat reads the part an answer uses:
 * headings, lists, tables, code, rules, and bold, italic, code and links inside a line. Links
 * show as text only: an answer never opens a page by itself, and the address is in the text.
 */
internal sealed interface MarkdownBlock {
    data class Paragraph(val text: String) : MarkdownBlock

    data class Heading(val level: Int, val text: String) : MarkdownBlock

    /** [marker] is "•" for a bullet, or the item's own number ("2."). */
    data class ListItem(val marker: String, val text: String, val depth: Int) : MarkdownBlock

    data class Code(val text: String) : MarkdownBlock

    /** A `securo-chart` block: its JSON, drawn as a chart (see [decodeAgentChart]). */
    data class Chart(val json: String) : MarkdownBlock

    /** A `securo-chart` block still streaming: a placeholder until it closes. */
    data object ChartPending : MarkdownBlock

    data class Table(val header: List<String>, val rows: List<List<String>>) : MarkdownBlock

    data object Rule : MarkdownBlock
}

/** The blocks of [markdown]. Unfinished syntax (an answer still streaming) reads as plain text. */
internal fun parseMarkdown(markdown: String): List<MarkdownBlock> {
    val blocks = mutableListOf<MarkdownBlock>()
    val lines = markdown.replace("\r\n", "\n").lines()
    val paragraph = mutableListOf<String>()
    fun flush() {
        if (paragraph.isNotEmpty()) blocks += MarkdownBlock.Paragraph(paragraph.joinToString("\n"))
        paragraph.clear()
    }
    var i = 0
    while (i < lines.size) {
        val line = lines[i]
        val trimmed = line.trim()
        when {
            trimmed.startsWith(FENCE) -> {
                flush()
                val language = trimmed.removePrefix(FENCE).trim().lowercase()
                val code = mutableListOf<String>()
                i++
                while (i < lines.size && !lines[i].trim().startsWith(FENCE)) code += lines[i++]
                val text = code.joinToString("\n").trimEnd()
                blocks += when {
                    language != CHART_LANGUAGE -> MarkdownBlock.Code(text)
                    i < lines.size -> MarkdownBlock.Chart(text)
                    else -> MarkdownBlock.ChartPending
                }
            }
            trimmed.isEmpty() -> flush()
            RULE.matches(trimmed) -> {
                flush()
                blocks += MarkdownBlock.Rule
            }
            HEADING.matchEntire(trimmed) != null -> {
                flush()
                val match = HEADING.matchEntire(trimmed)!!
                blocks += MarkdownBlock.Heading(match.groupValues[1].length, match.groupValues[2].trim())
            }
            LIST_ITEM.matchEntire(line) != null -> {
                flush()
                val (indent, mark, text) = LIST_ITEM.matchEntire(line)!!.destructured
                val marker = if (mark.first().isDigit()) mark.dropLast(1) + "." else BULLET
                blocks += MarkdownBlock.ListItem(marker, text.trim(), indent.length / INDENT)
            }
            trimmed.startsWith("|") && lines.getOrNull(i + 1)?.trim()?.let(TABLE_DIVIDER::matches) == true -> {
                flush()
                val header = cells(trimmed)
                val rows = mutableListOf<List<String>>()
                i += 2
                while (i < lines.size && lines[i].trim().startsWith("|")) rows += cells(lines[i++].trim())
                blocks += MarkdownBlock.Table(header, rows.map { row -> List(header.size) { row.getOrElse(it) { "" } } })
                continue
            }
            else -> paragraph += trimmed
        }
        i++
    }
    flush()
    return blocks
}

private fun cells(row: String): List<String> = row.trim('|').split('|').map { it.trim() }

/** Bold, italic, code and links inside one block, in the given styles. */
internal fun inlineMarkdown(text: String, styles: InlineStyles): AnnotatedString = buildAnnotatedString {
    var bold = false
    var italic = false
    val run = StringBuilder()
    fun flush() {
        if (run.isEmpty()) return
        val style = SpanStyle(
            fontWeight = if (bold) FontWeight.SemiBold else null,
            fontStyle = if (italic) FontStyle.Italic else null,
        )
        if (bold || italic) withStyle(style) { append(run) } else append(run)
        run.clear()
    }
    var i = 0
    while (i < text.length) {
        val c = text[i]
        val next = text.getOrNull(i + 1)
        when {
            c == '\\' && next != null && next in ESCAPABLE -> {
                run.append(next)
                i += 2
                continue
            }
            (c == '*' || c == '_') && next == c && (bold || text.indexOf("$c$c", i + 2) >= 0) -> {
                flush()
                bold = !bold
                i += 2
                continue
            }
            c == '*' && (italic || (next != null && next != '*' && !next.isWhitespace() && text.indexOf('*', i + 1) >= 0)) -> {
                flush()
                italic = !italic
            }
            // Snake_case words keep their underscores: only one at a word's edge is emphasis.
            c == '_' && isEmphasisUnderscore(text, i, italic) -> {
                flush()
                italic = !italic
            }
            c == '`' && text.indexOf('`', i + 1) > i -> {
                flush()
                val end = text.indexOf('`', i + 1)
                withStyle(styles.code) { append(text.substring(i + 1, end)) }
                i = end + 1
                continue
            }
            c == '[' -> {
                val link = LINK.matchAt(text, i)
                if (link != null) {
                    flush()
                    withStyle(styles.link) { append(link.groupValues[1]) }
                    i += link.value.length
                    continue
                }
                run.append(c)
            }
            else -> run.append(c)
        }
        i++
    }
    flush()
}

private fun isEmphasisUnderscore(text: String, i: Int, open: Boolean): Boolean {
    val before = text.getOrNull(i - 1)
    val after = text.getOrNull(i + 1)
    return if (open) {
        after == null || !after.isLetterOrDigit()
    } else {
        (before == null || !before.isLetterOrDigit()) && after != null && !after.isWhitespace() &&
            text.indexOf('_', i + 1) >= 0
    }
}

/** How code and links look inside a line; bold and italic are the font's own. */
internal data class InlineStyles(val code: SpanStyle, val link: SpanStyle)

private const val FENCE = "```"

/** The fence language the web draws as a chart. */
private const val CHART_LANGUAGE = "securo-chart"
private const val BULLET = "•"

/** Spaces a nested list item is indented by, per level. */
private const val INDENT = 2
private const val ESCAPABLE = "\\`*_[]()#+-.!|"
private val HEADING = Regex("""^(#{1,6})\s+(.+)$""")
private val LIST_ITEM = Regex("""^(\s*)([-*+]|\d{1,3}[.)])\s+(.+)$""")
private val RULE = Regex("""^(-{3,}|\*{3,}|_{3,})$""")
private val TABLE_DIVIDER = Regex("""^\|?\s*:?-{2,}:?\s*(\|\s*:?-{2,}:?\s*)*\|?$""")
private val LINK = Regex("""\[([^\]\n]+)]\(([^)\s]+)\)""")
