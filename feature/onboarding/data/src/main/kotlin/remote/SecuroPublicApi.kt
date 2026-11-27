package com.usesecuro.feature.onboarding.data.remote

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.POST

/** Unauthenticated Securo endpoints used before sign-in. Paths are relative to the server URL. */
internal interface SecuroPublicApi {
    @GET("api/health")
    suspend fun health(): HealthDto

    @GET("api/info")
    suspend fun info(): InfoDto

    @GET("api/setup/status")
    suspend fun setupStatus(): SetupStatusDto

    @POST("api/setup/create-admin")
    suspend fun createAdmin(@Body body: CreateAdminDto): TokenDto
}

@Serializable
internal data class HealthDto(
    val status: String,
)

@Serializable
internal data class InfoDto(
    val features: FeaturesDto = FeaturesDto(),
) {
    @Serializable
    data class FeaturesDto(
        val agents: Boolean = false,
        @SerialName("tesouro_direto") val isBRDirectTreasure: Boolean = false,
    )
}

@Serializable
internal data class SetupStatusDto(
    @SerialName("has_users") val hasUsers: Boolean,
)

@Serializable
internal data class CreateAdminDto(
    val email: String,
    val password: String,
    val currency: String,
    val name: String,
    val language: String,
)

@Serializable
internal data class TokenDto(
    @SerialName("access_token") val accessToken: String,
    @SerialName("token_type") val tokenType: String,
)

/** FastAPI error body: `{"detail": "..."}` (a string for most errors, a list for 422). */
@Serializable
internal data class ErrorDto(
    val detail: JsonElement? = null,
)
