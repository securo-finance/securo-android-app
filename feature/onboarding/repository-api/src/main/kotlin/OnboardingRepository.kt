package com.usesecuro.feature.onboarding.repositoryapi

import com.usesecuro.core.model.ClientCertificate
import com.usesecuro.core.model.CustomHeader
import com.usesecuro.core.model.ServerConfig
import kotlinx.coroutines.flow.Flow

/**
 * Bridge to the onboarding feature. This feature's UI and other features only see this
 * interface; the implementation lives in `:feature:onboarding:repository`.
 *
 * Onboarding order, as in the Immich app: optional client certificate → [checkServer] →
 * [createAdmin] when the server has no users yet → [completeOnboarding].
 */
interface OnboardingRepository {
    /** The saved server, or `null` while onboarding has not been completed. */
    val serverConfig: Flow<ServerConfig?>

    /** The client certificate sent to servers behind a mutual-TLS proxy, if any. */
    val clientCertificate: Flow<ClientCertificate?>

    /** Checks that [url] is a reachable, trusted Securo server, sending it [headers]. */
    suspend fun checkServer(url: ServerUrl, headers: List<CustomHeader> = emptyList()): ServerCheckResult

    /** Creates the server's first account (first-run setup). */
    suspend fun createAdmin(
        url: ServerUrl,
        request: AdminAccountRequest,
        headers: List<CustomHeader> = emptyList(),
    ): CreateAdminResult

    /** Saves the server with the [headers] every later request to it carries; a signed-in user's data syncs. */
    suspend fun completeOnboarding(url: ServerUrl, headers: List<CustomHeader> = emptyList())

    /** Leaves a server blocked by a proxy for later: the app works from its cache until it's reopened. */
    fun continueOffline()

    /** Uses a certificate the user picked from Android's credential storage. */
    suspend fun useSystemClientCertificate(alias: String): ClientCertificateResult

    /** Imports a PKCS#12 (.p12/.pfx) file. The password is cleared after use. */
    suspend fun importClientCertificate(file: ByteArray, password: CharArray): ClientCertificateResult

    suspend fun removeClientCertificate()
}
