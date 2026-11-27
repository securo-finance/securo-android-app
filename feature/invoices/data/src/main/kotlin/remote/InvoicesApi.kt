package com.usesecuro.feature.invoices.data.remote

import com.usesecuro.core.network.serialization.BigDecimalSerializer
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import okhttp3.MultipartBody
import okhttp3.ResponseBody
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.Multipart
import retrofit2.http.PATCH
import retrofit2.http.Part
import retrofit2.http.POST
import retrofit2.http.Path
import retrofit2.http.Query
import retrofit2.http.Streaming
import java.math.BigDecimal

/** Securo's invoicing (`api/invoices.py`): 404 everywhere when the workspace's module is off. */
internal interface InvoicesApi {
    @GET("api/invoices/settings")
    suspend fun settings(): InvoiceSettingsDto

    @GET("api/invoices/summary")
    suspend fun summary(@Query("direction") direction: String): InvoiceSummaryDto

    @GET("api/invoices/facets")
    suspend fun facets(@Query("direction") direction: String, @Query("year") year: Int?): InvoiceFacetsDto

    @GET("api/invoices")
    suspend fun list(
        @Query("direction") direction: String,
        @Query("state") state: String?,
        @Query("year") year: Int?,
        @Query("limit") limit: Int,
        @Query("offset") offset: Int,
    ): List<InvoiceDto>

    @GET("api/invoices/{id}")
    suspend fun invoice(@Path("id") id: String): InvoiceDto

    @POST("api/invoices")
    suspend fun create(@Body body: InvoiceCreateDto): InvoiceDto

    @PATCH("api/invoices/{id}")
    suspend fun updateDraft(@Path("id") id: String, @Body body: InvoiceUpdateDto): InvoiceDto

    @PATCH("api/invoices/{id}")
    suspend fun updateNotes(@Path("id") id: String, @Body body: InvoiceNotesDto): InvoiceDto

    @DELETE("api/invoices/{id}")
    suspend fun delete(@Path("id") id: String): Response<Unit>

    /** `issue`, `void`, `uncollectible` or `reopen`. */
    @POST("api/invoices/{id}/{transition}")
    suspend fun transition(@Path("id") id: String, @Path("transition") transition: String): InvoiceDto

    /** Not buffered by Retrofit: the caller reads it with a limit. */
    @Streaming
    @GET("api/invoices/{id}/pdf")
    suspend fun pdf(@Path("id") id: String): ResponseBody

    @Streaming
    @GET("api/invoices/{id}/statement")
    suspend fun statement(@Path("id") id: String): ResponseBody

    @POST("api/invoices/{id}/share")
    suspend fun share(@Path("id") id: String): ShareLinkDto

    @DELETE("api/invoices/{id}/share")
    suspend fun revokeShare(@Path("id") id: String): Response<Unit>

    /** The web's payment candidates: Securo's latest transactions of one type, with their invoice links. */
    @GET("api/transactions")
    suspend fun transactions(@Query("type") type: String, @Query("limit") limit: Int): CandidatePageDto

    @POST("api/invoices/{id}/allocations")
    suspend fun allocate(@Path("id") id: String, @Body body: AllocationCreateDto): InvoiceDto

    @DELETE("api/invoices/{id}/allocations/{allocationId}")
    suspend fun unallocate(@Path("id") id: String, @Path("allocationId") allocationId: String): InvoiceDto

    @POST("api/invoices/{id}/deductions")
    suspend fun deduct(@Path("id") id: String, @Body body: DeductionCreateDto): InvoiceDto

    @DELETE("api/invoices/{id}/deductions/{deductionId}")
    suspend fun removeDeduction(@Path("id") id: String, @Path("deductionId") deductionId: String): InvoiceDto

    @GET("api/invoices/{id}/attachments")
    suspend fun attachments(@Path("id") id: String): List<InvoiceAttachmentDto>

