package com.usesecuro.feature.rules.data.remote

import com.usesecuro.core.network.serialization.BigDecimalSerializer
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject
import okhttp3.ResponseBody
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.PATCH
import retrofit2.http.POST
import retrofit2.http.PUT
import retrofit2.http.Path
import retrofit2.http.Query
import java.math.BigDecimal

/** `backend/app/api/reconciliation.py`. */
internal interface MatchingApi {
    @GET("api/reconciliation/rules")
    suspend fun sets(): List<MatchingSetDto>

    @POST("api/reconciliation/rules")
    suspend fun create(@Body body: JsonObject): MatchRuleDto

    @PATCH("api/reconciliation/rules/{node}/{id}")
    suspend fun update(@Path("node") node: String, @Path("id") id: String, @Body body: JsonObject): MatchRuleDto

    @PUT("api/reconciliation/rules/{node}/order")
    suspend fun reorder(@Path("node") node: String, @Body body: JsonObject): List<MatchRuleDto>

    @DELETE("api/reconciliation/rules/{node}/{id}")
    suspend fun delete(@Path("node") node: String, @Path("id") id: String): Response<Unit>

    @POST("api/reconciliation/rules/{node}/{id}/reset")
    suspend fun reset(@Path("node") node: String, @Path("id") id: String): Response<Unit>

    @GET("api/reconciliation/rules/export")
    suspend fun export(@Query("node") node: String): ResponseBody

    @POST("api/reconciliation/rules/import")
    suspend fun import(@Query("node") node: String, @Body body: JsonObject): MatchImportDto

    @GET("api/reconciliation/suggestions")
    suspend fun suggestions(): List<SuggestionDto>

    @POST("api/reconciliation/suggestions/{id}/accept")
    suspend fun accept(@Path("id") id: String): SuggestionDto

    @POST("api/reconciliation/suggestions/{id}/decline")
    suspend fun decline(@Path("id") id: String): SuggestionDto

    @GET("api/reconciliation/history")
    suspend fun history(@Query("limit") limit: Int): List<MatchEventDto>
}

@Serializable
data class MatchRuleDto(
    val id: String,
    val node: String,
    val name: String? = null,
    val origin: String = "default",
    val customised: Boolean = false,
    val enabled: Boolean = true,
    val outcome: String = "suggest",
    val trigger: String = "money_arrives",
    @SerialName("when") val conditions: JsonObject = JsonObject(emptyMap()),
    val position: Int = 0,
)

@Serializable
data class DiscardedDto(val id: String, val node: String = "")

@Serializable
data class MatchingSetDto(
    val node: String,
    val active: Boolean = true,
    val rules: List<MatchRuleDto> = emptyList(),
    val discarded: List<DiscardedDto> = emptyList(),
)

@Serializable
data class MatchImportDto(val imported: Int = 0, val skipped: Int = 0)

@Serializable
data class SuggestionTransactionDto(
    val id: String,
    val description: String? = null,
    @Serializable(with = BigDecimalSerializer::class) val amount: BigDecimal,
    val currency: String? = null,
    val date: String,
    val type: String = "debit",
    @SerialName("account_id") val accountId: String? = null,
)

@Serializable
data class SuggestionCoverDto(
    @SerialName("expectation_kind") val kind: String,
    @SerialName("expectation_id") val id: String,
    val label: String? = null,
    @Serializable(with = BigDecimalSerializer::class) val amount: BigDecimal,
)

@Serializable
data class SuggestionDto(
    val id: String,
    val node: String = "",
    @SerialName("strategy_id") val strategyId: String = "",
    @SerialName("expectation_kind") val kind: String = "transaction",
    @SerialName("expectation_label") val label: String? = null,
    @Serializable(with = BigDecimalSerializer::class) val amount: BigDecimal,
    val scores: JsonObject = JsonObject(emptyMap()),
    val status: String = "pending",
    val transaction: SuggestionTransactionDto? = null,
    val covers: List<SuggestionCoverDto> = emptyList(),
)

@Serializable
data class MatchEventDto(
    val id: String,
    val at: String,
    val action: String,
    @SerialName("expectation_kind") val kind: String = "transaction",
    @SerialName("expectation_label") val label: String? = null,
    @Serializable(with = BigDecimalSerializer::class) val amount: BigDecimal,
    val currency: String? = null,
    @SerialName("user_id") val userId: String? = null,
    @SerialName("transaction_description") val transactionDescription: String? = null,
)
