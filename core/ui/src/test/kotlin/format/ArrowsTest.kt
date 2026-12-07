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
    fun aSplitAndAnAddressChangeReadAsAChange() {
        assertEquals("1 to 100", speakArrows("1 → 100", "to"))
        assertEquals("Endereço a@x.com para b@x.com · Pendente", speakArrows("Endereço a@x.com → b@x.com · Pendente", "para"))
    }

    @Test
    fun aTradeWithoutAnArrowIsUnchanged() {
        val text = "10 × $150.00"
        assertSame(text, speakArrows(text, "to"))
    }

    @Test
    fun isolatedNamesAreHeardWithoutTheirMarks() {
        val shown = "\u200F${isolate("משכורת")} ← ${isolate("Savings")}"
        assertEquals("משכורת אל Savings", speakArrows(shown, "אל"))
        assertEquals("\u2068Salary\u2069", isolate("Salary"))
    }

    @Test
    fun textWithoutArrowsIsUnchanged() {
        val text = "Groceries · Checking"
        assertSame(text, speakArrows(text, "to"))
    }
}
