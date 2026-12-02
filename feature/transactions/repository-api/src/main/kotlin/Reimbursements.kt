package com.usesecuro.feature.transactions.repositoryapi

import com.usesecuro.core.model.Money
import kotlinx.datetime.LocalDate
import java.math.BigDecimal

/**
 * Securo 0.24: a transaction's reimbursement links, from its own side
 * (`/api/transactions/{id}/reimbursements`). An anchor lists the rows paying it back in
 * [counterparts]; a counterpart lists what it pays back in [anchors]. A row is never both.
 */
data class TransactionReimbursements(
    val counterparts: List<ReimbursementAllocation>,
    val anchors: List<ReimbursementAllocation>,
    /** For a counterpart: its amount less everything linked out of it, in its own currency. */
    val unallocated: BigDecimal,
    /** A counterpart the bank lowered after it was linked: reports scale its links down to fit. */
    val overAllocated: Boolean,
    /** For an anchor: its amount less what is paid back, signed with its direction; `null` without a rate. */
    val net: BigDecimal?,
)

/** One counterpart paying back part of one anchor: [amount] is in the counterpart's currency. */
data class ReimbursementAllocation(
    val anchorId: String,
    val counterpartId: String,
    val amount: BigDecimal,
    /** The row on the other side. */
    val transaction: LinkedTransaction,
)

/** A row on the other side of a link, or one that could be linked: enough to name it. */
data class LinkedTransaction(
    val id: String,
    val accountId: String,
    val description: String,
    val date: LocalDate,
    /** Positive; [type] gives the direction. */
    val amount: Money,
    val type: TransactionType,
    /** What is left of it once its own links are taken off, in its currency. */
    val unallocated: BigDecimal,
)

/** One counterpart and the part of it that goes to the anchor, as saved. */
data class ReimbursementDraft(val counterpartId: String, val amount: BigDecimal)

/** Which rows to look for: those paying a row back, or those a row pays back. */
enum class ReimbursementSide(val wireName: String) {
    COUNTERPARTS("counterparts"),
    ANCHORS("anchors"),
}
