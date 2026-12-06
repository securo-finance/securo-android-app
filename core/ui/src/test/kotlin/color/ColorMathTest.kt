package com.usesecuro.core.ui.color

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ColorMathTest {

    @Test
    fun primariesAndGraysConvertBothWays() {
        assertEquals("#FF0000", Hsv(0f, 1f, 1f).toHex())
        assertEquals("#00FF00", Hsv(120f, 1f, 1f).toHex())
        assertEquals("#0000FF", Hsv(240f, 1f, 1f).toHex())
        assertEquals("#FFFFFF", Hsv(200f, 0f, 1f).toHex())
        assertEquals("#000000", Hsv(200f, 1f, 0f).toHex())
        assertEquals(Hsv(240f, 1f, 1f), hsvOf("#0000FF"))
    }

    @Test
    fun securoColorsSurviveARoundTrip() {
        listOf("#EF4444", "#10B981", "#3B82F6", "#8B5CF6", "#6B7280", "#F59E0B").forEach { hex ->
            assertEquals(hex, hsvOf(hex)!!.toHex())
        }
        assertEquals("#3B82F6", hsvOf("3b82f6")!!.toHex())
    }

    @Test
    fun notAColor() {
        assertNull(hsvOf("blue"))
        assertNull(hsvOf("#12345"))
    }

    @Test
    fun colorsHaveEverydayNames() {
        assertEquals(ColorName.RED, colorNameOf("#EF4444"))
        assertEquals(ColorName.RED, colorNameOf("#FF0010"))
        assertEquals(ColorName.RED, colorNameOf("#F43F5E"))
        assertEquals(ColorName.ORANGE, colorNameOf("#F97316"))
        assertEquals(ColorName.AMBER, colorNameOf("#F59E0B"))
        assertEquals(ColorName.YELLOW, colorNameOf("#EAB308"))
        assertEquals(ColorName.LIME, colorNameOf("#84CC16"))
        assertEquals(ColorName.GREEN, colorNameOf("#22C55E"))
        assertEquals(ColorName.EMERALD, colorNameOf("#10B981"))
        assertEquals(ColorName.TEAL, colorNameOf("#14B8A6"))
        assertEquals(ColorName.CYAN, colorNameOf("#06B6D4"))
        assertEquals(ColorName.LIGHT_BLUE, colorNameOf("#0EA5E9"))
        assertEquals(ColorName.BLUE, colorNameOf("#3B82F6"))
        assertEquals(ColorName.INDIGO, colorNameOf("#6366F1"))
        assertEquals(ColorName.VIOLET, colorNameOf("#8B5CF6"))
        assertEquals(ColorName.PURPLE, colorNameOf("#A855F7"))
        assertEquals(ColorName.PINK, colorNameOf("#EC4899"))
        assertEquals(ColorName.GRAY, colorNameOf("#6B7280"))
        assertEquals(ColorName.GRAY, colorNameOf("#64748B"))
        assertEquals(ColorName.GRAY, colorNameOf("#050505"))
        assertNull(colorNameOf("blue"))
    }

    /** A screen reader tells the swatches of one picker apart by name (amber was read "Orange"). */
    @Test
    fun noTwoPresetsOfAPickerShareAName() {
        val pickers = mapOf(
            "categories" to listOf(
                "#EF4444", "#F97316", "#F59E0B", "#EAB308", "#84CC16", "#10B981", "#14B8A6",
                "#06B6D4", "#3B82F6", "#6366F1", "#8B5CF6", "#EC4899", "#6B7280",
            ),
            "workspaces" to listOf(
                "#6366F1", "#8B5CF6", "#EC4899", "#EF4444", "#F97316", "#F59E0B", "#10B981",
                "#14B8A6", "#0EA5E9", "#64748B",
            ),
            "wallets" to listOf("#0EA5E9", "#3B82F6", "#10B981", "#F59E0B", "#EF4444", "#8B5CF6", "#EC4899", "#F97316"),
            "goals" to listOf("#3B82F6", "#10B981", "#F59E0B", "#EF4444", "#8B5CF6", "#EC4899", "#06B6D4", "#F97316"),
            "invoice accent" to listOf("#111827", "#4F46E5", "#2563EB", "#0891B2", "#059669", "#CA8A04", "#DC2626", "#DB2777"),
        )
        pickers.forEach { (picker, colors) ->
            val names = colors.map { colorNameOf(it) }
            assertEquals("$picker: $names", colors.size, names.toSet().size)
        }
    }
}
