package com.usesecuro.feature.invoices.repositoryapi

import kotlinx.datetime.LocalDate
import java.math.BigDecimal

/** Why part of a balance was closed without money (Securo's `DEDUCTION_KINDS`). */
enum class DeductionKind(val wireName: String) {
    WITHHOLDING_TAX("withholding_tax"),
    GATEWAY_FEE("gateway_fee"),
    FX_DIFFERENCE("fx_difference"),
    OTHER("other"),
    ;

    companion object {
        fun fromWire(value: String?): DeductionKind = entries.firstOrNull { it.wireName == value } ?: OTHER
    }
}

/** A deduction to record; [transactionId] ties it to the payment it came with. */
data class DeductionInput(
    val kind: DeductionKind,
    val amount: BigDecimal,
    /** Which tax was withheld (`irrf`, `iss`...); only for [DeductionKind.WITHHOLDING_TAX]. */
    val taxKind: String? = null,
    val note: String? = null,
    val transactionId: String? = null,
)

/** Part of a transaction already recorded against an invoice. */
data class InvoiceLink(val invoiceId: String, val amount: BigDecimal)

/**
 * A transaction that might pay an invoice, as Securo lists it (`/api/transactions`): the server's
 * id, which an allocation needs, and the invoices it already went to.
 */
data class PaymentCandidate(
    val transactionId: String,
    val description: String,
    val date: LocalDate,
    /** How much moved, without its sign. */
    val amount: BigDecimal,
    /** `null` when Securo didn't say (it then counts as the invoice's). */
    val currency: String?,
    val links: List<InvoiceLink> = emptyList(),
) {
    /** What's left of it for other invoices. */
    val available: BigDecimal get() = links.fold(amount) { left, link -> left - link.amount }
}

/** What a filed document proves (Securo's attachment kinds). */
enum class InvoiceAttachmentKind(val wireName: String) {
    BILL("bill"),
    FISCAL("fiscal"),
    RECEIPT("receipt"),
    CONTRACT("contract"),
    OTHER("other"),
    ;

    companion object {
        fun fromWire(value: String?): InvoiceAttachmentKind = entries.firstOrNull { it.wireName == value } ?: OTHER
    }
}

/** A file kept with an invoice on Securo. */
data class InvoiceAttachment(
    val id: String,
    val kind: InvoiceAttachmentKind,
    /** The file that *is* the invoice: Securo's `/pdf` serves it instead of its own render. */
    val isPrimary: Boolean,
    val documentNumber: String?,
    val issuedOn: LocalDate?,
    /** As Securo stored it; made safe before it's shown or suggested. */
    val filename: String,
    val contentType: String,
    /** Bytes. */
    val size: Long,
    val createdOn: LocalDate?,
    /** The system that filed it; `null` when a person uploaded it. */
    val source: String? = null,
)

/** A document's details, sent on upload and on edit (a blank number or no date clears them). */
data class AttachmentDetails(
    val kind: InvoiceAttachmentKind = InvoiceAttachmentKind.OTHER,
    val isPrimary: Boolean = false,
    val documentNumber: String? = null,
    val issuedOn: LocalDate? = null,
)

/** Securo's presets: picking one refills the three behaviour fields with these. */
enum class InvoicePreset(val wireName: String, val documentRequired: Boolean, val issuesOnCreate: Boolean, val taxFields: TaxFields) {
    /** Invoices as reminders of money owed: issued at once, no tax fields. */
    TRACKING("tracking", documentRequired = false, issuesOnCreate = true, taxFields = TaxFields.HIDDEN),

    /** Formal documents: drafts first, line items required, optional tax rates. */
    DOCUMENT("document", documentRequired = true, issuesOnCreate = false, taxFields = TaxFields.OPTIONAL),
    ;

    companion object {
        fun fromWire(value: String?): InvoicePreset = entries.firstOrNull { it.wireName == value } ?: TRACKING
    }
}

/** Every editable setting, sent whole: a `null` text clears it on the server. */
data class InvoiceSettingsUpdate(
    val preset: InvoicePreset,
    val documentRequired: Boolean,
    val issuesOnCreate: Boolean,
    val taxFields: TaxFields,
    val paymentTermsDays: Int,
    val numberPrefix: String?,
    val series: String?,
    val issuerDisplayName: String?,
    val footerNote: String?,
    val paymentDetails: String?,
    val accentColor: String?,
)

/** A tax registration of the workspace: Securo's kind (`cnpj`, `vat`, `ein`...) and its number. */
data class IssuerTaxId(val kind: String, val value: String)

/** The workspace describing itself on documents (`/api/invoices/issuer`). */
data class IssuerProfile(
    val legalName: String?,
    val address: String?,
    /** The country whose rules apply; set on the web, read only here. */
    val taxJurisdiction: String? = null,
    val taxIds: List<IssuerTaxId> = emptyList(),
)

/** Securo's limits for issuer fields and settings texts. */
object InvoiceSettingsLimits {
    const val MAX_PAYMENT_TERMS_DAYS = 365
    const val PREFIX_LENGTH = 20
    const val SERIES_LENGTH = 20
    const val DISPLAY_NAME_LENGTH = 255
    const val LEGAL_NAME_LENGTH = 255
    const val ADDRESS_LENGTH = 500
    const val TAX_ID_LENGTH = 120
    const val TAX_KIND_LENGTH = 30
    const val NOTE_LENGTH = 500
    const val DOCUMENT_NUMBER_LENGTH = 120
}

/** Largest logo the app sends: the server's proxy refuses bodies over 15 MB. */
const val LOGO_UPLOAD_LIMIT_BYTES: Long = 15L * 1024 * 1024

/** Largest logo the app reads back: Securo stores it as a PNG of at most 600 pixels a side. */
const val LOGO_DOWNLOAD_LIMIT_BYTES: Long = 5L * 1024 * 1024
