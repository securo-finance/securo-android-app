package com.usesecuro.feature.transactions.data.remote

import com.usesecuro.core.model.CurrencyCode
import com.usesecuro.core.model.Money
import com.usesecuro.core.network.serialization.BigDecimalSerializer
import com.usesecuro.feature.transactions.repositoryapi.LoanPart
import com.usesecuro.feature.transactions.repositoryapi.LoanPartDraft
import com.usesecuro.feature.transactions.repositoryapi.LoanPayment
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import java.math.BigDecimal
import java.math.RoundingMode

@Serializable
internal data class LoanPaymentDto(
    @SerialName("payment_amount") @Serializable(with = BigDecimalSerializer::class) val paymentAmount: BigDecimal,
    val currency: String,
    val allocations: List<LoanAllocationDto> = emptyList(),
)

@Serializable
internal data class LoanAllocationDto(
    @SerialName("loan_account_id") val loanAccountId: String,
    @SerialName("loan_name") val loanName: String,
    @SerialName("principal_amount") @Serializable(with = BigDecimalSerializer::class) val principal: BigDecimal,
    @SerialName("interest_amount") @Serializable(with = BigDecimalSerializer::class) val interest: BigDecimal,
    @SerialName("bank_managed") val bankManaged: Boolean = false,
    val historical: Boolean = false,
)

@Serializable
internal data class LoanPaymentWriteDto(val allocations: List<LoanAllocationWriteDto>)

@Serializable
internal data class LoanAllocationWriteDto(
    @SerialName("loan_account_id") val loanAccountId: String,
    @SerialName("principal_amount") @Serializable(with = BigDecimalSerializer::class) val principal: BigDecimal,
    @SerialName("interest_amount") @Serializable(with = BigDecimalSerializer::class) val interest: BigDecimal,
)

internal fun LoanPaymentDto.toModel(): LoanPayment {
    val currency = CurrencyCode(currency)
    fun money(amount: BigDecimal) = Money(amount.setScale(Money.SCALE, RoundingMode.HALF_EVEN), currency)
    return LoanPayment(
        payment = money(paymentAmount),
        parts = allocations.map {
            LoanPart(it.loanAccountId, it.loanName, money(it.principal), money(it.interest), it.bankManaged, it.historical)
        },
    )
}

internal fun List<LoanPartDraft>.toWrite() = LoanPaymentWriteDto(
    map {
        LoanAllocationWriteDto(
            it.loanAccountId,
            it.principal.setScale(Money.SCALE, RoundingMode.HALF_EVEN),
            it.interest.setScale(Money.SCALE, RoundingMode.HALF_EVEN),
        )
    },
)
