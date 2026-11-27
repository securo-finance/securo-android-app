package com.usesecuro.feature.onboarding.repositoryapi

import java.net.URI
import java.net.URISyntaxException
import java.util.Locale

/**
 * A validated, normalized Securo server address (spec section 8, CODE-4): HTTPS only, no
 * credentials, query or fragment, lower-case host, and always ending with `/` so API paths resolve
 * under it (`https://host/securo/` + `api/health`).
 */
@JvmInline
value class ServerUrl private constructor(val value: String) {

    val host: String get() = URI(value).host

    companion object {
        private const val MAX_LENGTH = 2048

        fun parse(input: String): ServerUrlParseResult {
            val trimmed = input.trim()
            if (trimmed.isEmpty()) return ServerUrlParseResult.Invalid(ServerUrlError.EMPTY)
            if (trimmed.length > MAX_LENGTH) return ServerUrlParseResult.Invalid(ServerUrlError.MALFORMED)

            val withScheme = if ("://" in trimmed) trimmed else "https://$trimmed"
            val uri = try {
                URI(withScheme)
            } catch (_: URISyntaxException) {
                return ServerUrlParseResult.Invalid(ServerUrlError.MALFORMED)
            }

            val error = when {
                uri.scheme.equals("http", ignoreCase = true) -> ServerUrlError.INSECURE_SCHEME
                !uri.scheme.equals("https", ignoreCase = true) -> ServerUrlError.UNSUPPORTED_SCHEME
                uri.host.isNullOrBlank() -> ServerUrlError.MALFORMED
                uri.rawUserInfo != null -> ServerUrlError.CONTAINS_CREDENTIALS
                uri.rawQuery != null || uri.rawFragment != null -> ServerUrlError.CONTAINS_QUERY
                else -> null
            }
            if (error != null) return ServerUrlParseResult.Invalid(error)

            val host = uri.host.lowercase(Locale.ROOT)
            val port = if (uri.port == -1 || uri.port == HTTPS_DEFAULT_PORT) "" else ":${uri.port}"
            val path = uri.rawPath.orEmpty().trimEnd('/')
            return ServerUrlParseResult.Valid(ServerUrl("https://$host$port$path/"))
        }
    }
}

sealed interface ServerUrlParseResult {
    data class Valid(val url: ServerUrl) : ServerUrlParseResult
    data class Invalid(val error: ServerUrlError) : ServerUrlParseResult
}

enum class ServerUrlError {
    EMPTY,
    MALFORMED,
    /** `http://` — the app only talks HTTPS (NETWORK-1). */
    INSECURE_SCHEME,
    UNSUPPORTED_SCHEME,
    CONTAINS_CREDENTIALS,
    CONTAINS_QUERY,
}

/** HTTPS's default port, left out of the normalized address. */
private const val HTTPS_DEFAULT_PORT = 443
