package com.usesecuro.feature.agents.ui.chat

import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MarkdownTest {

    private val styles = InlineStyles(code = SpanStyle(fontStyle = FontStyle.Normal), link = SpanStyle(textDecoration = TextDecoration.Underline))

    @Test
    fun readsTheBlocksOfAnAnswer() {
        val answer = """
            ## Groceries
            You spent **R$ 10**.
            Mostly at the market.

            - Market
              - Fair
            2. Second

            | Store | Amount |
            |---|---:|
            | Market | R$ 6 |
            | Fair |

            ---
            ```
            total = 10
            ```
        """.trimIndent()

        assertEquals(
            listOf(
                MarkdownBlock.Heading(2, "Groceries"),
                MarkdownBlock.Paragraph("You spent **R$ 10**.\nMostly at the market."),
                MarkdownBlock.ListItem("•", "Market", depth = 0),
                MarkdownBlock.ListItem("•", "Fair", depth = 1),
                MarkdownBlock.ListItem("2.", "Second", depth = 0),
                MarkdownBlock.Table(listOf("Store", "Amount"), listOf(listOf("Market", "R$ 6"), listOf("Fair", ""))),
                MarkdownBlock.Rule,
                MarkdownBlock.Code("total = 10"),
            ),
            parseMarkdown(answer),
        )
    }

    @Test
    fun anUnfinishedCodeBlockStillShowsWhileStreaming() {
        assertEquals(listOf(MarkdownBlock.Code("let x")), parseMarkdown("```\nlet x"))
    }

    @Test
    fun aChartBlockIsAChartOnceClosedAndAPlaceholderWhileStreaming() {
        val json = """{"type":"bar","data":[{"x":"Food","y":500}]}"""

        assertEquals(
            listOf(MarkdownBlock.Paragraph("Here:"), MarkdownBlock.Chart(json), MarkdownBlock.Paragraph("Done.")),
            parseMarkdown("Here:\n```securo-chart\n$json\n```\nDone."),
        )
        assertEquals(listOf(MarkdownBlock.ChartPending), parseMarkdown("```securo-chart\n{\"type\":\"ba"))
        assertEquals(listOf(MarkdownBlock.Code("{}")), parseMarkdown("```json\n{}\n```"))
    }

    @Test
    fun boldItalicCodeAndLinksLoseTheirMarks() {
        val text = inlineMarkdown("**Bold**, *italic*, _also_, `code` and [Securo](https://usesecuro.com)", styles)

        assertEquals("Bold, italic, also, code and Securo", text.text)
        val bold = text.spanStyles.single { it.item.fontWeight == FontWeight.SemiBold }
        assertEquals("Bold", text.text.substring(bold.start, bold.end))
        val italics = text.spanStyles.filter { it.item.fontStyle == FontStyle.Italic }.map { text.text.substring(it.start, it.end) }
        assertEquals(listOf("italic", "also"), italics)
        val link = text.spanStyles.single { it.item.textDecoration == TextDecoration.Underline }
        assertEquals("Securo", text.text.substring(link.start, link.end))
    }

    @Test
    fun lonelyMarksStayAsTyped() {
        // Maths, snake_case and a bold not closed yet (still streaming) read as plain text.
        val text = inlineMarkdown("5 * 3 in list_transactions and **half", styles)

        assertEquals("5 * 3 in list_transactions and **half", text.text)
        assertTrue(text.spanStyles.isEmpty())
    }

    @Test
    fun anEscapedMarkIsText() {
        assertEquals("*not italic*", inlineMarkdown("\\*not italic\\*", styles).text)
    }

    @Test
    fun toolNamesReadAsWords() {
        assertEquals("list transactions", "list_transactions".toolLabel())
    }
}
