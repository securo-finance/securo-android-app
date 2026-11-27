package com.usesecuro.feature.accounts.data.remote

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

/** Securo's accounts endpoints (`backend/app/api/accounts.py`). All need the session token. */
internal interface AccountsApi {
    @GET("api/accounts")
    suspend fun list(@Query("include_closed") includeClosed: Boolean = true): List<AccountDto>

    @POST("api/accounts")
    suspend fun create(@Body body: AccountCreateDto): AccountDto

    @PATCH("api/accounts/{id}")
    suspend fun update(@Path("id") id: String, @Body body: AccountUpdateDto): AccountDto

    @DELETE("api/accounts/{id}")
    suspend fun delete(@Path("id") id: String): Response<Unit>

    @POST("api/accounts/{id}/close")
    suspend fun close(@Path("id") id: String): AccountDto

    @POST("api/accounts/{id}/reopen")
    suspend fun reopen(@Path("id") id: String): AccountDto

    @GET("api/accounts/{id}/summary")
    suspend fun summary(
        @Path("id") id: String,
        @Query("from") from: String,
        @Query("to") to: String,
    ): AccountSummaryDto

    @GET("api/accounts/{id}/loan-schedule")
    suspend fun loanSchedule(@Path("id") id: String): LoanScheduleDto

    /** Securo 0.20: what the lender says is owed; the gap becomes one transaction on the loan. */
    @POST("api/accounts/{id}/loan-balance")
    suspend fun adjustLoanBalance(
        @Path("id") id: String,
        @Body body: LoanBalanceDto
    ): LoanBalanceAdjustmentDto

    @GET("api/accounts/{id}/bills")
    suspend fun bills(
        @Path("id") id: String,
        @Query("limit") limit: Int = 24
    ): List<CreditCardBillDto>

    /** The signed-in user; `preferences.currency_display` is the primary currency. */
    @GET("api/users/me")
    suspend fun me(): UserDto
}

/** `AccountRead` in `backend/app/schemas/account.py`. */
@Serializable
internal data class AccountDto(
    val id: String,
    val name: String,
    val type: String,
    val currency: String = "USD",
    @Serializable(with = BigDecimalSerializer::class) val balance: BigDecimal = BigDecimal.ZERO,
    @SerialName("display_name") val displayName: String? = null,
    @SerialName("connection_id") val connectionId: String? = null,
    @SerialName("masked_number") val maskedNumber: String? = null,
    @SerialName("institution_name") val institutionName: String? = null,
    @SerialName("institution_logo_url") val institutionLogoUrl: String? = null,
    @SerialName("current_balance") @Serializable(with = BigDecimalSerializer::class)
    val currentBalance: BigDecimal = BigDecimal.ZERO,
    @SerialName("balance_primary") @Serializable(with = BigDecimalSerializer::class)
    val balancePrimary: BigDecimal? = null,
    @SerialName("credit_limit") @Serializable(with = BigDecimalSerializer::class)
    val creditLimit: BigDecimal? = null,
    @SerialName("available_credit") @Serializable(with = BigDecimalSerializer::class)
    val availableCredit: BigDecimal? = null,
    @SerialName("statement_close_day") val statementCloseDay: Int? = null,
    @SerialName("payment_due_day") val paymentDueDay: Int? = null,
    @SerialName("next_close_date") val nextCloseDate: String? = null,
    @SerialName("next_due_date") val nextDueDate: String? = null,
    @SerialName("minimum_payment") @Serializable(with = BigDecimalSerializer::class)
    val minimumPayment: BigDecimal? = null,
    @SerialName("card_brand") val cardBrand: String? = null,
    @SerialName("is_closed") val isClosed: Boolean = false,
    @SerialName("reserved_balances") val reservedBalances: List<ReservedBalanceDto> = emptyList(),
    @SerialName("open_bill_total") @Serializable(with = BigDecimalSerializer::class)
    val openBillTotal: BigDecimal? = null,
    @SerialName("loan_kind") val loanKind: String? = null,
    @SerialName("loan_original_amount") @Serializable(with = BigDecimalSerializer::class)
    val loanOriginalAmount: BigDecimal? = null,
    @SerialName("loan_interest_rate") @Serializable(with = BigDecimalSerializer::class)
    val loanInterestRate: BigDecimal? = null,
    @SerialName("loan_rate_period") val loanRatePeriod: String? = null,
    @SerialName("loan_term_months") val loanTermMonths: Int? = null,
    @SerialName("loan_first_payment_date") val loanFirstPaymentDate: String? = null,
    @SerialName("loan_amortization") val loanAmortization: String? = null,
)

/** One of an account's reserved balances (Securo 0.20's cofrinhos, caixinhas), as Securo sends it. */
@Serializable
data class ReservedBalanceDto(
    val name: String? = null,
    val currency: String,
    @Serializable(with = BigDecimalSerializer::class) val amount: BigDecimal,
)

/** `AccountCreate`. Absent (null) fields are left out of the JSON. */
@Serializable
internal data class AccountCreateDto(
    val name: String,
    val type: String,
    val currency: String,
    @Serializable(with = BigDecimalSerializer::class) val balance: BigDecimal,
    @SerialName("credit_limit") @Serializable(with = BigDecimalSerializer::class)
    val creditLimit: BigDecimal? = null,
    @SerialName("statement_close_day") val statementCloseDay: Int? = null,
    @SerialName("payment_due_day") val paymentDueDay: Int? = null,
    @SerialName("minimum_payment") @Serializable(with = BigDecimalSerializer::class)
    val minimumPayment: BigDecimal? = null,
    @SerialName("card_brand") val cardBrand: String? = null,
    @SerialName("loan_kind") val loanKind: String? = null,
    @SerialName("loan_original_amount") @Serializable(with = BigDecimalSerializer::class)
    val loanOriginalAmount: BigDecimal? = null,
    @SerialName("loan_interest_rate") @Serializable(with = BigDecimalSerializer::class)
    val loanInterestRate: BigDecimal? = null,
    @SerialName("loan_rate_period") val loanRatePeriod: String? = null,
    @SerialName("loan_term_months") val loanTermMonths: Int? = null,
    @SerialName("loan_first_payment_date") val loanFirstPaymentDate: String? = null,
    @SerialName("loan_amortization") val loanAmortization: String? = null,
)

