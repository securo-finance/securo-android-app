package com.usesecuro.feature.onboarding.data.remote

import com.usesecuro.core.network.sanitizedServerText
import com.usesecuro.core.common.network.Dispatcher
import com.usesecuro.core.common.network.SecuroDispatchers.IO
import com.usesecuro.core.model.CustomHeader
import com.usesecuro.core.model.ServerConfig
import com.usesecuro.core.network.NetworkFailure
import com.usesecuro.core.network.ProxyBlockedException
import com.usesecuro.core.network.SecuroHttpClientFactory
import com.usesecuro.core.network.toNetworkFailure
import com.usesecuro.feature.onboarding.repositoryapi.AdminAccountRequest
import com.usesecuro.feature.onboarding.repositoryapi.ConnectionError
import com.usesecuro.feature.onboarding.repositoryapi.CreateAdminResult
import com.usesecuro.feature.onboarding.repositoryapi.ServerCheckResult
import com.usesecuro.feature.onboarding.repositoryapi.ServerDetails
import com.usesecuro.feature.onboarding.repositoryapi.ServerFeatures
import com.usesecuro.feature.onboarding.repositoryapi.ServerUrl
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import retrofit2.HttpException
import java.io.IOException
import javax.inject.Inject

const val HEALTHY_STATUS = "healthy"

/**
 * Talks to a candidate server during onboarding, over the app's shared TLS configuration
 * (platform trust, optional client certificate). An untrusted certificate ends the handshake, so
 * nothing is sent to that server.
 */
class OnboardingRemoteDataSource @Inject internal constructor(
    private val clientFactory: SecuroHttpClientFactory,
    private val json: Json,
    @Dispatcher(IO) private val ioDispatcher: CoroutineDispatcher,
) {
    suspend fun checkServer(url: ServerUrl, headers: List<CustomHeader>): ServerCheckResult = withContext(ioDispatcher) {
        val api = api(url, headers)
        try {
            if (api.health().status != HEALTHY_STATUS) return@withContext ServerCheckResult.NotSecuro
            val info = api.info()
            val setup = api.setupStatus()
            ServerCheckResult.Compatible(
                ServerDetails(
                    hasUsers = setup.hasUsers,
                    features = ServerFeatures(
                        agents = info.features.agents,
                        isBRDirectTreasure = info.features.isBRDirectTreasure,
                    ),
                ),
            )
        } catch (_: SerializationException) {
            ServerCheckResult.NotSecuro
        } catch (exception: HttpException) {
            when {
                exception.isClientCertificateRequest() ->
                    ServerCheckResult.Failure(ConnectionError.CLIENT_CERTIFICATE_REQUIRED)
                exception.code() == StatusCodes.NOT_FOUND.code -> ServerCheckResult.NotSecuro
                else -> ServerCheckResult.Failure(ConnectionError.SERVER_ERROR)
            }
        } catch (exception: ProxyBlockedException) {
            // Any website answers with a page: more likely a wrong address than a proxy.
            if (exception.mayBeAnotherSite) ServerCheckResult.NotSecuro else ServerCheckResult.Failure(ConnectionError.PROXY_BLOCKED)
        } catch (exception: IOException) {
            ServerCheckResult.Failure(exception.toConnectionError())
        }
    }

    suspend fun createAdmin(url: ServerUrl, request: AdminAccountRequest, headers: List<CustomHeader>): CreateAdminResult =
        withContext(ioDispatcher) {
            try {
                // The returned token is discarded: tokens are only ever stored by the auth
                // feature's vault, so the user signs in once the account exists.
                api(url, headers).createAdmin(
                    CreateAdminDto(
                        email = request.email,
                        password = request.password,
                        currency = request.currency,
                        name = request.name,
                        language = request.language,
                    ),
                )
                CreateAdminResult.Success
            } catch (exception: HttpException) {
                val detail = exception.errorDetail()
                when {
                    exception.code() == StatusCodes.FORBIDDEN.code && detail == "LOCAL_AUTH_DISABLED" -> CreateAdminResult.LocalAuthDisabled
                    exception.code() == StatusCodes.FORBIDDEN.code -> CreateAdminResult.AlreadyCompleted
                    exception.code() in StatusCodes.BAD_REQUEST.code..StatusCodes.BAD_REQUEST_END_RANGE.code -> CreateAdminResult.Rejected(detail)
                    else -> CreateAdminResult.Failure(ConnectionError.SERVER_ERROR)
                }
            } catch (exception: IOException) {
                CreateAdminResult.Failure(exception.toConnectionError())
            }
        }

    private fun api(url: ServerUrl, headers: List<CustomHeader>): SecuroPublicApi =
        clientFactory.retrofit(ServerConfig(url.value, headers), trial = true).create(SecuroPublicApi::class.java)

    /**
     * nginx answers a missing client certificate with `400 No required SSL certificate was sent`
     * after the handshake instead of failing it.
     */
    private fun HttpException.isClientCertificateRequest(): Boolean =
        code() == StatusCodes.BAD_REQUEST.code
                && response()?.errorBody()?.string()?.contains("SSL certificate", ignoreCase = true) == true

    /** FastAPI puts a message string in `detail`; validation errors (422) use a list instead. */
    private fun HttpException.errorDetail(): String? = try {
        response()?.errorBody()?.string()
            ?.let { json.decodeFromString(ErrorDto.serializer(), it).detail.sanitizedServerText() }
            ?.let { (it as? JsonPrimitive)?.contentOrNull }
    } catch (_: SerializationException) {
        null
    } catch (_: IOException) {
        null
    }
}

internal fun IOException.toConnectionError(): ConnectionError = when (toNetworkFailure()) {
    NetworkFailure.UNKNOWN_HOST -> ConnectionError.UNKNOWN_HOST
    // An answer too large to be Securo's is no server the app can use.
    NetworkFailure.UNREACHABLE, NetworkFailure.TOO_LARGE -> ConnectionError.UNREACHABLE
    NetworkFailure.TIMEOUT -> ConnectionError.TIMEOUT
    NetworkFailure.UNTRUSTED_CERTIFICATE -> ConnectionError.UNTRUSTED_CERTIFICATE
    NetworkFailure.HOSTNAME_MISMATCH -> ConnectionError.HOSTNAME_MISMATCH
    NetworkFailure.TLS_HANDSHAKE -> ConnectionError.TLS_HANDSHAKE
    NetworkFailure.PROXY_BLOCKED -> ConnectionError.PROXY_BLOCKED
}

enum class StatusCodes(val code: Int) {
    BAD_REQUEST(400),
    NOT_FOUND(404),
    FORBIDDEN(403),
    BAD_REQUEST_END_RANGE(499)
}
