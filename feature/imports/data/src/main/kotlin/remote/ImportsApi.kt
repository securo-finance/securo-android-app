package com.usesecuro.feature.imports.data.remote

import com.usesecuro.core.network.serialization.BigDecimalSerializer
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement
import okhttp3.MultipartBody
import okhttp3.RequestBody
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.Multipart
import retrofit2.http.POST
import retrofit2.http.Part
import retrofit2.http.Path
import java.math.BigDecimal

/** Securo's statement import (`import_transactions.py`) and its history (`import_logs.py`). */
internal interface ImportsApi {
    /** A `null` part is left out, so Securo uses its default. */
    @Multipart
    @POST("api/transactions/import/preview")
    suspend fun preview(
        @Part file: MultipartBody.Part,
        @Part("date_format") dateFormat: RequestBody?,
        @Part("flip_amount") flipAmount: RequestBody?,
        @Part("inflow_column") inflowColumn: RequestBody?,
        @Part("outflow_column") outflowColumn: RequestBody?,
        @Part("column_mapping") columnMapping: RequestBody?,
    ): ImportPreviewDto

    @POST("api/transactions/import")
    suspend fun import(@Body body: ImportRequestDto): ImportResultDto

    @GET("api/import-logs")
    suspend fun logs(): List<ImportLogDto>

    @DELETE("api/import-logs/{id}")
    suspend fun deleteLog(@Path("id") id: String): Response<Unit>
}

/** Securo's `TransactionImport`, read in the preview and sent back to import. */
@Serializable
data class TransactionImportDto(
    val description: String,
    @Serializable(with = BigDecimalSerializer::class) val amount: BigDecimal,
    val date: String,
    val type: String,
    @SerialName("external_id") val externalId: String? = null,
    val currency: String? = null,
    @SerialName("fx_rate") @Serializable(with = BigDecimalSerializer::class) val fxRate: BigDecimal? = null,
    @SerialName("payee_raw") val payeeRaw: String? = null,
    @SerialName("category_name") val categoryName: String? = null,
    @SerialName("suggested_category_id") val suggestedCategoryId: String? = null,
    @SerialName("suggested_category_name") val suggestedCategoryName: String? = null,
    val notes: String? = null,
    val excluded: Boolean = false,
    @SerialName("category_id") val categoryId: String? = null,
    @SerialName("force_uncategorized") val forceUncategorized: Boolean = false,
)

@Serializable
data class FailedRowDto(
    @SerialName("line_number") val lineNumber: Int = 0,
    val description: String? = null,
    @SerialName("raw_value") val rawValue: String? = null,
    @SerialName("error_reason") val errorReason: String = "",
)

@Serializable
data class ImportPreviewDto(
    val transactions: List<TransactionImportDto> = emptyList(),
    @SerialName("detected_format") val detectedFormat: String? = null,
    @SerialName("csv_columns") val csvColumns: List<String> = emptyList(),
    @SerialName("parse_error") val parseError: String? = null,
    @SerialName("failed_rows") val failedRows: List<FailedRowDto> = emptyList(),
)

/** Every field is written (the JSON settings leave out defaults), so nothing depends on Securo's. */
@Serializable
data class ImportRequestDto(
    @SerialName("account_id") val accountId: String,
    val transactions: List<ImportRowDto>,
    val filename: String,
    @SerialName("detected_format") val detectedFormat: String,
    @SerialName("detect_duplicates") val detectDuplicates: Boolean,
)

/** A row as sent to import: [TransactionImportDto] with the user's choices always written. */
@Serializable
data class ImportRowDto(
    val description: String,
    @Serializable(with = BigDecimalSerializer::class) val amount: BigDecimal,
    val date: String,
    val type: String,
    @SerialName("external_id") val externalId: String?,
    val currency: String?,
    @SerialName("fx_rate") @Serializable(with = BigDecimalSerializer::class) val fxRate: BigDecimal?,
    @SerialName("payee_raw") val payeeRaw: String?,
    @SerialName("category_name") val categoryName: String?,
    @SerialName("suggested_category_id") val suggestedCategoryId: String?,
    @SerialName("suggested_category_name") val suggestedCategoryName: String?,
    val notes: String?,
    val excluded: Boolean,
    @SerialName("category_id") val categoryId: String?,
    @SerialName("force_uncategorized") val forceUncategorized: Boolean,
)

@Serializable
data class ImportResultDto(
    val imported: Int = 0,
    val skipped: Int = 0,
    val excluded: Int = 0,
    @SerialName("import_log_id") val importLogId: String? = null,
)

@Serializable
data class ImportLogDto(
    val id: String,
    @SerialName("account_id") val accountId: String? = null,
    @SerialName("account_name") val accountName: String? = null,
    @SerialName("account_currency") val accountCurrency: String? = null,
    val entity: String = "",
    val filename: String = "",
    val format: String = "",
    @SerialName("transaction_count") val transactionCount: Int = 0,
    @SerialName("total_credit") @Serializable(with = BigDecimalSerializer::class) val totalCredit: BigDecimal? = null,
    @SerialName("total_debit") @Serializable(with = BigDecimalSerializer::class) val totalDebit: BigDecimal? = null,
    @SerialName("created_at") val createdAt: String = "",
)

@Serializable
internal data class ErrorDto(val detail: JsonElement? = null)
