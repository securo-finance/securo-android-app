package com.usesecuro.feature.onboarding.repository

import com.usesecuro.core.datastore.ServerConfigDataSource
import com.usesecuro.core.model.ClientCertificate
import com.usesecuro.core.model.CustomHeader
import com.usesecuro.core.model.ServerConfig
import com.usesecuro.core.model.SessionState
import com.usesecuro.core.network.ProxyBlock
import com.usesecuro.core.security.clientcert.ClientCertificateImportResult
import com.usesecuro.core.security.clientcert.ClientCertificateManager
import com.usesecuro.core.session.SessionManager
import com.usesecuro.core.syncapi.SyncRequester
import com.usesecuro.feature.onboarding.data.remote.OnboardingRemoteDataSource
import com.usesecuro.feature.onboarding.repositoryapi.AdminAccountRequest
import com.usesecuro.feature.onboarding.repositoryapi.ClientCertificateResult
import com.usesecuro.feature.onboarding.repositoryapi.CreateAdminResult
import com.usesecuro.feature.onboarding.repositoryapi.OnboardingRepository
import com.usesecuro.feature.onboarding.repositoryapi.ServerCheckResult
import com.usesecuro.feature.onboarding.repositoryapi.ServerUrl
import kotlinx.coroutines.flow.Flow
import javax.inject.Inject

/** Onboarding needs the network by nature, so it is not offline-first: it only persists the result. */
internal class DefaultOnboardingRepository @Inject constructor(
    private val remoteDataSource: OnboardingRemoteDataSource,
    private val serverConfigDataSource: ServerConfigDataSource,
    private val clientCertificateManager: ClientCertificateManager,
    private val sessionManager: SessionManager,
    private val syncRequester: SyncRequester,
) : OnboardingRepository {

    override val serverConfig: Flow<ServerConfig?> = serverConfigDataSource.serverConfig

    override val clientCertificate: Flow<ClientCertificate?> = clientCertificateManager.certificate

    override suspend fun checkServer(url: ServerUrl, headers: List<CustomHeader>): ServerCheckResult =
        remoteDataSource.checkServer(url, headers)

    override suspend fun createAdmin(
        url: ServerUrl,
        request: AdminAccountRequest,
        headers: List<CustomHeader>,
    ): CreateAdminResult = remoteDataSource.createAdmin(url, request, headers)

    override suspend fun completeOnboarding(url: ServerUrl, headers: List<CustomHeader>) {
        serverConfigDataSource.setServerConfig(ServerConfig(baseUrl = url.value, customHeaders = headers))
        // This server just answered: a block noted earlier for the same headers is over.
        ProxyBlock.clear()
        // New headers for a session a proxy had blocked: send what waited meanwhile.
        if (sessionManager.state.value == SessionState.SignedIn) syncRequester.requestSync()
    }

    override fun continueOffline() = ProxyBlock.putOff()

    override suspend fun useSystemClientCertificate(alias: String): ClientCertificateResult =
        clientCertificateManager.useSystemCertificate(alias)
            ?.let(ClientCertificateResult::Success)
            ?: ClientCertificateResult.Unavailable

    override suspend fun importClientCertificate(file: ByteArray, password: CharArray): ClientCertificateResult =
        when (val result = clientCertificateManager.importPkcs12(file, password)) {
            is ClientCertificateImportResult.Success -> ClientCertificateResult.Success(result.certificate)
            ClientCertificateImportResult.InvalidFileOrPassword,
            ClientCertificateImportResult.NoPrivateKey,
            -> ClientCertificateResult.Invalid
        }

    override suspend fun removeClientCertificate() = clientCertificateManager.remove()
}
