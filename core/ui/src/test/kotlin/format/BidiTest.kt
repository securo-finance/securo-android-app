package com.usesecuro.core.ui.format

import org.junit.Assert.assertEquals
import org.junit.Test
import java.util.Locale

class BidiTest {

    // Built from code points, so the source shows no invisible characters.
    private val isolate = Char(0x2066).toString()
    private val pop = Char(0x2069).toString()
    private val rightToLeftMark = Char(0x200F).toString()

    @Test
    fun rightToLeftLanguagesGetTheTextAsOneLeftToRightUnit() {
        assertEquals("$isolate+12%$pop", isolateLtr("+12%", Locale.forLanguageTag("he")))
        assertEquals("$isolate+12%$pop", isolateLtr("+12%", Locale.of("iw")))
    }

    @Test
    fun directionMarksInsideAreDroppedSoTheSpaceStays() {
        assertEquals(
            "${isolate}1,082.00 DOP$pop",
            isolateLtr("${rightToLeftMark}1,082.00 ${rightToLeftMark}DOP", Locale.forLanguageTag("he")),
        )
    }

    @Test
    fun otherLanguagesAreUnchanged() {
        assertEquals("+12%", isolateLtr("+12%", Locale.ENGLISH))
        assertEquals("${rightToLeftMark}1 DOP", isolateLtr("${rightToLeftMark}1 DOP", Locale.GERMAN))
    }
}
