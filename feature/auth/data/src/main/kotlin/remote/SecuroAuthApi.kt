package com.usesecuro.feature.auth.data.remote

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import retrofit2.http.Body
import retrofit2.http.Field
import retrofit2.http.FormUrlEncoded
import retrofit2.http.GET
import retrofit2.http.POST

/** Securo's sign-in endpoints (`backend/app/api/custom_auth.py` and `two_factor.py`). */
internal interface SecuroAuthApi {
    /** OAuth2 password form: the email goes in `username`. */
    @FormUrlEncoded
    @POST("api/auth/login")
    suspend fun login(
        @Field("username") email: String,
        @Field("password") password: String,
    ): LoginResponseDto

    @POST("api/auth/2fa/verify")
    suspend fun verifyTwoFactor(@Body body: TwoFactorVerifyDto): LoginResponseDto

    /** Whether self-registration is on (`backend/app/api/admin.py`, public). */
    @GET("api/admin/registration-status")
    suspend fun registrationStatus(): RegistrationStatusDto

    /** The ways in the server offers (`backend/app/api/oidc_auth.py`, public). */
    @GET("api/auth/oidc/config")
    suspend fun authConfig(): AuthConfigDto

    /** Trades a single sign-on's one-time code for the session. Any attempt spends the code. */
    @POST("api/auth/oidc/app-token")
    suspend fun redeemSingleSignOn(@Body body: SingleSignOnCodeDto): LoginResponseDto

    /** Currencies this server accepts (`backend/app/api/currencies.py`, public). */
    @GET("api/currencies")
    suspend fun currencies(): List<CurrencyDto>

    /** fastapi-users register route; answers with the created user, which the app does not need. */
    @POST("api/auth/register")
    suspend fun register(@Body body: RegisterDto): JsonElement

    /** The server's optional features (`backend/app/api/info.py`, public); only its keys are read. */
    @GET("api/info")
    suspend fun info(): InfoDto

    /** Emails a recovery link (Securo 0.23, `backend/app/api/password_reset.py`); answers 202, empty. */
    @POST("api/auth/forgot-password")
    suspend fun forgotPassword(@Body body: ForgotPasswordDto)
}

@Serializable
internal data class InfoDto(
    val features: JsonObject = JsonObject(emptyMap()),
)

@Serializable
internal data class ForgotPasswordDto(
    val email: String,
)

/** Either a token, or a second-factor challenge. */
@Serializable
internal data class LoginResponseDto(
    @SerialName("access_token") val accessToken: String? = null,
    @SerialName("requires_2fa") val requiresTwoFactor: Boolean = false,
    @SerialName("temp_token") val tempToken: String? = null,
    @SerialName("available_methods") val availableMethods: List<String> = emptyList(),
)

@Serializable
internal data class TwoFactorVerifyDto(
    @SerialName("temp_token") val tempToken: String,
    val code: String,
)

@Serializable
internal data class CurrencyDto(
    val code: String,
    val symbol: String = code,
    val name: String = code,
    val flag: String = "",
)

@Serializable
internal data class RegistrationStatusDto(
    val enabled: Boolean,
)

@Serializable
internal data class AuthConfigDto(
    @SerialName("local_auth_enabled") val localAuthEnabled: Boolean = true,
    val enabled: Boolean = false,
    @SerialName("provider_name") val providerName: String = "",
    /** Where an app may ask the browser to return; missing on servers that only do this on the web. */
    @SerialName("app_redirect_uris") val appRedirectUris: List<String> = emptyList(),
)

@Serializable
internal data class SingleSignOnCodeDto(
    val code: String,
    @SerialName("code_verifier") val codeVerifier: String,
) {
    override fun toString(): String = "SingleSignOnCodeDto(██)"
}

@Serializable
internal data class RegisterDto(
    val email: String,
    val password: String,
    val preferences: Preferences,
) {
    /** Same keys the web register page sends. */
    @Serializable
    data class Preferences(
        @SerialName("currency_display") val currencyDisplay: String,
        val language: String,
    )
}

/**
 * FastAPI error body. `detail` is a string for most errors, an object `{code, reason}` for
 * fastapi-users password errors, and a list for validation (422) errors.
 */
@Serializable
internal data class ErrorDto(
    val detail: JsonElement? = null,
)
