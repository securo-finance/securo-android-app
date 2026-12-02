package com.usesecuro.feature.transactions.data.remote

import okhttp3.MultipartBody
import okhttp3.ResponseBody
import retrofit2.http.Multipart
import retrofit2.http.Part
import retrofit2.http.Streaming
import com.usesecuro.core.network.serialization.BigDecimalSerializer
import com.usesecuro.feature.transactions.repositoryapi.AttachmentRules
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
import retrofit2.http.PUT
import retrofit2.http.Path
import retrofit2.http.Query
import java.math.BigDecimal

/** `backend/app/api/transactions.py`. Dates are `YYYY-MM-DD`; amounts are positive, `type` gives the sign. */
internal interface TransactionsApi {
    /** Securo 0.23 `mortgage_payments.py`: a loan payment's principal and interest, per loan. */
    @GET("api/mortgage-payments/{id}")
    suspend fun loanPayment(@Path("id") id: String): LoanPaymentDto

    @PUT("api/mortgage-payments/{id}")
    suspend fun saveLoanPayment(@Path("id") id: String, @Body body: LoanPaymentWriteDto): LoanPaymentDto

    @DELETE("api/mortgage-payments/{id}")
    suspend fun removeLoanPayment(@Path("id") id: String): Response<Unit>

    /** Securo 0.24 `reimbursements.py`: a row's reimbursement links, from its own side. */
    @GET("api/transactions/{id}/reimbursements")
    suspend fun reimbursements(@Path("id") id: String): TransactionReimbursementsDto

    /** Replaces every counterpart of the anchor [id]; an empty list unlinks them all. */
    @PUT("api/transactions/{id}/reimbursements")
    suspend fun saveReimbursements(@Path("id") id: String, @Body body: ReimbursementAllocationsDto): TransactionReimbursementsDto

    /** Rows that could pay [id] back (`counterparts`) or that it could pay back (`anchors`). */
    @GET("api/transactions/{id}/reimbursement-candidates")
    suspend fun reimbursementCandidates(
        @Path("id") id: String,
        @Query("looking_for") lookingFor: String,
        @Query("q") query: String?,
        @Query("limit") limit: Int,
    ): List<LinkedTransactionDto>

    /** Filters on `coalesce(effective_bill_date, date)`; offset pages of up to 500 rows. */
    @GET("api/transactions")
    suspend fun list(
        @Query("from") from: String,
        @Query("to") to: String,
        @Query("page") page: Int,
        @Query("limit") limit: Int,
    ): TransactionPageDto

    /** Securo's text search (`q`: description, notes, payee…) over every month, newest first. */
    @GET("api/transactions")
    suspend fun search(
        @Query("q") query: String,
        @Query("page") page: Int,
        @Query("limit") limit: Int,
    ): TransactionPageDto

    @POST("api/transactions")
    suspend fun create(@Body body: TransactionCreateDto): TransactionDto

    @POST("api/transactions/installments")
    suspend fun createInstallments(@Body body: InstallmentsCreateDto): List<TransactionDto>

    @POST("api/transactions/transfer")
    suspend fun createTransfer(@Body body: TransferCreateDto): TransferResultDto

    /**
     * Pairs two existing rows as one transfer: one debit and one credit on different accounts,
     * neither in a transfer already (400 otherwise). Amounts may differ.
     */
    @POST("api/transactions/link-transfer")
    suspend fun linkTransfer(@Body body: LinkTransferDto): TransferResultDto

    /**
     * Records the other side of [id] on [CreateCounterpartDto.toAccountId] (a manual account, the
     * amount converted to its currency) and pairs both as a transfer; 400 when Securo refuses.
     */
    @POST("api/transactions/{id}/create-counterpart")
    suspend fun createCounterpart(
        @Path("id") id: String,
        @Body body: CreateCounterpartDto
    ): TransferResultDto

    /** Only the fields present are changed; an explicit `null` clears one (e.g. the category). */
    @PATCH("api/transactions/{id}")
    suspend fun update(@Path("id") id: String, @Body body: JsonObject): TransactionDto

    /** Securo 0.22: marks [id] reviewed (idempotent); returns the updated row. */
    @PATCH("api/transactions/{id}/read")
    suspend fun markRead(@Path("id") id: String): TransactionDto

    /** Securo 0.22: marks every unreviewed row of this workspace reviewed; returns how many changed. */
    @POST("api/transactions/read-all")
    suspend fun markAllRead(): MarkAllReadDto

