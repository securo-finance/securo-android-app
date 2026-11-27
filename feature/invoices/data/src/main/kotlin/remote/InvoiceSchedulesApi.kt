package com.usesecuro.feature.invoices.data.remote

import com.usesecuro.core.network.serialization.BigDecimalSerializer
import com.usesecuro.feature.invoices.repositoryapi.InvoicesResult
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject
import retrofit2.HttpException
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.PATCH
import retrofit2.http.POST
import retrofit2.http.Path
import retrofit2.http.Query
import java.math.BigDecimal
import javax.inject.Inject

/** Securo's recurring invoices (`api/invoice_schedules.py`), plus the two invoice routes that tie one to an agreement. */
internal interface InvoiceSchedulesApi {
    @GET("api/invoice-schedules/summary")
    suspend fun summary(): ScheduleSummaryDto

    @GET("api/invoice-schedules")
    suspend fun list(@Query("status") status: String?): List<ScheduleDto>

    @GET("api/invoice-schedules/{id}")
    suspend fun schedule(@Path("id") id: String): ScheduleDto

    @GET("api/invoice-schedules/{id}/invoices")
    suspend fun invoices(@Path("id") id: String): List<InvoiceDto>

    @GET("api/invoice-schedules/{id}/periods")
    suspend fun periods(@Path("id") id: String, @Query("ahead") ahead: Int): List<SchedulePeriodDto>

    @POST("api/invoice-schedules")
    suspend fun create(@Body body: JsonObject): ScheduleDto

    /** Built as JSON so a cleared end date, count or payment terms is sent as `null`. */
    @PATCH("api/invoice-schedules/{id}")
    suspend fun update(@Path("id") id: String, @Body body: JsonObject): ScheduleDto

    @DELETE("api/invoice-schedules/{id}")
    suspend fun delete(@Path("id") id: String): Response<Unit>

    /** `pause` or `resume`. */
    @POST("api/invoice-schedules/{id}/{action}")
    suspend fun action(@Path("id") id: String, @Path("action") action: String): ScheduleDto

    @POST("api/invoice-schedules/{id}/end")
    suspend fun end(@Path("id") id: String, @Body body: ScheduleEndDto): ScheduleDto

    @POST("api/invoice-schedules/{id}/generate")
    suspend fun generate(@Path("id") id: String): List<InvoiceDto>

    @POST("api/invoice-schedules/{id}/terms")
    suspend fun addTerm(@Path("id") id: String, @Body body: TermInputDto): ScheduleDto

    @PATCH("api/invoice-schedules/{id}/terms/{termId}")
    suspend fun updateTerm(@Path("id") id: String, @Path("termId") termId: String, @Body body: TermInputDto): ScheduleDto

    @DELETE("api/invoice-schedules/{id}/terms/{termId}")
    suspend fun deleteTerm(@Path("id") id: String, @Path("termId") termId: String): ScheduleDto

    @POST("api/invoice-schedules/{id}/link")
    suspend fun link(@Path("id") id: String, @Body body: ScheduleLinkDto): InvoiceDto

    /** Built as JSON: optional fields are left out so Securo uses the invoice's own. */
    @POST("api/invoices/{id}/make-recurring")
    suspend fun makeRecurring(@Path("id") id: String, @Body body: JsonObject): ScheduleDto

    @DELETE("api/invoices/{id}/schedule")
    suspend fun unlink(@Path("id") id: String): InvoiceDto
}

/** Talks to `/api/invoice-schedules` through [InvoicesRemoteDataSource]'s client and failures. */
class InvoiceSchedulesRemoteDataSource @Inject constructor(private val remote: InvoicesRemoteDataSource) {
    suspend fun summary(): InvoicesResult<ScheduleSummaryDto> = call { it.summary() }

    suspend fun list(status: String?): InvoicesResult<List<ScheduleDto>> = call { it.list(status) }

    suspend fun schedule(id: String): InvoicesResult<ScheduleDto> = call { it.schedule(id) }

    suspend fun invoices(id: String): InvoicesResult<List<InvoiceDto>> = call { it.invoices(id) }

    suspend fun periods(id: String, ahead: Int): InvoicesResult<List<SchedulePeriodDto>> = call { it.periods(id, ahead) }

    suspend fun create(body: JsonObject): InvoicesResult<ScheduleDto> = call { it.create(body) }

    suspend fun update(id: String, body: JsonObject): InvoicesResult<ScheduleDto> = call { it.update(id, body) }

    suspend fun delete(id: String): InvoicesResult<Unit> = call { api ->
        val response = api.delete(id)
        if (!response.isSuccessful) throw HttpException(response)
    }

    suspend fun pause(id: String): InvoicesResult<ScheduleDto> = call { it.action(id, "pause") }

    suspend fun resume(id: String): InvoicesResult<ScheduleDto> = call { it.action(id, "resume") }

    suspend fun end(id: String, body: ScheduleEndDto): InvoicesResult<ScheduleDto> = call { it.end(id, body) }

    suspend fun generate(id: String): InvoicesResult<List<InvoiceDto>> = call { it.generate(id) }

    suspend fun addTerm(id: String, body: TermInputDto): InvoicesResult<ScheduleDto> = call { it.addTerm(id, body) }

    suspend fun updateTerm(id: String, termId: String, body: TermInputDto): InvoicesResult<ScheduleDto> = call { it.updateTerm(id, termId, body) }

    suspend fun deleteTerm(id: String, termId: String): InvoicesResult<ScheduleDto> = call { it.deleteTerm(id, termId) }

