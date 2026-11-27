package com.usesecuro.feature.invoices.repositoryapi

import kotlinx.datetime.LocalDate
import java.math.BigDecimal

/** Which side of the ledger: money a client owes (receivable) or a supplier's bill (payable). */
enum class InvoiceDirection(val wireName: String) {
    RECEIVABLE("receivable"),
    PAYABLE("payable"),
    ;

    companion object {
        fun fromWire(value: String?): InvoiceDirection = entries.firstOrNull { it.wireName == value } ?: RECEIVABLE
    }
}

/** What the user decided (stored): a draft, issued (open), voided or written off. */
enum class InvoiceStatus(val wireName: String) {
    DRAFT("draft"),
    OPEN("open"),
    VOID("void"),
    UNCOLLECTIBLE("uncollectible"),
    ;

    companion object {
        fun fromWire(value: String?): InvoiceStatus = entries.firstOrNull { it.wireName == value } ?: OPEN
    }
}

/**
 * What an invoice reads as, derived by Securo from its status, payments and due dates. Never
 * computed on the device: two definitions would disagree.
 */
enum class InvoiceState(val wireName: String) {
    DRAFT("draft"),
    OPEN("open"),
    PARTIAL("partial"),
    PAID("paid"),
    OVERDUE("overdue"),
    VOID("void"),
    UNCOLLECTIBLE("uncollectible"),
    ;

    /** Money still expected (the "Open" filter); written-off money isn't. */
    val isOutstanding: Boolean get() = this == OPEN || this == PARTIAL || this == OVERDUE

    companion object {
        fun fromWire(value: String?): InvoiceState = entries.firstOrNull { it.wireName == value } ?: OPEN
    }
}

/** The list's state chips, as Securo's facets count them. */
enum class InvoiceFilter(val wireName: String) {
    ALL("all"),

    /** Open, partly paid or overdue: Securo has no single state for it, so the list is filtered here. */
    OPEN("open"),
    OVERDUE("overdue"),
    PAID("paid"),
    DRAFT("draft"),
    ;

    /** The `state` Securo filters by, or `null` when it can't ([ALL], [OPEN]). */
    val serverState: String? get() = when (this) {
        ALL, OPEN -> null
        else -> wireName
    }

    fun matches(state: InvoiceState): Boolean = when (this) {
        ALL -> true
        OPEN -> state.isOutstanding
        OVERDUE -> state == InvoiceState.OVERDUE
        PAID -> state == InvoiceState.PAID
        DRAFT -> state == InvoiceState.DRAFT
    }
}

/** Whether lines ask for a tax rate (Securo's `tax_fields`). */
enum class TaxFields(val wireName: String) {
    HIDDEN("hidden"),
    OPTIONAL("optional"),
    REQUIRED("required"),
    ;

    companion object {
        fun fromWire(value: String?): TaxFields = entries.firstOrNull { it.wireName == value } ?: HIDDEN
    }
}

/** The workspace's invoicing settings (`/api/invoices/settings`). */
data class InvoiceSettings(
    /** Which preset the three behaviour fields last came from. */
    val preset: InvoicePreset = InvoicePreset.TRACKING,
    /** "Create" issues right away; otherwise new invoices start as drafts. */
    val issuesOnCreate: Boolean = false,
    /** Issuing needs line items (the `document` preset). */
    val documentRequired: Boolean = false,
    val taxFields: TaxFields = TaxFields.HIDDEN,
    /** Days from the issue date to the due date when none is given. */
    val paymentTermsDays: Int = DEFAULT_PAYMENT_TERMS_DAYS,
    /** Put before the number of invoices issued without a recorded prefix. */
    val numberPrefix: String? = null,
    val series: String? = null,
    /** The number the next issued invoice gets (Securo's sequence; read only). */
    val nextNumber: Int = 1,
    /** The current logo, read with [InvoicesRepository.logo]; `null` without one. */
    val logoId: String? = null,
    /** The name printed on documents instead of the workspace's. */
    val issuerDisplayName: String? = null,
    val footerNote: String? = null,
    /** How to pay (an IBAN, a Pix key...), printed on documents. */
    val paymentDetails: String? = null,
    /** `#RRGGBB`, or `null` for Securo's default. */
    val accentColor: String? = null,
) {
    companion object {
        /** Securo's default payment terms. */
        const val DEFAULT_PAYMENT_TERMS_DAYS = 30
    }
}

data class InvoiceLine(
    val id: String,
    val description: String,
    val quantity: BigDecimal,
    val unit: String?,
    val unitPrice: BigDecimal,
    /** Percent; `null` when the line has none. */
    val taxRate: BigDecimal?,
    /** Quantity × unit price, rounded to cents by Securo. */
    val total: BigDecimal,
    /** The catalog product and price it was billed from, kept when a draft is edited. */
    val productId: String? = null,
    val priceId: String? = null,
)

data class InvoiceInstallment(
    val id: String,
    val position: Int,
    val label: String?,
    val dueDate: LocalDate,
    val amount: BigDecimal,
    /** How much of it is paid. */
    val settled: BigDecimal,
    val state: InvoiceState,
)

/** Money recorded against the invoice: a transaction, or a credit note. */
data class InvoiceAllocation(
    val id: String,
    val amount: BigDecimal,
    /** "manual", or the matching rule that linked it. */
    val method: String,
    /** Epoch milliseconds; 0 when unknown. */
    val allocatedAt: Long,
    val transactionDescription: String?,
    val transactionDate: LocalDate?,
    /** The transaction that paid it; `null` for a credit note. */
    val transactionId: String? = null,
)

