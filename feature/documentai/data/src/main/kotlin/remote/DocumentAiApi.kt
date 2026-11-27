package com.usesecuro.feature.documentai.data.remote

import com.usesecuro.core.network.serialization.BigDecimalSerializer
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import okhttp3.MultipartBody
import okhttp3.RequestBody
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.Multipart
import retrofit2.http.POST
import retrofit2.http.PUT
import retrofit2.http.Part
import retrofit2.http.Path
import java.math.BigDecimal

/**
 * Securo 0.22's document-AI (`backend/app/api/document_extractions.py`): read a receipt photo or
 * PDF into a transaction through the workspace's LLM connection. One pipeline keyed by `kind`
 * ("receipt" or "statement"); processing is async, so the upload returns a row that's polled until
 * its `status` is `done` or `failed`.
 */
internal interface DocumentAiApi {
    /** Whether this workspace can read documents, and its limits; any member may ask. */
    @GET("api/document-ai/status")
    suspend fun status(): DocumentAiStatusDto

    /** Uploads a document to read (`kind` = "receipt" or "statement"); comes back still processing. */
    @Multipart
    @POST("api/document-ai/extractions")
    suspend fun createExtraction(
        @Part file: MultipartBody.Part,
        @Part("kind") kind: RequestBody,
    ): DocumentExtractionDto

    /** Re-reads the row to follow its progress. */
    @GET("api/document-ai/extractions/{id}")
    suspend fun extraction(@Path("id") id: String): DocumentExtractionDto

    /** Deletes the read and its stored file. */
    @DELETE("api/document-ai/extractions/{id}")
    suspend fun deleteExtraction(@Path("id") id: String): Response<Unit>

    /** Attaches the read receipt file to an existing transaction it matched. */
    @POST("api/document-ai/extractions/{id}/attach")
    suspend fun attachReceipt(
        @Path("id") id: String,
        @Body body: AttachReceiptDto,
    ): DocumentExtractionDto

    /** Creates a new transaction from the receipt (the body prefilled from its read fields). */
    @POST("api/document-ai/extractions/{id}/transaction")
    suspend fun createTransactionFromReceipt(
        @Path("id") id: String,
        @Body body: ReceiptTransactionCreateDto,
    ): DocumentExtractionDto

    /** The LLM connections the workspace can use (`backend/app/agents/api/connections.py`). */
    @GET("api/agents/connections")
    suspend fun connections(): List<ConnectionDto>

    /** The workspace's document-reading settings (owner only). */
    @GET("api/document-ai/settings")
    suspend fun settings(): DocumentAiSettingsDto

    /** Points document reading at a connection (owner only). */
    @PUT("api/document-ai/settings")
    suspend fun saveSettings(@Body body: DocumentAiSettingsDto): DocumentAiSettingsDto

    /** Clears the settings (owner only). */
    @DELETE("api/document-ai/settings")
    suspend fun resetSettings(): Response<Unit>
}

@Serializable
internal data class DocumentAiStatusDto(
    val enabled: Boolean = false,
    val configured: Boolean = false,
    @SerialName("connection_name") val connectionName: String? = null,
    val provider: String? = null,
    val model: String? = null,
    /** "yes" / "no" / "unknown": whether the connection can read images (photos, scans). */
    val vision: String = "unknown",
    @SerialName("max_file_size_mb") val maxFileSizeMb: Int = 10,
    @SerialName("max_pages") val maxPages: Int = 0,
)

@Serializable
internal data class DocumentExtractionDto(
    val id: String,
    val kind: String = "receipt",
    /** "pending" / "processing" / "done" / "failed". */
    val status: String = "pending",
    val filename: String = "",
    val provider: String? = null,
    val model: String? = null,
    /** "text" (the PDF's own text) or "vision" (its pages or the photo). */
    val method: String? = null,
    val pages: Int? = null,
    @SerialName("error_code") val errorCode: String? = null,
    val error: String? = null,
    @SerialName("transaction_id") val transactionId: String? = null,
    /** The read receipt's fields (amount, currency, date, description…); shape set by the model. */
    val receipt: JsonObject? = null,
    val matches: List<ReceiptMatchDto> = emptyList(),
    @SerialName("suggested_category_id") val suggestedCategoryId: String? = null,
    @SerialName("suggested_account_id") val suggestedAccountId: String? = null,
    /** True once the file has been attached to a transaction. */
    val attached: Boolean? = null,
    /** Statement reads: the rows to review and import (Securo's `TransactionImport`). */
    val transactions: List<StatementRowDto> = emptyList(),
    /** Statement reads: rows the model couldn't read, and whether it stopped before the end. */
    val dropped: Int = 0,
    val truncated: Boolean = false,
)

/** One statement row the model read; Securo's `TransactionImport`, the same shape CSV import uses. */
@Serializable
internal data class StatementRowDto(
    val description: String = "",
    @Serializable(with = BigDecimalSerializer::class) val amount: BigDecimal = java.math.BigDecimal.ZERO,
    val date: String = "",
    val type: String = "",
    @SerialName("external_id") val externalId: String? = null,
    val currency: String? = null,
    @SerialName("fx_rate") @Serializable(with = BigDecimalSerializer::class) val fxRate: BigDecimal? = null,
    @SerialName("payee_raw") val payeeRaw: String? = null,
    @SerialName("category_name") val categoryName: String? = null,
    @SerialName("suggested_category_id") val suggestedCategoryId: String? = null,
    @SerialName("suggested_category_name") val suggestedCategoryName: String? = null,
    val notes: String? = null,
)

@Serializable
internal data class ReceiptMatchDto(
    @SerialName("transaction_id") val transactionId: String,
    val date: String,
    val description: String = "",
    /** The exact amount, as a string (positive; `type` gives the sign). */
    val amount: String = "0",
    val currency: String = "",
    val type: String = "",
    @SerialName("account_id") val accountId: String,
    @SerialName("account_name") val accountName: String = "",
    val attachments: Int = 0,
)

@Serializable
internal data class AttachReceiptDto(@SerialName("transaction_id") val transactionId: String)

/** The fields the app sends to make a transaction from a receipt (Securo's `TransactionCreate`). */
@Serializable
internal data class ReceiptTransactionCreateDto(
    @SerialName("account_id") val accountId: String,
    val description: String,
    @Serializable(with = BigDecimalSerializer::class) val amount: BigDecimal,
    val date: String,
    val type: String,
    @SerialName("category_id") val categoryId: String? = null,
    val currency: String? = null,
)

@Serializable
internal data class ConnectionDto(
    val id: String,
    val name: String = "",
    val kind: String = "",
    @SerialName("default_model") val defaultModel: String? = null,
    @SerialName("is_default") val isDefault: Boolean = false,
    @SerialName("has_api_key") val hasApiKey: Boolean = false,
)

@Serializable
internal data class DocumentAiSettingsDto(
    @SerialName("connection_id") val connectionId: String? = null,
    val model: String? = null,
    val vision: String = "auto",
)

/** An error body's `detail` (string or object); passed through `sanitizedServerText` before showing. */
@Serializable
internal data class ErrorDto(val detail: JsonElement? = null)