    suspend fun link(id: String, body: ScheduleLinkDto): InvoicesResult<InvoiceDto> = call { it.link(id, body) }

    suspend fun makeRecurring(invoiceId: String, body: JsonObject): InvoicesResult<ScheduleDto> = call { it.makeRecurring(invoiceId, body) }

    suspend fun unlink(invoiceId: String): InvoicesResult<InvoiceDto> = call { it.unlink(invoiceId) }

    private suspend fun <T> call(block: suspend (InvoiceSchedulesApi) -> T): InvoicesResult<T> = remote.callApi(InvoiceSchedulesApi::class.java, block)
}

@Serializable
data class TermLineDto(
    val description: String = "",
    @Serializable(with = BigDecimalSerializer::class) val quantity: BigDecimal = BigDecimal.ONE,
    val unit: String? = null,
    @SerialName("unit_price") @Serializable(with = BigDecimalSerializer::class) val unitPrice: BigDecimal = BigDecimal.ZERO,
    @SerialName("tax_rate") @Serializable(with = BigDecimalSerializer::class) val taxRate: BigDecimal? = null,
    @SerialName("product_id") val productId: String? = null,
    @SerialName("price_id") val priceId: String? = null,
)

@Serializable
data class ScheduleTermDto(
    val id: String,
    @SerialName("effective_from") val effectiveFrom: String,
    val lines: List<TermLineDto> = emptyList(),
    @Serializable(with = BigDecimalSerializer::class) val discount: BigDecimal = BigDecimal.ZERO,
    @Serializable(with = BigDecimalSerializer::class) val subtotal: BigDecimal = BigDecimal.ZERO,
    @SerialName("tax_total") @Serializable(with = BigDecimalSerializer::class) val taxTotal: BigDecimal = BigDecimal.ZERO,
    @Serializable(with = BigDecimalSerializer::class) val total: BigDecimal = BigDecimal.ZERO,
)

@Serializable
data class ScheduleDto(
    val id: String,
    val name: String = "",
    @SerialName("payee_id") val payeeId: String? = null,
    val payee: InvoicePayeeDto? = null,
    val status: String = "active",
    @SerialName("pause_reason") val pauseReason: String? = null,
    @SerialName("ended_at") val endedAt: String? = null,
    @SerialName("end_reason") val endReason: String? = null,
    val frequency: String = "monthly",
    @SerialName("start_date") val startDate: String,
    @SerialName("end_type") val endType: String = "never",
    @SerialName("end_date") val endDate: String? = null,
    @SerialName("end_count") val endCount: Int? = null,
    @SerialName("payment_terms_days") val paymentTermsDays: Int? = null,
    val currency: String,
    val notes: String? = null,
    @SerialName("consecutive_failures") val consecutiveFailures: Int = 0,
    val terms: List<ScheduleTermDto> = emptyList(),
    @SerialName("current_term") val currentTerm: ScheduleTermDto? = null,
    @SerialName("next_term") val nextTerm: ScheduleTermDto? = null,
    @SerialName("monthly_amount") @Serializable(with = BigDecimalSerializer::class) val monthlyAmount: BigDecimal = BigDecimal.ZERO,
    @SerialName("next_period_start") val nextPeriodStart: String? = null,
    @SerialName("invoice_count") val invoiceCount: Int = 0,
    @SerialName("amount_invoiced") @Serializable(with = BigDecimalSerializer::class) val amountInvoiced: BigDecimal = BigDecimal.ZERO,
    @SerialName("amount_paid") @Serializable(with = BigDecimalSerializer::class) val amountPaid: BigDecimal = BigDecimal.ZERO,
    @SerialName("past_due_count") val pastDueCount: Int = 0,
)

@Serializable
data class ScheduleCurrencySummaryDto(
    val currency: String,
    @SerialName("monthly_recurring") @Serializable(with = BigDecimalSerializer::class) val monthlyRecurring: BigDecimal = BigDecimal.ZERO,
    @SerialName("active_count") val activeCount: Int = 0,
    @SerialName("ended_recently_count") val endedRecentlyCount: Int = 0,
    @SerialName("monthly_lost") @Serializable(with = BigDecimalSerializer::class) val monthlyLost: BigDecimal = BigDecimal.ZERO,
    @SerialName("past_due_count") val pastDueCount: Int = 0,
)

@Serializable
data class ScheduleSummaryDto(
    @SerialName("active_count") val activeCount: Int = 0,
    @SerialName("paused_count") val pausedCount: Int = 0,
    @SerialName("ended_count") val endedCount: Int = 0,
    @SerialName("by_currency") val byCurrency: List<ScheduleCurrencySummaryDto> = emptyList(),
)

@Serializable
data class SchedulePeriodDto(
    val sequence: Int,
    @SerialName("period_start") val periodStart: String,
    @SerialName("period_end") val periodEnd: String,
    val taken: Boolean = false,
)

@Serializable
data class ScheduleEndDto(val reason: String, @SerialName("ended_at") val endedAt: String?)

/** A price term; `effective_from` and `lines` always sent. */
@Serializable
data class TermInputDto(
    @SerialName("effective_from") val effectiveFrom: String,
    val lines: List<InvoiceLineInputDto>,
    @Serializable(with = BigDecimalSerializer::class) val discount: BigDecimal?,
)

@Serializable
data class ScheduleLinkDto(@SerialName("invoice_id") val invoiceId: String, @SerialName("period_start") val periodStart: String)
