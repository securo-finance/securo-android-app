package com.usesecuro.core.common.text

import org.junit.Assert.assertEquals
import org.junit.Test

class SearchTextTest {
    @Test
    fun ignoresCaseAccentsAndOuterSpaces() {
        assertEquals("cafe jose", "  Café JOSÉ ".normalizedForSearch())
        assertEquals("sao paulo", "São Paulo".normalizedForSearch())
    }
}
