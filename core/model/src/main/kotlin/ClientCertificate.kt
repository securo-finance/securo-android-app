package com.usesecuro.core.model

/**
 * The TLS client certificate sent to the server, for reverse proxies that require mutual TLS.
 * Mirrors the Immich app's "SSL client certificate" setting.
 */
data class ClientCertificate(
    /** Subject of the certificate, e.g. `CN=alex-phone`. */
    val subject: String,
    val source: Source,
) {
    enum class Source {
        /** Chosen from Android's credential storage (KeyChain); the key never leaves the system. */
        SYSTEM,

        /** Imported from a PKCS#12 file into the app's Android Keystore. */
        IMPORTED,
    }
}