/** Money that reduced the balance without being paid (withholding tax, a gateway fee, ...). */
data class InvoiceDeduction(
    val id: String,
    /** `withholding_tax`, `gateway_fee`, `fx_difference` or `other` ([DeductionKind]). */
    val kind: String,
    val amount: BigDecimal,
    val taxKind: String?,
    val note: String?,
    /** Epoch milliseconds; 0 when unknown. */
    val deductedAt: Long,
)

/** An invoice as Securo reads it (`InvoiceRead`), with its derived [state] and [balance]. */
data class Invoice(
    val id: String,
    val payeeId: String?,
    val payeeName: String?,
    val direction: InvoiceDirection,
    /** Issued elsewhere and recorded here (a supplier's bill): named by [externalNumber]. */
    val isImported: Boolean,
    /** Securo's sequence number, given when issued; `null` for drafts. */
    val number: Int?,
    val series: String?,
    val externalNumber: String?,
    /**
     * The prefix frozen when it was issued: `""` when it had none, `null` when nothing was frozen
     * (then the workspace's current prefix applies).
     */
    val issuedPrefix: String?,
    val status: InvoiceStatus,
    val state: InvoiceState,
    val issueDate: LocalDate,
    val dueDate: LocalDate,
    /** ISO code. */
    val currency: String,
    val subtotal: BigDecimal,
    val discount: BigDecimal,
    val taxTotal: BigDecimal,
    val total: BigDecimal,
    val amountPaid: BigDecimal,
    val amountDeducted: BigDecimal,
    val balance: BigDecimal,
    val daysOverdue: Int,
    /** The first due date not fully paid (an installment's, when it has some). */
    val nextDueDate: LocalDate?,
    val notes: String?,
    val internalNotes: String?,
    /** The public link, when one was made: the server's address plus `/i/<token>`. */
    val shareUrl: String?,
    /** The recurring agreement it answers a period of. */
    val scheduleName: String?,
    val lines: List<InvoiceLine> = emptyList(),
    val installments: List<InvoiceInstallment> = emptyList(),
    val allocations: List<InvoiceAllocation> = emptyList(),
    val deductions: List<InvoiceDeduction> = emptyList(),
    val scheduleId: String? = null,
    /** Which period of [scheduleId] it bills, from its first day to its last. */
    val periodStart: LocalDate? = null,
    val periodEnd: LocalDate? = null,
) {
    /**
     * The number as people read it, like the web: an imported bill's own number; ours, the prefix
     * it was issued with (else [settingsPrefix]) and the sequence; `null` for a draft.
     */
    fun displayNumber(settingsPrefix: String?): String? {
        if (isImported) return externalNumber?.takeIf { it.isNotBlank() }
        val sequence = number ?: return null
        return (issuedPrefix ?: settingsPrefix.orEmpty()) + sequence
    }

    val isDraft: Boolean get() = status == InvoiceStatus.DRAFT
}

/** Aging of what's still owed, by days past due. */
data class AgingBuckets(
    val current: BigDecimal,
    val days1To30: BigDecimal,
    val days31To60: BigDecimal,
    val days61To90: BigDecimal,
    val over90: BigDecimal,
)

/** `/summary`: issued invoices still owed. Securo adds amounts up across currencies. */
data class InvoiceSummary(
    val outstanding: BigDecimal,
    val overdueAmount: BigDecimal,
    val overdueCount: Int,
    val receivedThisMonth: BigDecimal,
    val buckets: AgingBuckets,
)

/** `/facets`: the years with invoices (newest first) and how many each chip would list. */
data class InvoiceFacets(val years: List<Int>, val counts: Map<InvoiceFilter, Int>)

/** One page of the list: the invoices that match, and where the next page starts (`null` at the end). */
data class InvoicePage(val invoices: List<Invoice>, val nextOffset: Int?)

data class InvoiceLineInput(
    val description: String,
    val quantity: BigDecimal,
    val unit: String?,
    val unitPrice: BigDecimal,
    val taxRate: BigDecimal?,
    /** The catalog product (and price) it came from; Securo copies the product's fiscal references to the line. */
    val productId: String? = null,
    val priceId: String? = null,
)

data class InstallmentInput(val dueDate: LocalDate, val amount: BigDecimal, val label: String? = null)

/**
 * A draft's content, sent whole on create and on a draft's edit. With [lines], Securo computes the
 * totals from them; without, [total] is the amount as typed.
 */
data class InvoiceDraft(
    val direction: InvoiceDirection,
    val payeeId: String?,
    /** Always sent: Securo would otherwise take USD. */
    val currency: String,
    val issueDate: LocalDate,
    /** `null`: the issue date plus the payment terms (or the last installment's). */
    val dueDate: LocalDate?,
    val total: BigDecimal?,
    val discount: BigDecimal?,
    val lines: List<InvoiceLineInput>,
    /** `null`: one due date. An empty list on an edit removes the installments. */
    val installments: List<InstallmentInput>?,
    val notes: String?,
    val internalNotes: String?,
)

/** A status change. */
enum class InvoiceTransition(val path: String) {
    ISSUE("issue"),
    VOID("void"),
    UNCOLLECTIBLE("uncollectible"),
    REOPEN("reopen"),
}

/** Which file of an invoice to download. */
enum class InvoiceDocument {
    /** The invoice itself: Securo's render, or the document filed for it. */
    INVOICE,

    /** The statement of account: what was paid and deducted, and the balance. */
    STATEMENT,
}
