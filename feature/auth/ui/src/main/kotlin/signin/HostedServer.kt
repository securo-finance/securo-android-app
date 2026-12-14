package com.usesecuro.feature.auth.ui.signin

import java.net.URI

/**
 * The server address to name on the sign-in steps: none on the hosted Securo this build ships
 * with ([defaultServer], blank for none). Its people never typed an address and "Securo" is all
 * they know; a self-hosted server keeps its address, so the person knows which one they are on.
 */
internal fun shownServerHost(serverHost: String?, defaultServer: String): String? {
    if (serverHost.isNullOrBlank()) return null
    val hosted = defaultServer.takeIf { it.isNotBlank() }
        ?.let { runCatching { URI(it.trim()).host }.getOrNull() }
    return serverHost.takeUnless { hosted != null && hosted.equals(serverHost.trim(), ignoreCase = true) }
}
