package com.usesecuro.feature.auth.data.remote

import com.usesecuro.core.network.asServerMessage
import com.usesecuro.core.network.sanitizedServerText
import com.usesecuro.core.common.network.Dispatcher
import com.usesecuro.core.common.network.SecuroDispatchers.IO
import com.usesecuro.core.datastore.ServerConfigDataSource
import com.usesecuro.core.model.SupportedCurrency
import com.usesecuro.core.network.HttpStatus
import com.usesecuro.core.network.NetworkFailure
import com.usesecuro.core.network.RETRY_AFTER_HEADER
import com.usesecuro.core.network.SecuroHttpClientFactory
import com.usesecuro.core.network.isServerBusy
import com.usesecuro.core.network.toNetworkFailure
import com.usesecuro.feature.auth.repositoryapi.AuthError
import com.usesecuro.feature.auth.repositoryapi.PasswordRecoveryResult
import com.usesecuro.feature.auth.repositoryapi.RegistrationAvailability
import com.usesecuro.feature.auth.repositoryapi.RegistrationRequest
import com.usesecuro.feature.auth.repositoryapi.RegistrationResult
import com.usesecuro.feature.auth.repositoryapi.SignInOptions
import com.usesecuro.feature.auth.repositoryapi.SignInResult
import com.usesecuro.feature.auth.repositoryapi.TwoFactorChallenge
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import okhttp3.HttpUrl.Companion.toHttpUrl
import retrofit2.HttpException
import java.io.IOException
import javax.inject.Inject

/** This app's address, where the browser returns after a single sign-on (`SingleSignOnReturnActivity`). */
internal const val SINGLE_SIGN_ON_RETURN = "com.usesecuro.securoapp://oidc"

/** Outcome of a sign-in call. Only [Token] carries a secret, and it goes straight to the vault. */
sealed interface RemoteSignIn {
    class Token(val value: String) : RemoteSignIn {
        override fun toString(): String = "Token(██)"
    }

    data class Challenge(val challenge: TwoFactorChallenge) : RemoteSignIn

    data class Rejected(val result: SignInResult) : RemoteSignIn
}