/**
 * `AccountUpdate`. Bank-connected accounts only accept `display_name`, `type` and card fields,
 * so the mapper leaves `name` and `balance` null (omitted) for them.
 */
@Serializable
internal data class AccountUpdateDto(
    val name: String? = null,
    @SerialName("display_name") val displayName: String? = null,
    val type: String? = null,
    @Serializable(with = BigDecimalSerializer::class) val balance: BigDecimal? = null,
    @SerialName("credit_limit") @Serializable(with = BigDecimalSerializer::class)
    val creditLimit: BigDecimal? = null,
    @SerialName("statement_close_day") val statementCloseDay: Int? = null,
    @SerialName("payment_due_day") val paymentDueDay: Int? = null,
    @SerialName("minimum_payment") @Serializable(with = BigDecimalSerializer::class)
    val minimumPayment: BigDecimal? = null,
    @SerialName("card_brand") val cardBrand: String? = null,
    @SerialName("loan_kind") val loanKind: String? = null,
    @SerialName("loan_original_amount") @Serializable(with = BigDecimalSerializer::class)
    val loanOriginalAmount: BigDecimal? = null,
    @SerialName("loan_interest_rate") @Serializable(with = BigDecimalSerializer::class)
    val loanInterestRate: BigDecimal? = null,
    @SerialName("loan_rate_period") val loanRatePeriod: String? = null,
    @SerialName("loan_term_months") val loanTermMonths: Int? = null,
    @SerialName("loan_first_payment_date") val loanFirstPaymentDate: String? = null,
    @SerialName("loan_amortization") val loanAmortization: String? = null,
)

@Serializable
internal data class AccountSummaryDto(
    @SerialName("current_balance") @Serializable(with = BigDecimalSerializer::class)
    val currentBalance: BigDecimal,
    @SerialName("opening_balance") @Serializable(with = BigDecimalSerializer::class)
    val openingBalance: BigDecimal,
    @SerialName("monthly_income") @Serializable(with = BigDecimalSerializer::class)
    val monthlyIncome: BigDecimal,
    @SerialName("monthly_expenses") @Serializable(with = BigDecimalSerializer::class)
    val monthlyExpenses: BigDecimal,
    @SerialName("projected_income") @Serializable(with = BigDecimalSerializer::class)
    val projectedIncome: BigDecimal = BigDecimal.ZERO,
    @SerialName("projected_expenses") @Serializable(with = BigDecimalSerializer::class)
    val projectedExpenses: BigDecimal = BigDecimal.ZERO,
)

@Serializable
internal data class CreditCardBillDto(
    val id: String,
    @SerialName("due_date") val dueDate: String,
    @SerialName("total_amount") @Serializable(with = BigDecimalSerializer::class)
    val totalAmount: BigDecimal,
    val currency: String,
    @SerialName("minimum_payment") @Serializable(with = BigDecimalSerializer::class)
    val minimumPayment: BigDecimal? = null,
)

@Serializable
internal data class UserDto(
    val preferences: JsonObject? = null,
)

@Serializable
internal data class ErrorDto(
    val detail: JsonElement? = null,
)

/** `LoanScheduleRead` (Securo 0.17). */
@Serializable
data class LoanScheduleDto(
    val currency: String,
    @SerialName("current_debt") @Serializable(with = BigDecimalSerializer::class) val currentDebt: BigDecimal = BigDecimal.ZERO,
    val configured: Boolean = false,
    @SerialName("monthly_payment") @Serializable(with = BigDecimalSerializer::class) val monthlyPayment: BigDecimal? = null,
    @SerialName("remaining_payments") val remainingPayments: Int? = null,
    @SerialName("next_payment") val nextPayment: LoanInstallmentDto? = null,
    @SerialName("ahead_by") @Serializable(with = BigDecimalSerializer::class) val aheadBy: BigDecimal? = null,
    @SerialName("payoff_date") val payoffDate: String? = null,
    @SerialName("projected_payoff_date") val projectedPayoffDate: String? = null,
    @SerialName("paid_off") val paidOff: Boolean = false,
)

@Serializable
data class LoanInstallmentDto(
    @SerialName("due_date") val dueDate: String,
    @Serializable(with = BigDecimalSerializer::class) val payment: BigDecimal,
    @Serializable(with = BigDecimalSerializer::class) val interest: BigDecimal,
    @Serializable(with = BigDecimalSerializer::class) val principal: BigDecimal,
)

@Serializable
data class LoanBalanceDto(
    @Serializable(with = BigDecimalSerializer::class) val balance: BigDecimal,
    val date: String,
    val description: String,
    @SerialName("category_id") val categoryId: String? = null,
)

@Serializable
data class LoanBalanceAdjustmentDto(
    /** The lender's balance minus the ledger's on that date: positive when the debt grew. */
    @Serializable(with = BigDecimalSerializer::class) val adjustment: BigDecimal,
    @SerialName("current_debt") @Serializable(with = BigDecimalSerializer::class) val currentDebt: BigDecimal,
    @SerialName("transaction_id") val transactionId: String? = null,
)