    @Multipart
    @POST("api/invoices/{id}/attachments")
    suspend fun uploadAttachment(@Path("id") id: String, @Part parts: List<MultipartBody.Part>): InvoiceAttachmentDto

    /** A document's details; built as JSON so a cleared number or date is sent as `null`. */
    @PATCH("api/invoices/{id}/attachments/{attachmentId}")
    suspend fun updateAttachment(@Path("id") id: String, @Path("attachmentId") attachmentId: String, @Body body: JsonObject): InvoiceAttachmentDto

    @DELETE("api/invoices/{id}/attachments/{attachmentId}")
    suspend fun deleteAttachment(@Path("id") id: String, @Path("attachmentId") attachmentId: String): Response<Unit>

    @Streaming
    @GET("api/invoices/{id}/attachments/{attachmentId}")
    suspend fun downloadAttachment(@Path("id") id: String, @Path("attachmentId") attachmentId: String): ResponseBody

    /** Every editable setting; built as JSON so a blanked text is sent as `null` (Securo clears it). */
    @PATCH("api/invoices/settings")
    suspend fun updateSettings(@Body body: JsonObject): InvoiceSettingsDto

    @GET("api/invoices/issuer")
    suspend fun issuer(): IssuerProfileDto

    @PATCH("api/invoices/issuer")
    suspend fun updateIssuer(@Body body: JsonObject): IssuerProfileDto

    @Multipart
    @POST("api/invoices/settings/logo")
    suspend fun uploadLogo(@Part file: MultipartBody.Part): InvoiceSettingsDto

    @DELETE("api/invoices/settings/logo")
    suspend fun removeLogo(): InvoiceSettingsDto

    @Streaming
    @GET("api/invoices/logo/{logoId}")
    suspend fun logo(@Path("logoId") logoId: String): ResponseBody
}

@Serializable
data class InvoiceSettingsDto(
    val preset: String = "tracking",
    @SerialName("initial_state") val initialState: String = "draft",
    @SerialName("document_required") val documentRequired: Boolean = false,
    @SerialName("tax_fields") val taxFields: String = "hidden",
    @SerialName("default_payment_terms_days") val defaultPaymentTermsDays: Int = DEFAULT_TERMS_DAYS,
    @SerialName("number_prefix") val numberPrefix: String? = null,
    val series: String? = null,
    @SerialName("next_number") val nextNumber: Int = 1,
    @SerialName("logo_id") val logoId: String? = null,
    @SerialName("issuer_display_name") val issuerDisplayName: String? = null,
    @SerialName("footer_note") val footerNote: String? = null,
    @SerialName("payment_details") val paymentDetails: String? = null,
    @SerialName("accent_color") val accentColor: String? = null,
)

/** Securo's default payment terms. */
private const val DEFAULT_TERMS_DAYS = 30

@Serializable
data class AgingBucketsDto(
    @Serializable(with = BigDecimalSerializer::class) val current: BigDecimal = BigDecimal.ZERO,
    @SerialName("d1_30") @Serializable(with = BigDecimalSerializer::class) val days1To30: BigDecimal = BigDecimal.ZERO,
    @SerialName("d31_60") @Serializable(with = BigDecimalSerializer::class) val days31To60: BigDecimal = BigDecimal.ZERO,
    @SerialName("d61_90") @Serializable(with = BigDecimalSerializer::class) val days61To90: BigDecimal = BigDecimal.ZERO,
    @SerialName("d90_plus") @Serializable(with = BigDecimalSerializer::class) val over90: BigDecimal = BigDecimal.ZERO,
)

@Serializable
data class InvoiceSummaryDto(
    @Serializable(with = BigDecimalSerializer::class) val outstanding: BigDecimal = BigDecimal.ZERO,
    @SerialName("overdue_amount") @Serializable(with = BigDecimalSerializer::class) val overdueAmount: BigDecimal = BigDecimal.ZERO,
    @SerialName("overdue_count") val overdueCount: Int = 0,
    @SerialName("received_this_month") @Serializable(with = BigDecimalSerializer::class) val receivedThisMonth: BigDecimal = BigDecimal.ZERO,
    val buckets: AgingBucketsDto = AgingBucketsDto(),
)

