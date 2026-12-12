package com.usesecuro.core.ui.account

import com.usesecuro.core.model.ServerConfig
import java.net.URI

private val pluginLogoPath = Regex("/api/plugins/logos/[0-9a-f]{64}")

internal fun resolvePluginLogo(logoUrl: String, server: ServerConfig): String? {
    if (!pluginLogoPath.matches(logoUrl)) return null
    val baseUrl = runCatching { URI(server.baseUrl) }.getOrNull() ?: return null
    if (!baseUrl.scheme.equals("https", ignoreCase = true) || baseUrl.host == null || baseUrl.rawUserInfo != null) {
        return null
    }
    return baseUrl.resolve(logoUrl).toASCIIString()
}
