package com.usesecuro.feature.auth.data.remote

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement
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

    /** Whether local (email + password) accounts are allowed at all. */
    @GET("api/auth/oidc/config")
    suspend fun authConfig(): AuthConfigDto

    /** Currencies this server accepts (`backend/app/api/currencies.py`, public). */
    @GET("api/currencies")
    suspend fun currencies(): List<CurrencyDto>

    /** fastapi-users register route; answers with the created user, which the app does not need. */
    @POST("api/auth/register")
    suspend fun register(@Body body: RegisterDto): JsonElement
}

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
)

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
