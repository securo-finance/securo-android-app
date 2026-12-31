package com.usesecuro.feature.onboarding.repositoryapi

import com.usesecuro.core.model.ClientCertificate

/** Why the app could not reach or talk to the server. */
enum class ConnectionError {
    UNKNOWN_HOST,
    UNREACHABLE,
    TIMEOUT,

    /**
     * Android 17 dropped the packets: the address is on the local network and local-network
     * access was not granted. The socket reports that as a timeout, so it is not [TIMEOUT].
     */
    LOCAL_NETWORK_PERMISSION,

    /**
     * Android does not trust the server's certificate. For a self-signed server, the user installs
     * its CA certificate in the device settings, as with the Immich app.
     */
    UNTRUSTED_CERTIFICATE,

    /** The certificate does not list the address the user typed. */
    HOSTNAME_MISMATCH,

    /** TLS failed otherwise, e.g. a reverse proxy rejected the handshake. */
    TLS_HANDSHAKE,

    /** A reverse proxy in front of the server asks for a client certificate (mutual TLS). */
    CLIENT_CERTIFICATE_REQUIRED,
    SERVER_ERROR,
}

/** Optional server features, from `GET /api/info`. */
data class ServerFeatures(
    val agents: Boolean,
    val isBRDirectTreasure: Boolean,
)

data class ServerDetails(
    /** `false` on a fresh install: the first account must be created (first-run setup). */
    val hasUsers: Boolean,
    val features: ServerFeatures,
)

sealed interface ServerCheckResult {
    data class Compatible(val details: ServerDetails) : ServerCheckResult

    /** The host answered over HTTPS but does not speak the Securo API. */
    data object NotSecuro : ServerCheckResult

    data class Failure(val error: ConnectionError) : ServerCheckResult
}

/** First-run setup: the server's first (admin) account. Mirrors `POST /api/setup/create-admin`. */
data class AdminAccountRequest(
    val email: String,
    val password: String,
    val name: String,
    /** ISO 4217 code of the workspace's primary currency. */
    val currency: String,
    /** One of Securo's supported languages, e.g. `en`, `pt-BR`. */
    val language: String,
) {
    override fun toString(): String = "AdminAccountRequest(email=$email, name=$name, currency=$currency)"
}

sealed interface CreateAdminResult {
    data object Success : CreateAdminResult

    /** Someone else created the first account in the meantime; the user should sign in instead. */
    data object AlreadyCompleted : CreateAdminResult

    /** The server only allows single sign-on (OIDC); local accounts are disabled. */
    data object LocalAuthDisabled : CreateAdminResult

    /** The server rejected the input (e.g. email format, weak password). */
    data class Rejected(val message: String?) : CreateAdminResult

    data class Failure(val error: ConnectionError) : CreateAdminResult
}

sealed interface ClientCertificateResult {
    data class Success(val certificate: ClientCertificate) : ClientCertificateResult

    /** Not a PKCS#12 (.p12/.pfx) file, the password is wrong, or it holds no private key. */
    data object Invalid : ClientCertificateResult

    /** The chosen system certificate could not be accessed. */
    data object Unavailable : ClientCertificateResult
}