    /**
     * Clears the row's link to its recurring bill, nothing else (the bill keeps its next date).
     * 404 when the row is gone or no longer linked.
     */
    @PATCH("api/transactions/{id}/unlink-recurring")
    suspend fun unlinkRecurring(@Path("id") id: String): Response<Unit>

    @DELETE("api/transactions/{id}")
    suspend fun delete(@Path("id") id: String, @Query("apply_to") applyTo: String): Response<Unit>

    /** `backend/app/api/attachments.py`. */
    @GET("api/transactions/{id}/attachments")
    suspend fun attachments(@Path("id") id: String): List<AttachmentDto>

    @Multipart
    @POST("api/transactions/{id}/attachments")
    suspend fun uploadAttachment(
        @Path("id") id: String,
        @Part file: MultipartBody.Part
    ): AttachmentDto

    @Streaming
    @GET("api/transactions/{id}/attachments/{attachmentId}")
    suspend fun downloadAttachment(
        @Path("id") id: String,
        @Path("attachmentId") attachmentId: String
    ): ResponseBody

    @PATCH("api/transactions/{id}/attachments/{attachmentId}")
    suspend fun renameAttachment(
        @Path("id") id: String,
        @Path("attachmentId") attachmentId: String,
        @Body body: AttachmentRenameDto
    ): AttachmentDto

    @DELETE("api/transactions/{id}/attachments/{attachmentId}")
    suspend fun deleteAttachment(
        @Path("id") id: String,
        @Path("attachmentId") attachmentId: String
    ): Response<Unit>

    /** `backend/app/api/settings.py`: this instance's limits. */
    @GET("api/settings/attachments")
    suspend fun attachmentSettings(): AttachmentSettingsDto
}

@Serializable
data class AttachmentDto(
    val id: String,
    val filename: String,
    @SerialName("content_type") val contentType: String = "application/octet-stream",
    val size: Long = 0,
    @SerialName("created_at") val createdAt: String,
)

@Serializable
data class AttachmentRenameDto(val filename: String)

@Serializable
data class AttachmentSettingsDto(
    @SerialName("allowed_extensions") val allowedExtensions: List<String> = emptyList(),
    @SerialName("max_file_size_mb") val maxFileSizeMb: Int = 10,
    @SerialName("max_attachments_per_transaction") val maxAttachmentsPerTransaction: Int = 10,
    @SerialName("max_attachments_per_invoice") val maxAttachmentsPerInvoice: Int = AttachmentRules.DEFAULT_MAX_PER_INVOICE,
)

@Serializable
data class TransactionPageDto(
    val items: List<TransactionDto> = emptyList(),
    val total: Int = 0,
    val page: Int = 1,
    val limit: Int = 50,
)

@Serializable
data class TransactionCategoryDto(
    @SerialName("treat_as_transfer") val treatAsTransfer: Boolean = false,
    @SerialName("is_ignored") val isIgnored: Boolean = false,
)

