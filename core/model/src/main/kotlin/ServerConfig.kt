package com.usesecuro.core.model

/**
 * The user's self-hosted Securo server.
 *
 * Trust follows Android's own rules (system and user-installed CAs), as the Immich app does: a
 * self-signed server works once its CA is installed in the device settings.
 *
 * @property baseUrl normalized HTTPS URL ending with `/`, e.g. `https://securo.example.com/`.
 * @property customHeaders sent with every request to this server and to no other.
 */
data class ServerConfig(
    val baseUrl: String,
    val customHeaders: List<CustomHeader> = emptyList(),
)
