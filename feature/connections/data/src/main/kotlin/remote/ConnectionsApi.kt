package com.usesecuro.feature.connections.data.remote

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.PATCH
import retrofit2.http.POST
import retrofit2.http.Path
import retrofit2.http.Query

/** Securo's bank connections (`connections.py`). */
internal interface ConnectionsApi {
    @GET("api/connections")
    suspend fun connections(): List<ConnectionDto>

    @GET("api/connections/providers")
    suspend fun providers(): ProvidersDto

    @GET("api/connections/{provider}/institutions")
    suspend fun institutions(
        @Path("provider") provider: String,
        @Query("country") country: String?
    ): InstitutionListDto

    @POST("api/connections/oauth/url")
    suspend fun consentUrl(@Body body: ConsentUrlRequestDto): UrlDto

    @POST("api/connections/{id}/oauth/reauth-url")
    suspend fun renewalUrl(@Path("id") id: String): UrlDto

    /** Also how a token provider connects: the token is the `code`. */
    @POST("api/connections/oauth/callback")
    suspend fun callback(@Body body: CallbackRequestDto): ConnectionDto

    @POST("api/connections/{id}/sync")
    suspend fun sync(@Path("id") id: String): SyncResultDto

    /** Changes only the settings sent; a blank `display_name` removes the name. */
    @PATCH("api/connections/{id}/settings")
    suspend fun updateSettings(
        @Path("id") id: String,
        @Body body: ConnectionSettingsUpdateDto
    ): ConnectionDto

    @DELETE("api/connections/{id}")
    // Securo 0.20 keeps the accounts by default; said explicitly so a later default can't delete them.
    suspend fun delete(
        @Path("id") id: String,
        @Query("keep_accounts") keepAccounts: Boolean = true,
    ): Response<Unit>
}

@Serializable
data class ConnectionDto(
    val id: String,
    val provider: String,
    @SerialName("institution_name") val institutionName: String = "",
    @SerialName("display_name") val displayName: String? = null,
    val status: String = "",
    @SerialName("last_sync_at") val lastSyncAt: String? = null,
    val institutions: List<ConnectionInstitutionDto> = emptyList(),
    /** Securo's free-form settings: `payee_source`, `import_pending`, `sync_assets` and the provider's own. */
    val settings: JsonObject? = null,
)

/** Securo's `ConnectionSettingsUpdate`; a setting left `null` isn't sent, so it stays as it is. */
@Serializable
data class ConnectionSettingsUpdateDto(
    @SerialName("display_name") val displayName: String? = null,
    @SerialName("payee_source") val payeeSource: String? = null,
    @SerialName("import_pending") val importPending: Boolean? = null,
    @SerialName("sync_assets") val syncAssets: Boolean? = null,
)

@Serializable
data class ConnectionInstitutionDto(val name: String)

/** The connection as it is after the sync, plus what the sync did. */
@Serializable
data class SyncResultDto(
    val id: String,
    val provider: String,
    @SerialName("institution_name") val institutionName: String = "",
    @SerialName("display_name") val displayName: String? = null,
    val status: String = "",
    @SerialName("last_sync_at") val lastSyncAt: String? = null,
    val institutions: List<ConnectionInstitutionDto> = emptyList(),
    @SerialName("merged_count") val mergedCount: Int = 0,
    @SerialName("sync_outcome") val syncOutcome: String? = null,
) {
    fun connection() =
        ConnectionDto(id, provider, institutionName, displayName, status, lastSyncAt, institutions)
}

@Serializable
data class ProvidersDto(val providers: List<ProviderDto> = emptyList())

@Serializable
data class ProviderDto(
    val name: String,
    @SerialName("display_name") val displayName: String? = null,
    @SerialName("flow_type") val flowType: String? = null,
    val configured: Boolean = false,
    @SerialName("supports_asset_sync") val supportsAssetSync: Boolean = false,
)

@Serializable
data class InstitutionListDto(
    val countries: List<String> = emptyList(),
    val institutions: List<InstitutionDto> = emptyList(),
)

@Serializable
data class InstitutionDto(
    val name: String,
    @SerialName("display_name") val displayName: String? = null,
    val country: String = "",
    @SerialName("max_consent_days") val maxConsentDays: Int? = null,
)

@Serializable
data class ConsentUrlRequestDto(
    val provider: String,
    @SerialName("flow_params") val flowParams: FlowParamsDto
)

/** What Securo's Enable Banking flow reads to start a consent. */
@Serializable
data class FlowParamsDto(
    val country: String,
    @SerialName("institution_name") val institutionName: String,
    @SerialName("valid_until_days") val validUntilDays: Int? = null,
    @SerialName("sync_assets") val syncAssets: Boolean? = null,
)

@Serializable
data class UrlDto(val url: String)

@Serializable
data class CallbackRequestDto(
    val code: String,
    val provider: String,
    @SerialName("sync_assets") val syncAssets: Boolean? = null,
    @SerialName("reconnect_connection_id") val reconnectConnectionId: String? = null,
)

@Serializable
internal data class ErrorDto(val detail: JsonElement? = null)
