package com.usesecuro.core.designsystem.component

import org.junit.Assert.assertEquals
import org.junit.Test

class LoadingDescriptionTest {

    @Test
    fun aWaitThatIsntSlowYetSaysOnlyWhatIsHappening() {
        assertEquals("Reading the receipt…", loadingDescription("Reading the receipt…", "Still reading.", slow = false))
    }

    @Test
    fun aSlowWaitAlsoSaysItIsStillGoing() {
        assertEquals(
            "Reading the receipt… Still reading.",
            loadingDescription("Reading the receipt…", "Still reading.", slow = true),
        )
    }

    @Test
    fun aDialogWithoutTextsSaysNothing() {
        assertEquals("", loadingDescription(null, null, slow = true))
    }
}
