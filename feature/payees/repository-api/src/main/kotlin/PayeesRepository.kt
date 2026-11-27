package com.usesecuro.feature.payees.repositoryapi

import kotlinx.coroutines.flow.Flow
import kotlinx.datetime.LocalDate
import java.math.BigDecimal

/** A counterparty's legal nature; `null` on a payee means it isn't known. */
enum class PayeeType(val wireName: String) {
    PERSON("person"),
    COMPANY("company"),
    ;

    companion object {
        fun fromWire(value: String?): PayeeType? = entries.firstOrNull { it.wireName == value }
    }
}

/** A fiscal document, e.g. `cpf` / `123.456.789-09`. */
data class TaxId(val kind: String, val value: String)

/** A payee (`PayeeRead`): someone money goes to or comes from. */
data class Payee(
    val id: String,
    val name: String,
    val type: PayeeType?,
    /** `manual`, `sync` or `import`: synced ones come from card descriptors. */
    val source: String,
    val isFavorite: Boolean,
    val notes: String?,
    val email: String?,
    val phone: String?,
    val address: String?,
    val website: String?,
    val taxIds: List<TaxId>,
    val transactionCount: Int,
)

/**
 * What the payee form edits; favorites go through [PayeesRepository.setFavorite]. Contact details
 * and tax IDs set on the web are left as they are.
 */
data class PayeeDraft(
    val name: String,
    val type: PayeeType? = null,
    val notes: String? = null,
)

/** `/payees/{id}/summary`: totals in the primary currency. */
data class PayeeSummary(
    val totalSpent: BigDecimal,
    val totalReceived: BigDecimal,
    val transactionCount: Int,
    val mostCommonCategoryId: String?,
    val mostCommonCategoryName: String?,
    val lastTransactionDate: LocalDate?,
)

/** One of a payee's latest transactions. */
data class PayeeTransaction(
    val id: String,
    val date: LocalDate,
    val description: String,
    /** Positive; [isIncome] gives the direction. */
    val amount: BigDecimal,
    val currency: String,
    val isIncome: Boolean,
    val categoryId: String?,
)

data class MergeResult(val merged: Int, val transactionsReassigned: Int)

enum class PayeesError {
    OFFLINE,
    UNTRUSTED_CERTIFICATE,
    SERVER_ERROR,
    READ_ONLY,

    /** It has invoices: Securo keeps it (merge it into another one instead). */
    HAS_INVOICES,

    /** Another payee already has this name (Securo's `duplicate_payee_name`). */
    DUPLICATE_NAME,
    REJECTED,
    NOT_FOUND,
}

sealed interface PayeesResult<out T> {
    data class Success<T>(val value: T) : PayeesResult<T>

    data class Failure(val error: PayeesError, val message: String? = null) : PayeesResult<Nothing>
}

/**
 * Bridge to the payees feature. The list is cached for offline reading; changes go to the server
 * right away (transactions and invoices reference payees by id), then the cache follows.
 */
interface PayeesRepository {
    /** Every payee, by name. */
    fun observePayees(): Flow<List<Payee>>

    fun observePayee(id: String): Flow<Payee?>

    /** `null` on success. */
    suspend fun refresh(): PayeesError?

    suspend fun create(draft: PayeeDraft): PayeesResult<String>

    suspend fun update(id: String, draft: PayeeDraft): PayeesResult<Unit>

    suspend fun setFavorite(id: String, favorite: Boolean): PayeesResult<Unit>

    suspend fun delete(ids: List<String>): PayeesResult<Int>

    /** Moves every transaction of [sourceIds] to [targetId] and removes the sources. */
    suspend fun merge(targetId: String, sourceIds: List<String>): PayeesResult<MergeResult>

    suspend fun summary(id: String): PayeesResult<PayeeSummary>

    /** The latest [limit] transactions (online). */
    suspend fun recentTransactions(id: String, limit: Int = 5): PayeesResult<List<PayeeTransaction>>
}
