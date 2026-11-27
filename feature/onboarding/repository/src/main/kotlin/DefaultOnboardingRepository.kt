package com.usesecuro.feature.onboarding.repository

import com.usesecuro.core.datastore.ServerConfigDataSource
import com.usesecuro.core.model.ClientCertificate
import com.usesecuro.core.model.ServerConfig
import com.usesecuro.core.security.clientcert.ClientCertificateImportResult
import com.usesecuro.core.security.clientcert.ClientCertificateManager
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
) : OnboardingRepository {

    override val serverConfig: Flow<ServerConfig?> = serverConfigDataSource.serverConfig

    override val clientCertificate: Flow<ClientCertificate?> = clientCertificateManager.certificate

    override suspend fun checkServer(url: ServerUrl): ServerCheckResult = remoteDataSource.checkServer(url)

    override suspend fun createAdmin(url: ServerUrl, request: AdminAccountRequest): CreateAdminResult =
        remoteDataSource.createAdmin(url, request)

    override suspend fun completeOnboarding(url: ServerUrl) {
        serverConfigDataSource.setServerConfig(ServerConfig(baseUrl = url.value))
    }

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
