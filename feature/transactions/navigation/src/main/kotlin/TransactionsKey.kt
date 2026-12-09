package com.usesecuro.feature.transactions.navigation

import androidx.navigation3.runtime.NavKey
import kotlinx.serialization.Serializable

/** Opens the transactions of the current month. Other features navigate here with this key. */
@Serializable
data object TransactionsKey : NavKey

/**
 * Opens the transactions of [month] (`YYYY-MM-01`) already filtered, e.g. a drill-down from a
 * report into one category.
 */
@Serializable
data class TransactionsFilterKey(
    val month: String,
    val categoryId: String? = null,
    val accountId: String? = null,
    /** Only flagged transactions: a notification about flags past their reminder date. */
    val flaggedOnly: Boolean = false,
) : NavKey

/**
 * Opens the transaction form: a new one when [transactionId] is `null`, optionally dated [date]
 * (`YYYY-MM-DD`) and on [accountId]. With [duplicateOf], a new one filled from that transaction
 * (amount included, dated today). A new one starts as [kind] (an expense when `null`); editing and
 * duplicating keep the transaction's own kind.
 */
@Serializable
data class TransactionEditorKey(
    val transactionId: String? = null,
    val date: String? = null,
    val accountId: String? = null,
    val duplicateOf: String? = null,
    val kind: TransactionEditorKind? = null,
) : NavKey

/** The kind a new transaction's form starts in, e.g. from a shortcut on Home. */
@Serializable
enum class TransactionEditorKind { EXPENSE, INCOME, TRANSFER }

/** Opens the search over every transaction on the device. */
@Serializable
data object TransactionSearchKey : NavKey

/** Securo 0.23: how the payment [transactionId] divides between a loan's principal and its interest. */
@Serializable
data class LoanPaymentKey(val transactionId: String) : NavKey

/**
 * Securo 0.24: the reimbursement links of [transactionId]: what pays it back, or, with
 * [asReimbursement], what it pays back.
 */
@Serializable
data class ReimbursementsKey(val transactionId: String, val asReimbursement: Boolean = false) : NavKey

/**
 * Opens the search showing only flagged transactions, of every month on the device: a notification
 * about flags past their reminder date, which can be in any month.
 */
@Serializable
data object FlaggedTransactionsKey : NavKey

/**
 * Opens the search showing only transactions with no category yet, of every month on the device:
 * Home's "Needs attention" counts them across every month, as Securo's dashboard does.
 */
@Serializable
data object UncategorizedTransactionsKey : NavKey
