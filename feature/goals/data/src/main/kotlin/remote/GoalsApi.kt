package com.usesecuro.feature.goals.data.remote

import com.usesecuro.core.network.serialization.BigDecimalSerializer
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
import java.math.BigDecimal

/** `backend/app/api/goals.py`. */
internal interface GoalsApi {
    /** Every goal (no status filter); ordered by position, then creation. */
    @GET("api/goals")
    suspend fun list(): List<GoalDto>

    @POST("api/goals")
    suspend fun create(@Body body: GoalCreateDto): GoalDto

    /** Partial; an explicit `null` clears `target_date` or a link. */
    @PATCH("api/goals/{id}")
    suspend fun update(@Path("id") id: String, @Body body: JsonObject): GoalDto

    @DELETE("api/goals/{id}")
    suspend fun delete(@Path("id") id: String): Response<Unit>
}

@Serializable
data class GoalDto(
    val id: String,
    val name: String,
    @SerialName("target_amount") @Serializable(with = BigDecimalSerializer::class) val targetAmount: BigDecimal,
    @SerialName("current_amount") @Serializable(with = BigDecimalSerializer::class) val currentAmount: BigDecimal,
    val currency: String = "USD",
    @SerialName("target_date") val targetDate: String? = null,
    @SerialName("tracking_type") val trackingType: String = "manual",
    @SerialName("account_id") val accountId: String? = null,
    @SerialName("asset_id") val assetId: String? = null,
    @SerialName("asset_group_id") val assetGroupId: String? = null,
    val status: String = "active",
    val icon: String? = null,
    val color: String? = null,
    val position: Int = 0,
    @SerialName("created_at") val createdAt: String = "",
    @SerialName("monthly_contribution") @Serializable(with = BigDecimalSerializer::class)
    val monthlyContribution: BigDecimal? = null,
    @SerialName("on_track") val onTrack: String? = null,
    @SerialName("account_name") val accountName: String? = null,
    @SerialName("asset_name") val assetName: String? = null,
    @SerialName("asset_group_name") val assetGroupName: String? = null,
)

@Serializable
data class GoalCreateDto(
    val name: String,
    @SerialName("target_amount") @Serializable(with = BigDecimalSerializer::class) val targetAmount: BigDecimal,
    @SerialName("current_amount") @Serializable(with = BigDecimalSerializer::class) val currentAmount: BigDecimal,
    val currency: String,
    @SerialName("target_date") val targetDate: String? = null,
    @SerialName("tracking_type") val trackingType: String,
    @SerialName("account_id") val accountId: String? = null,
    @SerialName("asset_id") val assetId: String? = null,
    @SerialName("asset_group_id") val assetGroupId: String? = null,
    val icon: String? = null,
    val color: String? = null,
)

@Serializable
internal data class ErrorDto(val detail: JsonElement? = null)
