package com.usesecuro.core.designsystem.icon

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The section and hub glyphs are one family (Material Symbols Rounded, drawn on its 960-unit grid)
 * and no two places share a glyph: Assets once wore Home's house, so its tile read as "go Home".
 */
class SecuroIconsGlyphTest {

    private val glyphs: Map<String, String> =
        File("src/main/res/drawable")
            .listFiles { file -> file.name.startsWith(PREFIX) && file.name.endsWith(".xml") }
            .orEmpty()
            .associate { file -> file.name.removePrefix(PREFIX).removeSuffix(".xml") to file.readText() }

    @Test
    fun everyGlyphIsMaterialSymbolsRounded() {
        assertTrue("no glyphs found", glyphs.isNotEmpty())
        glyphs.forEach { (name, xml) ->
            assertTrue("$name is not on the Material Symbols grid", SYMBOLS_GRID in xml)
        }
    }

    @Test
    fun differentPlacesNeverShareAGlyph() {
        val byPath = glyphs
            .filterKeys { it !in SAME_PLACE }
            .entries
            .groupBy({ (_, xml) -> PATH.findAll(xml).joinToString { it.groupValues[1] } }, { it.key })
        val shared = byPath.values.filter { it.size > 1 }
        assertEquals("glyphs drawn twice: $shared", emptyList<List<String>>(), shared)
    }

    private companion object {
        const val PREFIX = "core_designsystem_ic_"
        const val SYMBOLS_GRID = "android:viewportWidth=\"960\""
        val PATH = Regex("android:pathData=\"([^\"]+)\"")

        /** Bank connections lead to the banks behind Wealth's accounts: the same columns on purpose. */
        val SAME_PLACE = setOf("bank")
    }
}
