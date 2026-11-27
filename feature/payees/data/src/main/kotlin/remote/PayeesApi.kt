package com.usesecuro.feature.payees.data.remote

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

/** `backend/app/api/payees.py`, plus the transactions endpoint the payee detail reads. */
internal interface PayeesApi {
    @GET("api/payees")
    suspend fun list(): List<PayeeDto>

    @POST("api/payees")
    suspend fun create(@Body body: JsonObject): PayeeDto

    /** Partial; `null` clears a field, and `tax_ids` replaces the whole set. */
    @PATCH("api/payees/{id}")
    suspend fun update(@Path("id") id: String, @Body body: JsonObject): PayeeDto

    @DELETE("api/payees/{id}")
    suspend fun delete(@Path("id") id: String): Response<Unit>

    @POST("api/payees/bulk-delete")
    suspend fun bulkDelete(@Body body: BulkDeleteDto): BulkDeleteResultDto

    @POST("api/payees/merge")
    suspend fun merge(@Body body: MergeDto): MergeResultDto

    @GET("api/payees/{id}/summary")
    suspend fun summary(@Path("id") id: String): PayeeSummaryDto

    @GET("api/transactions")
    suspend fun transactions(@Query("payee_id") payeeId: String, @Query("limit") limit: Int, @Query("sort_by") sortBy: String = "date"): TransactionPageDto
}

@Serializable
data class TaxIdDto(val kind: String, val value: String)

@Serializable
data class PayeeDto(
    val id: String,
    val name: String,
    val type: String? = null,
    val source: String = "manual",
    @SerialName("is_favorite") val isFavorite: Boolean = false,
    val notes: String? = null,
    val email: String? = null,
    val phone: String? = null,
    val address: String? = null,
    val website: String? = null,
    @SerialName("tax_ids") val taxIds: List<TaxIdDto> = emptyList(),
    @SerialName("transaction_count") val transactionCount: Int = 0,
)

@Serializable
data class BulkDeleteDto(val ids: List<String>)

@Serializable
data class BulkDeleteResultDto(val deleted: Int = 0)

@Serializable
data class MergeDto(@SerialName("target_id") val targetId: String, @SerialName("source_ids") val sourceIds: List<String>)

@Serializable
data class MergeResultDto(val merged: Int = 0, @SerialName("transactions_reassigned") val transactionsReassigned: Int = 0)

@Serializable
data class SummaryCategoryDto(val id: String, val name: String)

@Serializable
data class PayeeSummaryDto(
    @SerialName("total_spent") @Serializable(with = BigDecimalSerializer::class) val totalSpent: BigDecimal = BigDecimal.ZERO,
    @SerialName("total_received") @Serializable(with = BigDecimalSerializer::class) val totalReceived: BigDecimal = BigDecimal.ZERO,
    @SerialName("transaction_count") val transactionCount: Int = 0,
    @SerialName("most_common_category") val mostCommonCategory: SummaryCategoryDto? = null,
    @SerialName("last_transaction_date") val lastTransactionDate: String? = null,
)

@Serializable
data class PayeeTransactionDto(
    val id: String,
    val date: String,
    val description: String = "",
    @Serializable(with = BigDecimalSerializer::class) val amount: BigDecimal,
    val currency: String = "USD",
    val type: String = "debit",
    @SerialName("category_id") val categoryId: String? = null,
)

@Serializable
data class TransactionPageDto(val items: List<PayeeTransactionDto> = emptyList())

@Serializable
internal data class ErrorDto(val detail: JsonElement? = null)