class AuthRemoteDataSource @Inject constructor(
    private val serverConfigDataSource: ServerConfigDataSource,
    private val clientFactory: SecuroHttpClientFactory,
    private val json: Json,
    @Dispatcher(IO) private val ioDispatcher: CoroutineDispatcher,
) {
    suspend fun signIn(email: String, password: String): RemoteSignIn =
        call { api -> api.login(email = email, password = password).toRemoteSignIn() }

    suspend fun verifyTwoFactor(challenge: TwoFactorChallenge, code: String): RemoteSignIn =
        call { api -> api.verifyTwoFactor(TwoFactorVerifyDto(challenge.token, code)).toRemoteSignIn() }

    /** `null` when the server can't be asked. */
    suspend fun signInOptions(): SignInOptions? = withContext(ioDispatcher) {
        val config = serverConfigDataSource.serverConfig.first() ?: return@withContext null
        try {
            clientFactory.retrofit(config).create(SecuroAuthApi::class.java).authConfig().toSignInOptions()
        } catch (exception: HttpException) {
            // Older servers without this route only have passwords.
            SignInOptions().takeIf { exception.code() == HttpStatus.NOT_FOUND }
        } catch (_: SerializationException) {
            null
        } catch (_: IOException) {
            null
        }
    }

    /** The page on [serverUrl] that sends the browser to the provider, and later back to the app. */
    fun singleSignOnUrl(serverUrl: String, codeChallenge: String): String = serverUrl.toHttpUrl().newBuilder()
        .addPathSegments("api/auth/oidc/login")
        .addQueryParameter("app_redirect_uri", SINGLE_SIGN_ON_RETURN)
        .addQueryParameter("app_code_challenge", codeChallenge)
        .build()
        .toString()

    suspend fun redeemSingleSignOn(code: String, codeVerifier: String): RemoteSignIn = call { api ->
        try {
            api.redeemSingleSignOn(SingleSignOnCodeDto(code, codeVerifier)).toRemoteSignIn()
        } catch (exception: HttpException) {
            // An expired or spent code; the other answers mean the same as in a password sign-in.
            if (exception.code() != StatusCodes.BAD_REQUEST.code && exception.code() != StatusCodes.INVALID_ENTITY.code) throw exception
            RemoteSignIn.Rejected(SignInResult.SingleSignOnFailed)
        }
    }

    /** Mirrors the web login page: offered only when registration and local accounts are both on. */
    suspend fun registrationAvailability(): RegistrationAvailability = withContext(ioDispatcher) {
        val config = serverConfigDataSource.serverConfig.first() ?: return@withContext RegistrationAvailability.UNKNOWN
        val api = clientFactory.retrofit(config).create(SecuroAuthApi::class.java)
        try {
            val enabled = api.registrationStatus().enabled
            // Older servers without the OIDC config route allow local accounts.
            val localAuth = try {
                api.authConfig().localAuthEnabled
            } catch (_: HttpException) {
                true
            }
            if (enabled && localAuth) RegistrationAvailability.AVAILABLE else RegistrationAvailability.DISABLED
        } catch (_: HttpException) {
            RegistrationAvailability.UNKNOWN
        } catch (_: SerializationException) {
            RegistrationAvailability.UNKNOWN
        } catch (_: IOException) {
            RegistrationAvailability.UNKNOWN
        }
    }

    /** The server's list, or `null` when it cannot be loaded. */
    suspend fun supportedCurrencies(): List<SupportedCurrency>? = withContext(ioDispatcher) {
        val config = serverConfigDataSource.serverConfig.first() ?: return@withContext null
        try {
            clientFactory.retrofit(config).create(SecuroAuthApi::class.java).currencies()
                .map { SupportedCurrency(code = it.code, symbol = it.symbol, name = it.name, flag = it.flag) }
                .takeIf { it.isNotEmpty() }
        } catch (_: HttpException) {
            null
        } catch (_: SerializationException) {
            null
        } catch (_: IOException) {
            null
        }
    }

    suspend fun register(request: RegistrationRequest): RegistrationResult = withContext(ioDispatcher) {
        val config = serverConfigDataSource.serverConfig.first()
            ?: return@withContext RegistrationResult.Failure(AuthError.NO_SERVER)
        val api = clientFactory.retrofit(config).create(SecuroAuthApi::class.java)
        try {
            api.register(
                RegisterDto(
                    email = request.email,
                    password = request.password,
                    preferences = RegisterDto.Preferences(currencyDisplay = request.currency, language = request.language),
                ),
            )
            RegistrationResult.Success
        } catch (exception: HttpException) {
            exception.toRegistrationResult()
        } catch (_: SerializationException) {
            RegistrationResult.Failure(AuthError.SERVER_ERROR)
        } catch (exception: IOException) {
            RegistrationResult.Failure(exception.toAuthError())
        }
    }

    /**
     * "Forgot password?" needs Securo 0.23: older servers accept the request but never send the
     * email. Securo publishes no version, so this looks for `performance_benchmarks` among the
     * features `/api/info` lists, a key 0.23 added; and, as for registration, for password sign-in.
     */
    suspend fun passwordRecoveryAvailable(): Boolean = withContext(ioDispatcher) {
        val config = serverConfigDataSource.serverConfig.first() ?: return@withContext false
        val api = clientFactory.retrofit(config).create(SecuroAuthApi::class.java)
        try {
            val recentServer = PASSWORD_RECOVERY_MARKER in api.info().features
            // Older servers without the OIDC config route allow local accounts.
            val localAuth = try {
                api.authConfig().localAuthEnabled
            } catch (_: HttpException) {
                true
            }
            recentServer && localAuth
        } catch (_: HttpException) {
            false
        } catch (_: SerializationException) {
            false
        } catch (_: IOException) {
            false
        }
    }

    suspend fun requestPasswordReset(email: String): PasswordRecoveryResult = withContext(ioDispatcher) {
        val config = serverConfigDataSource.serverConfig.first()
            ?: return@withContext PasswordRecoveryResult.Failure(AuthError.NO_SERVER)
        val api = clientFactory.retrofit(config).create(SecuroAuthApi::class.java)
        try {
            api.forgotPassword(ForgotPasswordDto(email))
            PasswordRecoveryResult.Sent
        } catch (exception: HttpException) {
            exception.toPasswordRecoveryResult()
        } catch (_: SerializationException) {
            PasswordRecoveryResult.Failure(AuthError.SERVER_ERROR)
        } catch (exception: IOException) {
            PasswordRecoveryResult.Failure(exception.toAuthError())
        }
    }

    private suspend fun call(block: suspend (SecuroAuthApi) -> RemoteSignIn): RemoteSignIn =
        withContext(ioDispatcher) {
            val config = serverConfigDataSource.serverConfig.first()
                ?: return@withContext RemoteSignIn.Rejected(SignInResult.Failure(AuthError.NO_SERVER))
            // Sign-in endpoints are public: no bearer token is attached.
            val api = clientFactory.retrofit(config).create(SecuroAuthApi::class.java)
            try {
                block(api)
            } catch (exception: HttpException) {
                RemoteSignIn.Rejected(exception.toSignInResult())
            } catch (_: SerializationException) {
                RemoteSignIn.Rejected(SignInResult.Failure(AuthError.SERVER_ERROR))
            } catch (exception: IOException) {
                RemoteSignIn.Rejected(SignInResult.Failure(exception.toAuthError()))
            }
        }

    private fun AuthConfigDto.toSignInOptions() = SignInOptions(
        password = localAuthEnabled,
        singleSignOnProvider = providerName.asServerMessage().ifBlank { UNNAMED_PROVIDER }
            .takeIf { enabled && SINGLE_SIGN_ON_RETURN in appRedirectUris },
    )

    private fun LoginResponseDto.toRemoteSignIn(): RemoteSignIn = when {
        accessToken != null -> RemoteSignIn.Token(accessToken)
        requiresTwoFactor && tempToken != null ->
            if (TOTP in availableMethods) {
                RemoteSignIn.Challenge(TwoFactorChallenge(tempToken))
            } else {
                RemoteSignIn.Rejected(SignInResult.UnsupportedSecondFactor)
            }
        else -> RemoteSignIn.Rejected(SignInResult.Failure(AuthError.SERVER_ERROR))
    }

    /** Maps Securo's error responses (see `custom_auth.py`, `two_factor.py`, `rate_limit.py`). */
    private fun HttpException.toSignInResult(): SignInResult {
        val detail = errorDetail()
        return when (code()) {
            StatusCodes.BAD_REQUEST.code -> when (detail) {
                LOGIN_BAD_CREDS -> SignInResult.InvalidCredentials
                INVALID_2FA -> SignInResult.InvalidCode
                else -> SignInResult.InvalidCredentials
            }
            StatusCodes.UNAUTHORIZED.code -> SignInResult.ChallengeExpired
            StatusCodes.FORBIDDEN.code -> if (detail == LOCAL_AUTH_DISABLED) {
                SignInResult.LocalAuthDisabled
            } else {
                SignInResult.Failure(AuthError.SERVER_ERROR)
            }
            StatusCodes.INVALID_ENTITY.code -> SignInResult.InvalidCredentials
            StatusCodes.TOO_MANY_ATTEMPTS.code -> SignInResult.TooManyAttempts(response()?.headers()?.get("Retry-After")?.toIntOrNull())
            else -> SignInResult.Failure(AuthError.SERVER_ERROR)
        }
    }

    /** Maps fastapi-users register errors (`fastapi_users/router/register.py`) and Securo's guards. */
    private fun HttpException.toRegistrationResult(): RegistrationResult {
        val detail = errorDetailElement()
        val code = (detail as? JsonPrimitive)?.contentOrNull
            ?: ((detail as? JsonObject)?.get("code") as? JsonPrimitive)?.contentOrNull
        return when (code()) {
            StatusCodes.BAD_REQUEST.code -> when (code) {
                REGISTER_USER_EXIST -> RegistrationResult.EmailAlreadyRegistered
                REGISTER_INVALID_PASS -> RegistrationResult.InvalidPassword(
                    ((detail as? JsonObject)?.get("reason") as? JsonPrimitive)?.contentOrNull,
                )
                else -> RegistrationResult.Failure(AuthError.SERVER_ERROR)
            }
            StatusCodes.FORBIDDEN.code -> RegistrationResult.Disabled
            StatusCodes.INVALID_ENTITY.code -> RegistrationResult.InvalidEmail
            StatusCodes.TOO_MANY_ATTEMPTS.code -> RegistrationResult.TooManyAttempts
            else -> RegistrationResult.Failure(AuthError.SERVER_ERROR)
        }
    }

    /** Maps `backend/app/api/password_reset.py`, its rate limit, and the single-sign-on-only guard. */
    private fun HttpException.toPasswordRecoveryResult(): PasswordRecoveryResult = when (code()) {
        StatusCodes.INVALID_ENTITY.code -> PasswordRecoveryResult.InvalidEmail
        StatusCodes.FORBIDDEN.code -> if (errorDetail() == LOCAL_AUTH_DISABLED) {
            PasswordRecoveryResult.LocalAuthDisabled
        } else {
            PasswordRecoveryResult.Failure(AuthError.SERVER_ERROR)
        }
        StatusCodes.TOO_MANY_ATTEMPTS.code ->
            PasswordRecoveryResult.TooManyAttempts(response()?.headers()?.get(RETRY_AFTER_HEADER)?.toIntOrNull())
        // A busy server says so with Retry-After (and other words): only this answer means email is off.
        HttpStatus.SERVICE_UNAVAILABLE -> if (!isServerBusy() && errorDetail() == RECOVERY_NOT_ENABLED) {
            PasswordRecoveryResult.NotEnabled
        } else {
            PasswordRecoveryResult.Failure(AuthError.SERVER_ERROR)
        }
        else -> PasswordRecoveryResult.Failure(AuthError.SERVER_ERROR)
    }

    private fun HttpException.errorDetail(): String? = (errorDetailElement() as? JsonPrimitive)?.contentOrNull

    private fun HttpException.errorDetailElement(): JsonElement? = try {
        response()?.errorBody()?.string()?.let { json.decodeFromString(ErrorDto.serializer(), it).detail.sanitizedServerText() }
    } catch (_: SerializationException) {
        null
    } catch (_: IOException) {
        null
    }

    private companion object {
        const val TOTP = "totp"

        /** Securo's own default for `OIDC_PROVIDER_NAME`. */
        const val UNNAMED_PROVIDER = "OIDC"
        const val REGISTER_USER_EXIST = "REGISTER_USER_ALREADY_EXISTS"
        const val REGISTER_INVALID_PASS = "REGISTER_INVALID_PASSWORD"
        const val LOGIN_BAD_CREDS = "LOGIN_BAD_CREDENTIALS"
        const val INVALID_2FA = "Invalid 2FA code"
        const val LOCAL_AUTH_DISABLED = "LOCAL_AUTH_DISABLED"

        /** A feature key `/api/info` lists since Securo 0.23, the first version that emails recovery links. */
        const val PASSWORD_RECOVERY_MARKER = "performance_benchmarks"

        /** Securo 0.23's answer when EMAIL_ENABLED is off. */
        const val RECOVERY_NOT_ENABLED = "Password recovery by email is not enabled on this instance"
    }

    enum class StatusCodes(val code: Int) {
        BAD_REQUEST(400),
        UNAUTHORIZED(401),
        FORBIDDEN(403),
        INVALID_ENTITY(422),
        TOO_MANY_ATTEMPTS(429)
    }
}

internal fun IOException.toAuthError(): AuthError = when (toNetworkFailure()) {
    NetworkFailure.UNTRUSTED_CERTIFICATE, NetworkFailure.HOSTNAME_MISMATCH -> AuthError.UNTRUSTED_CERTIFICATE
    NetworkFailure.TIMEOUT -> AuthError.TIMEOUT
    NetworkFailure.UNKNOWN_HOST, NetworkFailure.UNREACHABLE, NetworkFailure.TLS_HANDSHAKE, NetworkFailure.TOO_LARGE -> AuthError.UNREACHABLE
}
