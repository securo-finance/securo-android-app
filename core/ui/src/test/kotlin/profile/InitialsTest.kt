package com.usesecuro.core.ui.profile

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class InitialsTest {

    @Test
    fun nameGivesFirstAndLastInitials() {
        assertEquals("AS", initialsOf("alex  maria silva", "x@example.com"))
        assertEquals("A", initialsOf("Alex", "alex.silva@example.com"))
    }

    @Test
    fun withoutANameTheEmailIsUsed() {
        assertEquals("AS", initialsOf(null, "alex.silva@example.com"))
        assertEquals("AL", initialsOf("  ", "alex@example.com"))
    }

    @Test
    fun nothingKnownGivesNull() {
        assertNull(initialsOf(null, null))
        assertNull(initialsOf(null, "@example.com"))
    }
}