@Serializable
data class InvoiceFacetsDto(val years: List<Int> = emptyList(), val counts: Map<String, Int> = emptyMap())

@Serializable
data class InvoicePayeeDto(val id: String, val name: String)

@Serializable
data class InvoiceScheduleDto(val id: String, val name: String)

@Serializable
data class InvoiceLineDto(
    val id: String,
    val description: String = "",
    @Serializable(with = BigDecimalSerializer::class) val quantity: BigDecimal = BigDecimal.ONE,
    val unit: String? = null,
    @SerialName("unit_price") @Serializable(with = BigDecimalSerializer::class) val unitPrice: BigDecimal = BigDecimal.ZERO,
    @SerialName("tax_rate") @Serializable(with = BigDecimalSerializer::class) val taxRate: BigDecimal? = null,
    @Serializable(with = BigDecimalSerializer::class) val total: BigDecimal = BigDecimal.ZERO,
    val position: Int = 0,
    @SerialName("product_id") val productId: String? = null,
    @SerialName("price_id") val priceId: String? = null,
)

@Serializable
data class InstallmentDto(
    val id: String,
    val position: Int = 0,
    val label: String? = null,
    @SerialName("due_date") val dueDate: String,
    @Serializable(with = BigDecimalSerializer::class) val amount: BigDecimal,
    @Serializable(with = BigDecimalSerializer::class) val settled: BigDecimal = BigDecimal.ZERO,
    val state: String = "open",
)

@Serializable
data class AllocationTransactionDto(val description: String? = null, val date: String? = null)

@Serializable
data class AllocationDto(
    val id: String,
    @Serializable(with = BigDecimalSerializer::class) val amount: BigDecimal,
    val method: String = "",
    @SerialName("allocated_at") val allocatedAt: String = "",
    @SerialName("transaction_id") val transactionId: String? = null,
    val transaction: AllocationTransactionDto? = null,
)

@Serializable
data class DeductionDto(
    val id: String,
    val kind: String = "other",
    @SerialName("tax_kind") val taxKind: String? = null,
    @Serializable(with = BigDecimalSerializer::class) val amount: BigDecimal,
    val note: String? = null,
    @SerialName("deducted_at") val deductedAt: String = "",
)

@Serializable
data class InvoiceDto(
    val id: String,
    @SerialName("payee_id") val payeeId: String? = null,
    val payee: InvoicePayeeDto? = null,
    val direction: String = "receivable",
    val origin: String = "local",
    val number: Int? = null,
    val series: String? = null,
    @SerialName("external_number") val externalNumber: String? = null,
    val status: String = "draft",
    val state: String = "draft",
    @SerialName("issue_date") val issueDate: String,
    @SerialName("due_date") val dueDate: String,
    val currency: String,
    @Serializable(with = BigDecimalSerializer::class) val subtotal: BigDecimal = BigDecimal.ZERO,
    @Serializable(with = BigDecimalSerializer::class) val discount: BigDecimal = BigDecimal.ZERO,
    @SerialName("tax_total") @Serializable(with = BigDecimalSerializer::class) val taxTotal: BigDecimal = BigDecimal.ZERO,
    @Serializable(with = BigDecimalSerializer::class) val total: BigDecimal = BigDecimal.ZERO,
    @SerialName("amount_paid") @Serializable(with = BigDecimalSerializer::class) val amountPaid: BigDecimal = BigDecimal.ZERO,
    @SerialName("amount_deducted") @Serializable(with = BigDecimalSerializer::class) val amountDeducted: BigDecimal = BigDecimal.ZERO,
    @Serializable(with = BigDecimalSerializer::class) val balance: BigDecimal = BigDecimal.ZERO,
    @SerialName("days_overdue") val daysOverdue: Int = 0,
    @SerialName("next_due_date") val nextDueDate: String? = null,
    val notes: String? = null,
    @SerialName("internal_notes") val internalNotes: String? = null,
    /** Only `number_prefix` is read: the prefix the invoice was issued with. */
    val snapshot: JsonObject? = null,
    @SerialName("share_token") val shareToken: String? = null,
    val schedule: InvoiceScheduleDto? = null,
    @SerialName("schedule_id") val scheduleId: String? = null,
    @SerialName("period_start") val periodStart: String? = null,
    @SerialName("period_end") val periodEnd: String? = null,
    val lines: List<InvoiceLineDto> = emptyList(),
    val installments: List<InstallmentDto> = emptyList(),
    val allocations: List<AllocationDto> = emptyList(),
    val deductions: List<DeductionDto> = emptyList(),
)

