package com.usesecuro.feature.auth.ui.signin

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class HostedServerTest {
    @Test
    fun hostedServerIsNotNamed() {
        assertNull(shownServerHost("app.usesecuro.com", "https://app.usesecuro.com"))
        assertNull(shownServerHost("APP.usesecuro.com", "https://app.usesecuro.com/"))
    }

    @Test
    fun ownServerKeepsItsAddress() {
        assertEquals("securo.lan", shownServerHost("securo.lan", "https://app.usesecuro.com"))
    }

    @Test
    fun buildWithoutHostedServerNamesEveryServer() {
        assertEquals("securo.lan", shownServerHost("securo.lan", ""))
    }

    @Test
    fun noServerNoAddress() {
        assertNull(shownServerHost(null, "https://app.usesecuro.com"))
        assertNull(shownServerHost(" ", ""))
    }
}
