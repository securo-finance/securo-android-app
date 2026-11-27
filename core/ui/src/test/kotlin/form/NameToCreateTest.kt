package com.usesecuro.core.ui.form

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class NameToCreateTest {

    private val existing = listOf("Groceries", "Café", "Rent")

    @Test
    fun aSearchNoOptionIsNamedAfterIsOfferedTrimmed() {
        assertEquals("Gym", nameToCreate("  Gym ", existing))
    }

    @Test
    fun partialMatchesStillOfferTheExactName() {
        // "Groc" matches Groceries in the list, but no category is called "Groc".
        assertEquals("Groc", nameToCreate("Groc", existing))
    }

    @Test
    fun anExistingNameIgnoringCaseAndAccentsIsNotOffered() {
        assertNull(nameToCreate("cafe", existing))
        assertNull(nameToCreate("GROCERIES", existing))
        assertNull(nameToCreate(" rent ", existing))
    }

    @Test
    fun aBlankSearchOffersNothing() {
        assertNull(nameToCreate("", existing))
        assertNull(nameToCreate("   ", existing))
    }
}
