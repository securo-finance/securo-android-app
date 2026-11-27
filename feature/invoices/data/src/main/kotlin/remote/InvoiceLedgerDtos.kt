package com.usesecuro.feature.invoices.data.remote

import com.usesecuro.core.network.serialization.BigDecimalSerializer
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import java.math.BigDecimal

/** Part of a transaction already recorded against an invoice (`TransactionRead.invoice_links`). */
@Serializable
data class InvoiceLinkDto(
    @SerialName("invoice_id") val invoiceId: String,
    @Serializable(with = BigDecimalSerializer::class) val amount: BigDecimal = BigDecimal.ZERO,
)

/** Only what recording a payment needs from Securo's `TransactionRead`. */
@Serializable
data class CandidateDto(
    val id: String,
    val description: String? = null,
    val date: String,
    @Serializable(with = BigDecimalSerializer::class) val amount: BigDecimal,
    val currency: String? = null,
    @SerialName("invoice_links") val invoiceLinks: List<InvoiceLinkDto> = emptyList(),
)

@Serializable
data class CandidatePageDto(val items: List<CandidateDto> = emptyList())

/** `AllocationCreate`: the amount is always sent (the form shows the default it would take). */
@Serializable
data class AllocationCreateDto(
    @SerialName("transaction_id") val transactionId: String,
    @Serializable(with = BigDecimalSerializer::class) val amount: BigDecimal,
)

/** `DeductionCreate`; `null`s are left out. */
@Serializable
data class DeductionCreateDto(
    val kind: String,
    @Serializable(with = BigDecimalSerializer::class) val amount: BigDecimal,
    @SerialName("tax_kind") val taxKind: String?,
    val note: String?,
    @SerialName("transaction_id") val transactionId: String?,
)

/** `InvoiceAttachmentRead`. */
@Serializable
data class InvoiceAttachmentDto(
    val id: String,
    val kind: String = "other",
    @SerialName("is_primary") val isPrimary: Boolean = false,
    @SerialName("document_number") val documentNumber: String? = null,
    @SerialName("issued_at") val issuedAt: String? = null,
    val filename: String = "",
    @SerialName("content_type") val contentType: String = "",
    val size: Long = 0,
    @SerialName("created_at") val createdAt: String? = null,
    val source: String? = null,
)

@Serializable
data class IssuerTaxIdDto(val kind: String, val value: String)

@Serializable
data class IssuerProfileDto(
    @SerialName("legal_name") val legalName: String? = null,
    val address: String? = null,
    @SerialName("tax_jurisdiction") val taxJurisdiction: String? = null,
    @SerialName("tax_ids") val taxIds: List<IssuerTaxIdDto> = emptyList(),
)
