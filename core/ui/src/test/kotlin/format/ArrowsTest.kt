package com.usesecuro.core.ui.format

import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Test

class ArrowsTest {

    @Test
    fun anArrowBetweenTwoItemsIsReadAsTheWord() {
        assertEquals("Checking to Savings", speakArrows("Checking → Savings", "to"))
        assertEquals("Conta para Poupança", speakArrows("Conta → Poupança", "para"))
    }

    @Test
    fun theRightToLeftArrowIsReadTheSameWay() {
        assertEquals("חיסכון אל עו״ש", speakArrows("חיסכון ← עו״ש", "אל"))
    }

    @Test
    fun aLeadingArrowLeavesNoLeadingSpace() {
        assertEquals("to Groceries", speakArrows("→ Groceries", "to"))
    }

    @Test
    fun everyArrowIsReplaced() {
        assertEquals("to Groceries, to Payee: Uber", speakArrows("→ Groceries, → Payee: Uber", "to"))
    }

    @Test
    fun textWithoutArrowsIsUnchanged() {
        val text = "Groceries · Checking"
        assertSame(text, speakArrows(text, "to"))
    }
}
