package com.usesecuro.feature.groups.data.remote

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
import retrofit2.http.Query
import java.math.BigDecimal

/** `backend/app/api/groups.py`. */
internal interface GroupsApi {
    @GET("api/groups")
    suspend fun list(@Query("include_archived") includeArchived: Boolean = true): List<GroupDto>

    @GET("api/groups/{id}")
    suspend fun get(@Path("id") id: String): GroupDto

    @POST("api/groups")
    suspend fun create(@Body body: JsonObject): GroupDto

    @PATCH("api/groups/{id}")
    suspend fun update(@Path("id") id: String, @Body body: JsonObject): GroupDto

    @DELETE("api/groups/{id}")
    suspend fun delete(@Path("id") id: String): Response<Unit>

    @POST("api/groups/{id}/members")
    suspend fun addMember(@Path("id") id: String, @Body body: JsonObject): MemberDto

    @PATCH("api/groups/{id}/members/{member}")
    suspend fun updateMember(@Path("id") id: String, @Path("member") member: String, @Body body: JsonObject): MemberDto

    @DELETE("api/groups/{id}/members/{member}")
    suspend fun removeMember(@Path("id") id: String, @Path("member") member: String): Response<Unit>

    @GET("api/groups/{id}/balances")
    suspend fun balances(@Path("id") id: String): BalancesDto

    @GET("api/groups/{id}/transactions")
    suspend fun transactions(@Path("id") id: String, @Query("limit") limit: Int): List<GroupTransactionDto>

    @GET("api/groups/{id}/settlements")
    suspend fun settlements(@Path("id") id: String): List<SettlementDto>

    @POST("api/groups/{id}/settlements")
    suspend fun settle(@Path("id") id: String, @Body body: JsonObject): SettlementDto

    @DELETE("api/groups/{id}/settlements/{settlement}")
    suspend fun deleteSettlement(@Path("id") id: String, @Path("settlement") settlement: String): Response<Unit>
}

@Serializable
data class MemberDto(
    val id: String,
    val name: String,
    val email: String? = null,
    @SerialName("is_self") val isSelf: Boolean = false,
    @SerialName("linked_user_id") val linkedUserId: String? = null,
)

@Serializable
data class GroupDto(
    val id: String,
    val name: String,
    val kind: String = "social",
    @SerialName("default_currency") val defaultCurrency: String = "USD",
    val color: String = "#6B7280",
    val notes: String? = null,
    @SerialName("is_archived") val isArchived: Boolean = false,
    @SerialName("is_owner") val isOwner: Boolean = true,
    val members: List<MemberDto> = emptyList(),
)

@Serializable
data class BalanceLineDto(
    @SerialName("member_id") val memberId: String,
    val currency: String,
    @Serializable(with = BigDecimalSerializer::class) val amount: BigDecimal,
    @SerialName("amount_in_default_currency") @Serializable(with = BigDecimalSerializer::class) val amountInDefault: BigDecimal,
)

@Serializable
data class BalancesDto(
    @SerialName("self_member_id") val selfMemberId: String? = null,
    @SerialName("default_currency") val defaultCurrency: String = "USD",
    val lines: List<BalanceLineDto> = emptyList(),
)

@Serializable
data class SplitDto(@SerialName("group_member_id") val memberId: String)

@Serializable
data class GroupTransactionDto(
    val id: String,
    val date: String,
    val description: String = "",
    @Serializable(with = BigDecimalSerializer::class) val amount: BigDecimal,
    val currency: String = "USD",
    val type: String = "debit",
    @SerialName("category_id") val categoryId: String? = null,
    val splits: List<SplitDto> = emptyList(),
)

@Serializable
data class SettlementDto(
    val id: String,
    @SerialName("from_member_id") val fromMemberId: String,
    @SerialName("to_member_id") val toMemberId: String,
    @Serializable(with = BigDecimalSerializer::class) val amount: BigDecimal,
    val currency: String,
    val date: String,
    val notes: String? = null,
    @SerialName("transaction_id") val transactionId: String? = null,
)

@Serializable
internal data class ErrorDto(val detail: JsonElement? = null)
