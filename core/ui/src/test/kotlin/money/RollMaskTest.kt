package com.usesecuro.core.ui.money

import androidx.compose.runtime.saveable.SaverScope
import org.junit.Assert.assertEquals
import java.math.BigDecimal
import org.junit.Test

class RollMaskTest {

    @Test
    fun onlyTheChangedCharactersRoll() {
        // "$1,234.50" to "$1,240.10": the 3, the 4 and the 5 change.
        assertEquals(RollMask(setOf(4, 5, 7), setOf(4, 5, 7)), rollMask("$1,234.50", "$1,240.10"))
    }

    @Test
    fun linesUpFromTheEndWhenTheLengthChanges() {
        val mask = rollMask("R$ 999,00", "R$ 1.000,00")
        // The cents stay over the cents; everything from the units to the left rolls.
        assertEquals(setOf(0, 1, 2, 3, 4, 5), mask.from)
        assertEquals(setOf(0, 1, 2, 3, 4, 5, 6, 7), mask.to)
    }

    @Test
    fun theShownAmountComesBackExact() {
        val shown = ShownAmount("R$ 1.234,50", BigDecimal("1234.50"))
        val saved = with(ShownAmountSaver) { SaverScope { true }.save(shown) }
        val restored = ShownAmountSaver.restore(requireNotNull(saved))
        // The scale survives too, so "1234.50" isn't read back as a different amount than "1234.5".
        assertEquals(shown, restored)
    }

    @Test
    fun aHugeAmountIsSavedWithoutExponent() {
        val shown = ShownAmount("$1E+3", BigDecimal("1E+3"))
        val saved = with(ShownAmountSaver) { SaverScope { true }.save(shown) }
        assertEquals(listOf("$1E+3", "1000"), saved)
    }

    @Test
    fun sameTextRollsNothing() {
        assertEquals(RollMask(emptySet(), emptySet()), rollMask("€ 12,00", "€ 12,00"))
    }
}
