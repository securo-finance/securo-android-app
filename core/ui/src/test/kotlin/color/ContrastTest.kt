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

    @Test
    fun everyPresetSwatchCheckReads() {
        // Every color field's presets: categories, goals, wallets, workspaces and invoice accents.
        listOf(
            0xFFEF4444, 0xFFF97316, 0xFFF59E0B, 0xFFEAB308, 0xFF84CC16, 0xFF10B981, 0xFF14B8A6,
            0xFF06B6D4, 0xFF3B82F6, 0xFF6366F1, 0xFF8B5CF6, 0xFFEC4899, 0xFF6B7280, 0xFF0EA5E9,
            0xFF111827, 0xFF4F46E5, 0xFF2563EB, 0xFF0891B2, 0xFF059669, 0xFFCA8A04, 0xFFDC2626,
            0xFFDB2777,
        ).forEach { argb ->
            val fill = Color(argb)
            assertTrue(argb.toString(16), contrastRatio(markOn(fill), fill) >= MARK_MIN_CONTRAST)
        }
    }

    @Test
    fun aLightSwatchGetsADeepShadeOfItsOwnHue() {
        val yellow = Color(0xFFEAB308)
        val mark = markOn(yellow)
        assertTrue(contrastRatio(mark, yellow) >= 4.5f)
        assertTrue("deepened", mark.luminance() < yellow.luminance())
        assertTrue("still warm, not black", mark.red > mark.blue)
    }

    @Test
    fun aDeepSwatchKeepsItsWhiteCheck() {
        assertEquals(Color.White, markOn(Color(0xFF3B82F6)))
        assertEquals(Color.White, markOn(Color(0xFF111827)))
    }
}