@Serializable
data class TransactionDto(
    val id: String,
    @SerialName("account_id") val accountId: String,
    @SerialName("category_id") val categoryId: String? = null,
    val category: TransactionCategoryDto? = null,
    val description: String = "",
    @SerialName("original_description") val originalDescription: OriginalDescription = OriginalDescription.NotSent,
    @Serializable(with = BigDecimalSerializer::class) val amount: BigDecimal,
    val currency: String,
    val date: String,
    val type: String,
    val source: String? = null,
    val status: String = "posted",
    val notes: String? = null,
    /** The provider's raw payee text. */
    val payee: String? = null,
    @SerialName("payee_id") val payeeId: String? = null,
    @SerialName("payee_name") val payeeName: String? = null,
    @SerialName("amount_primary") @Serializable(with = BigDecimalSerializer::class)
    val amountPrimary: BigDecimal? = null,
    @SerialName("fx_fallback") val fxFallback: Boolean = false,
    @SerialName("fx_rate_used") @Serializable(with = BigDecimalSerializer::class)
    val fxRateUsed: BigDecimal? = null,
    @SerialName("transfer_pair_id") val transferPairId: String? = null,
    @SerialName("attachment_count") val attachmentCount: Int = 0,
    @SerialName("installment_number") val installmentNumber: Int? = null,
    @SerialName("total_installments") val totalInstallments: Int? = null,
    @SerialName("installment_series_id") val installmentSeriesId: String? = null,
    @SerialName("recurring_transaction_id") val recurringTransactionId: String? = null,
    @SerialName("effective_bill_date") val effectiveBillDate: String? = null,
    @SerialName("reporting_date_override") val reportingDateOverride: String? = null,
    @SerialName("is_ignored") val isIgnored: Boolean = false,
    @SerialName("exclude_from_pnl") val excludeFromPnl: Boolean = false,
    @SerialName("is_shared") val isShared: Boolean = false,
    /** Securo 0.21: flagged with an optional reminder. */
    @SerialName("is_flagged") val isFlagged: Boolean = false,
    @SerialName("flag_due_date") val flagDueDate: String? = null,
    @SerialName("flag_note") val flagNote: String? = null,
    /** Securo 0.21: the last 4 digits of the card this bank-synced purchase was made with (Pluggy). */
    @SerialName("card_masked_number") val cardMaskedNumber: String? = null,
    /**
     * Securo 0.22: whether the money has actually moved. Defaults to paid when the server doesn't send
     * it (older servers), so only a genuinely unpaid row shows the badge.
     */
    @SerialName("is_paid") val isPaid: Boolean = true,
    /** Securo 0.22: whether it's been reviewed; false until seen. Defaults read on older servers. */
    @SerialName("is_read") val isRead: Boolean = true,
    /** Securo 0.24: `anchor` (others pay it back), `counterpart` (pays others back), or `null`. */
    @SerialName("reimbursement_role") val reimbursementRole: ReimbursementRoleField = ReimbursementRoleField.NotSent,
    /** For an anchor: its amount less what is paid back, signed with its direction; `null` without a rate. */
    @SerialName("reimbursement_net") @Serializable(with = BigDecimalSerializer::class)
    val reimbursementNet: BigDecimal? = null,
    /** For a counterpart: what is left of it once its links are taken off. */
    @SerialName("reimbursement_unallocated") @Serializable(with = BigDecimalSerializer::class)
    val reimbursementUnallocated: BigDecimal? = null,
    val splits: List<TransactionSplitDto> = emptyList(),
    /** Securo 0.18: the parts of a split across categories; `category_id` is then null. */
    @SerialName("category_lines") val categoryLines: List<CategoryLineDto> = emptyList(),
)

@Serializable
data class TransactionCreateDto(
    @SerialName("account_id") val accountId: String,
    val description: String,
    @Serializable(with = BigDecimalSerializer::class) val amount: BigDecimal,
    val date: String,
    val type: String,
    @SerialName("category_id") val categoryId: String? = null,
    val notes: String? = null,
    val status: String = "posted",
    val currency: String? = null,
    @SerialName("payee_id") val payeeId: String? = null,
    /** `{share_type, splits}`; left out when not split. */
    val splits: JsonElement? = null,
    /** Securo 0.18's `{share_type, lines}`; left out for one category. */
    @SerialName("category_lines") val categoryLines: JsonElement? = null,
    /** Left out when `null` (the app's Json drops nulls): Securo converts on its own. */
    @SerialName("amount_primary") @Serializable(with = BigDecimalSerializer::class)
    val amountPrimary: BigDecimal? = null,
    @SerialName("fx_rate_used") @Serializable(with = BigDecimalSerializer::class)
    val fxRateUsed: BigDecimal? = null,
    /** A credit-card bill picked by hand (its due date); left out for the card's own cycle. */
    @SerialName("effective_bill_date") val effectiveBillDate: String? = null,
)

@Serializable
data class InstallmentsCreateDto(
    val base: TransactionCreateDto,
    val installments: Int,
    @SerialName("first_installment_status") val firstInstallmentStatus: String,
    val frequency: String = "monthly",
)

@Serializable
data class TransferCreateDto(
    @SerialName("from_account_id") val fromAccountId: String,
    @SerialName("to_account_id") val toAccountId: String,
    @Serializable(with = BigDecimalSerializer::class) val amount: BigDecimal,
    val date: String,
    val description: String,
    val notes: String? = null,
    /**
     * Cross-currency only (Securo refuses it for one currency): what reached the destination
     * account. Left out, Securo converts at the day's market rate.
     */
    @SerialName("destination_amount") @Serializable(with = BigDecimalSerializer::class)
    val destinationAmount: BigDecimal? = null,
)

@Serializable
data class LinkTransferDto(@SerialName("transaction_ids") val transactionIds: List<String>)

@Serializable
data class MarkAllReadDto(val updated: Int = 0)

@Serializable
data class TransferResultDto(
    val debit: TransactionDto,
    val credit: TransactionDto,
    @SerialName("transfer_pair_id") val transferPairId: String? = null,
)

@Serializable
internal data class ErrorDto(val detail: JsonElement? = null)

@Serializable
data class CreateCounterpartDto(@SerialName("to_account_id") val toAccountId: String)
