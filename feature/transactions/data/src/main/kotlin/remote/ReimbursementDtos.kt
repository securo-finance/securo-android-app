package com.usesecuro.feature.transactions.data.remote

import com.usesecuro.core.model.CurrencyCode
import com.usesecuro.core.model.Money
import com.usesecuro.core.network.ISO_DATE_LENGTH
import com.usesecuro.core.network.serialization.BigDecimalSerializer
import com.usesecuro.feature.transactions.repositoryapi.LinkedTransaction
import com.usesecuro.feature.transactions.repositoryapi.ReimbursementAllocation
import com.usesecuro.feature.transactions.repositoryapi.ReimbursementDraft
import com.usesecuro.feature.transactions.repositoryapi.TransactionReimbursements
import com.usesecuro.feature.transactions.repositoryapi.TransactionType
import kotlinx.datetime.LocalDate
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import java.math.BigDecimal
import java.math.RoundingMode

/** `TransactionReimbursementsRead` (Securo 0.24 `schemas/reimbursement.py`). */
@Serializable
internal data class TransactionReimbursementsDto(
    val counterparts: List<ReimbursementAllocationDto> = emptyList(),
    val anchors: List<ReimbursementAllocationDto> = emptyList(),
    @Serializable(with = BigDecimalSerializer::class) val unallocated: BigDecimal = BigDecimal.ZERO,
    @SerialName("over_allocated") val overAllocated: Boolean = false,
    @SerialName("net_amount") @Serializable(with = BigDecimalSerializer::class) val netAmount: BigDecimal? = null,
)

@Serializable
internal data class ReimbursementAllocationDto(
    @SerialName("anchor_id") val anchorId: String,
    @SerialName("counterpart_id") val counterpartId: String,
    @Serializable(with = BigDecimalSerializer::class) val amount: BigDecimal,
    val transaction: LinkedTransactionDto,
)

/** `ReimbursementLinkedTransaction`. */
@Serializable
internal data class LinkedTransactionDto(
    val id: String,
    @SerialName("account_id") val accountId: String,
    val description: String = "",
    val date: String,
    @Serializable(with = BigDecimalSerializer::class) val amount: BigDecimal,
    val currency: String,
    val type: String,
    @Serializable(with = BigDecimalSerializer::class) val unallocated: BigDecimal = BigDecimal.ZERO,
)

/** `ReimbursementAllocationsInput`: every allocation of an anchor, replacing what it had. */
@Serializable
internal data class ReimbursementAllocationsDto(val allocations: List<ReimbursementAllocationInputDto>)

@Serializable
internal data class ReimbursementAllocationInputDto(
    @SerialName("counterpart_id") val counterpartId: String,
    @Serializable(with = BigDecimalSerializer::class) val amount: BigDecimal,
)

internal fun TransactionReimbursementsDto.toModel() = TransactionReimbursements(
    counterparts = counterparts.map { it.toModel() },
    anchors = anchors.map { it.toModel() },
    unallocated = unallocated.cents(),
    overAllocated = overAllocated,
    net = netAmount?.cents(),
)

private fun ReimbursementAllocationDto.toModel() =
    ReimbursementAllocation(anchorId, counterpartId, amount.cents(), transaction.toModel())

internal fun LinkedTransactionDto.toModel() = LinkedTransaction(
    id = id,
    accountId = accountId,
    description = description,
    date = LocalDate.parse(date.take(ISO_DATE_LENGTH)),
    amount = Money(amount.abs().cents(), CurrencyCode(currency)),
    type = TransactionType.fromWire(type),
    unallocated = unallocated.cents(),
)

internal fun List<ReimbursementDraft>.toWrite() =
    ReimbursementAllocationsDto(map { ReimbursementAllocationInputDto(it.counterpartId, it.amount.cents()) })

private fun BigDecimal.cents(): BigDecimal = setScale(Money.SCALE, RoundingMode.HALF_EVEN)
