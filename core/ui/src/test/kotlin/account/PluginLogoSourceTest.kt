package com.usesecuro.core.ui.account

import com.usesecuro.core.model.ServerConfig
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PluginLogoSourceTest {
    private val checksum = "0123456789abcdef".repeat(4)
    private val logoPath = "/api/plugins/logos/$checksum"

    @Test
    fun resolvesPluginLogoAtConfiguredServerOrigin() {
        val server = ServerConfig("https://securo.example:8443/finance/")
        assertEquals("https://securo.example:8443$logoPath", resolvePluginLogo(logoPath, server))
    }

    @Test
    fun onlyAcceptsTheServerRelativePluginLogoRoute() {
        val server = ServerConfig("https://securo.example/")
        listOf(
            "https://bank.example$logoPath",
            "//bank.example$logoPath",
            "/api/plugins/icons/$checksum",
            "/api/plugins/logos/logo.png",
            "$logoPath?size=large",
            "$logoPath/extra",
        ).forEach { assertNull(it, resolvePluginLogo(it, server)) }
    }

    @Test
    fun requiresHttpsOnConfiguredServer() {
        assertNull(resolvePluginLogo(logoPath, ServerConfig("http://securo.example/")))
    }
}
