package com.usesecuro.feature.onboarding.testing

import com.usesecuro.core.model.ClientCertificate
import com.usesecuro.core.model.CustomHeader
import com.usesecuro.core.model.ServerConfig
import com.usesecuro.feature.onboarding.repositoryapi.AdminAccountRequest
import com.usesecuro.feature.onboarding.repositoryapi.ClientCertificateResult
import com.usesecuro.feature.onboarding.repositoryapi.CreateAdminResult
import com.usesecuro.feature.onboarding.repositoryapi.OnboardingRepository
import com.usesecuro.feature.onboarding.repositoryapi.ServerCheckResult
import com.usesecuro.feature.onboarding.repositoryapi.ServerDetails
import com.usesecuro.feature.onboarding.repositoryapi.ServerFeatures
import com.usesecuro.feature.onboarding.repositoryapi.ServerUrl
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow

/** Test double for [OnboardingRepository]. Set the `next*` results before exercising the code. */
class FakeOnboardingRepository : OnboardingRepository {

    val serverConfigFlow = MutableStateFlow<ServerConfig?>(null)
    override val serverConfig: Flow<ServerConfig?> = serverConfigFlow

    val clientCertificateFlow = MutableStateFlow<ClientCertificate?>(null)
    override val clientCertificate: Flow<ClientCertificate?> = clientCertificateFlow

    var nextServerCheckResult: ServerCheckResult = ServerCheckResult.Compatible(ExistingServer)
    var nextCreateAdminResult: CreateAdminResult = CreateAdminResult.Success

    /** When set, the server check waits for it, so a test can look at the "connecting" state. */
    var serverCheckGate: CompletableDeferred<Unit>? = null
    var nextImportResult: ClientCertificateResult = ClientCertificateResult.Success(ImportedCertificate)

    /** Headers received by [checkServer], oldest call first. */
    val checkedHeaders = mutableListOf<List<CustomHeader>>()

    /** How often [continueOffline] was called. */
    var continuedOffline = 0

    /** Requests received by [createAdmin], oldest first. */
    val createdAdmins = mutableListOf<AdminAccountRequest>()

    /** Passwords received by [importClientCertificate], as they were when the call returned. */
    val importPasswords = mutableListOf<String>()

    override suspend fun checkServer(url: ServerUrl, headers: List<CustomHeader>): ServerCheckResult {
        checkedHeaders += headers
        serverCheckGate?.await()
        return nextServerCheckResult
    }

    override suspend fun createAdmin(
        url: ServerUrl,
        request: AdminAccountRequest,
        headers: List<CustomHeader>,
    ): CreateAdminResult {
        createdAdmins += request
        return nextCreateAdminResult
    }

    override suspend fun completeOnboarding(url: ServerUrl, headers: List<CustomHeader>) {
        serverConfigFlow.value = ServerConfig(url.value, headers)
    }

    override fun continueOffline() {
        continuedOffline++
    }

    override suspend fun useSystemClientCertificate(alias: String): ClientCertificateResult {
        val certificate = ClientCertificate("CN=$alias", ClientCertificate.Source.SYSTEM)
        clientCertificateFlow.value = certificate
        return ClientCertificateResult.Success(certificate)
    }

    override suspend fun importClientCertificate(file: ByteArray, password: CharArray): ClientCertificateResult {
        importPasswords += String(password)
        (nextImportResult as? ClientCertificateResult.Success)?.let { clientCertificateFlow.value = it.certificate }
        return nextImportResult
    }

    override suspend fun removeClientCertificate() {
        clientCertificateFlow.value = null
    }

    companion object {
        val ImportedCertificate = ClientCertificate("CN=alex-phone", ClientCertificate.Source.IMPORTED)

        val ExistingServer = ServerDetails(
            hasUsers = true,
            features = ServerFeatures(agents = false, isBRDirectTreasure = false),
        )

        val FreshServer = ExistingServer.copy(hasUsers = false)
    }
}
