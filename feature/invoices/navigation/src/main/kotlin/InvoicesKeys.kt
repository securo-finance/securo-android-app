package com.usesecuro.feature.invoices.navigation

import androidx.navigation3.runtime.NavKey
import kotlinx.serialization.Serializable

/** Opens the invoices list (business workspaces: Securo's `invoices` module). */
@Serializable
data object InvoicesKey : NavKey

/** Opens one invoice: its totals, lines, installments and payments, with its PDF. */
@Serializable
data class InvoiceDetailKey(val invoiceId: String) : NavKey

/**
 * Opens the invoice form: a new invoice when [invoiceId] is `null` (a bill to pay when [payable],
 * else one to collect), or an existing one (a draft in full, an issued one's notes only).
 */
@Serializable
data class InvoiceEditorKey(val invoiceId: String? = null, val payable: Boolean = false) : NavKey

/** Records a payment against an open invoice: one of the server's transactions, and how much of it. */
@Serializable
data class RecordPaymentKey(val invoiceId: String) : NavKey

/** Records a deduction (tax withheld, a fee...) against an open invoice. */
@Serializable
data class RecordDeductionKey(val invoiceId: String) : NavKey

/** The workspace's invoicing settings: behaviour, numbering, what documents show, issuer and logo. */
@Serializable
data object InvoiceSettingsKey : NavKey

/** The recurring agreements: what bills each period, with their monthly totals. */
@Serializable
data object InvoiceSchedulesKey : NavKey

/** One recurring agreement: its prices over time, its invoices and what may be done next. */
@Serializable
data class InvoiceScheduleDetailKey(val scheduleId: String) : NavKey

/** The agreement form: a new one with its first price when [scheduleId] is `null`, else its own fields. */
@Serializable
data class InvoiceScheduleEditorKey(val scheduleId: String? = null) : NavKey

/** A price term of an agreement: a new one (a raise) when [termId] is `null`. */
@Serializable
data class ScheduleTermEditorKey(val scheduleId: String, val termId: String? = null) : NavKey

/** Turns an issued invoice into a period of a new agreement that repeats it. */
@Serializable
data class MakeRecurringKey(val invoiceId: String) : NavKey

/** The product catalog the invoice lines pick from. */
@Serializable
data object ProductsKey : NavKey

/** The product form: a new product when [productId] is `null`. */
@Serializable
data class ProductEditorKey(val productId: String? = null) : NavKey
