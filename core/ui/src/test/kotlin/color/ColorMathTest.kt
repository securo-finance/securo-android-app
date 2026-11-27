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
        assertEquals(ColorName.ORANGE, colorNameOf("#F97316"))
        assertEquals(ColorName.YELLOW, colorNameOf("#EAB308"))
        assertEquals(ColorName.GREEN, colorNameOf("#10B981"))
        assertEquals(ColorName.TEAL, colorNameOf("#06B6D4"))
        assertEquals(ColorName.BLUE, colorNameOf("#3B82F6"))
        assertEquals(ColorName.PURPLE, colorNameOf("#8B5CF6"))
        assertEquals(ColorName.PINK, colorNameOf("#EC4899"))
        assertEquals(ColorName.GRAY, colorNameOf("#6B7280"))
        assertEquals(ColorName.GRAY, colorNameOf("#050505"))
        assertNull(colorNameOf("blue"))
    }
}
