package com.usesecuro.feature.accounts.ui.component

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PluginLogosTest {
    private val checksum = "0123456789abcdef".repeat(4)
    private val logoPath = "/api/plugins/logos/$checksum"

    @Test
    fun resolvesAtTheServersAddress() {
        assertEquals("https://securo.example$logoPath", resolvePluginLogo(logoPath, "https://securo.example/"))
        assertEquals("https://securo.example:8443$logoPath", resolvePluginLogo(logoPath, "https://securo.example:8443/"))
    }

    @Test
    fun keepsTheServersPathLikeTheAppsOtherRequests() {
        assertEquals("https://securo.example/finance$logoPath", resolvePluginLogo(logoPath, "https://securo.example/finance/"))
        assertEquals("https://securo.example/finance$logoPath", resolvePluginLogo(logoPath, "https://securo.example/finance"))
    }

    @Test
    fun onlyTheServersOwnPluginLogoPath() {
        listOf(
            "https://bank.example$logoPath",
            "//bank.example$logoPath",
            "/api/plugins/icons/$checksum",
            "/api/plugins/logos/logo.png",
            "/api/plugins/logos/${checksum.uppercase()}",
            "$logoPath?size=large",
            "$logoPath/extra",
            "../$logoPath",
        ).forEach { url ->
            assertFalse(url, isPluginLogo(url))
            assertNull(url, resolvePluginLogo(url, "https://securo.example/"))
        }
        assertTrue(isPluginLogo(logoPath))
    }

    @Test
    fun onlyOverHttpsToAPlainHost() {
        assertNull(resolvePluginLogo(logoPath, "http://securo.example/"))
        assertNull(resolvePluginLogo(logoPath, "https://user:secret@securo.example/"))
        assertNull(resolvePluginLogo(logoPath, "not a url"))
    }
}