/** The prefix frozen when it was issued (`""` without one); `null` when nothing was frozen (a draft). */
val InvoiceDto.issuedPrefix: String?
    get() = snapshot?.let { (it["number_prefix"] as? JsonPrimitive)?.contentOrNull.orEmpty() }

@Serializable
data class InvoiceLineInputDto(
    val description: String,
    @Serializable(with = BigDecimalSerializer::class) val quantity: BigDecimal,
    val unit: String?,
    @SerialName("unit_price") @Serializable(with = BigDecimalSerializer::class) val unitPrice: BigDecimal,
    @SerialName("tax_rate") @Serializable(with = BigDecimalSerializer::class) val taxRate: BigDecimal?,
    @SerialName("product_id") val productId: String?,
    @SerialName("price_id") val priceId: String?,
)

@Serializable
data class InstallmentInputDto(
    @SerialName("due_date") val dueDate: String,
    @Serializable(with = BigDecimalSerializer::class) val amount: BigDecimal,
    val label: String?,
)

/**
 * `InvoiceCreate`. No property has a default, so each is written (the JSON settings leave defaults
 * out); a `null` is left out, so Securo uses its own (the due date from the payment terms).
 */
@Serializable
data class InvoiceCreateDto(
    val direction: String,
    @SerialName("as_draft") val asDraft: Boolean,
    @SerialName("payee_id") val payeeId: String?,
    @SerialName("issue_date") val issueDate: String,
    @SerialName("due_date") val dueDate: String?,
    val currency: String,
    @Serializable(with = BigDecimalSerializer::class) val total: BigDecimal?,
    @Serializable(with = BigDecimalSerializer::class) val discount: BigDecimal?,
    val lines: List<InvoiceLineInputDto>?,
    val installments: List<InstallmentInputDto>?,
    val notes: String?,
    @SerialName("internal_notes") val internalNotes: String?,
)

/**
 * `InvoiceUpdate` of a draft: [lines] and [installments] are always sent (empty clears them), so
 * Securo replaces them instead of keeping ones that no longer add up.
 */
@Serializable
data class InvoiceUpdateDto(
    @SerialName("payee_id") val payeeId: String?,
    @SerialName("issue_date") val issueDate: String,
    @SerialName("due_date") val dueDate: String?,
    val currency: String,
    @Serializable(with = BigDecimalSerializer::class) val total: BigDecimal?,
    @Serializable(with = BigDecimalSerializer::class) val discount: BigDecimal?,
    val lines: List<InvoiceLineInputDto>,
    val installments: List<InstallmentInputDto>,
    val notes: String,
    @SerialName("internal_notes") val internalNotes: String,
)

/** The only fields an issued invoice takes; any other one Securo refuses. */
@Serializable
data class InvoiceNotesDto(val notes: String, @SerialName("internal_notes") val internalNotes: String)

@Serializable
data class ShareLinkDto(val token: String, val path: String)

@Serializable
internal data class ErrorDto(val detail: JsonElement? = null)
