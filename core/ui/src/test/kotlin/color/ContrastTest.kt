package com.usesecuro.core.ui.color

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.luminance
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ContrastTest {

    private val paper = Color(0xFFFFFFFF)
    private val night = Color(0xFF0F172A)

    @Test
    fun blackOnWhiteIsTheMaximum() {
        assertEquals(21f, contrastRatio(Color.Black, Color.White), 0.01f)
        assertEquals(1f, contrastRatio(paper, paper), 0.001f)
    }

    @Test
    fun paleCategoryColorsAreDeepenedOnALightPage() {
        listOf(0xFFF59E0B, 0xFF10B981, 0xFFEAB308, 0xFF06B6D4).forEach { argb ->
            val color = Color(argb)
            val tile = color.copy(alpha = 0.26f)
            val glyph = readableOn(color, tile, paper, 3f)
            assertTrue(contrastRatio(glyph, tile.compositeOver(paper)) >= 3f)
            assertTrue("deepened, not lifted", glyph.luminance() < color.luminance())
        }
    }

    @Test
    fun darkCategoryColorsAreLiftedOnADarkPage() {
        val violet = Color(0xFF6D28D9)
        val tile = violet.copy(alpha = 0.26f)
        val glyph = readableOn(violet, tile, night, 3f)
        assertTrue(contrastRatio(glyph, tile.compositeOver(night)) >= 3f)
        assertTrue("lifted, not deepened", glyph.luminance() > violet.luminance())
    }

    @Test
    fun aColorThatAlreadyReadsIsKept() {
        val indigo = Color(0xFF4F46E5)
        val glyph = readableOn(indigo, indigo.copy(alpha = 0.26f), paper, 3f)
        assertEquals(indigo, glyph)
    }
}
