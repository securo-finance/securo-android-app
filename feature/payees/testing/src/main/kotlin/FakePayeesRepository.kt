package com.usesecuro.feature.payees.testing

import com.usesecuro.feature.payees.repositoryapi.MergeResult
import com.usesecuro.feature.payees.repositoryapi.Payee
import com.usesecuro.feature.payees.repositoryapi.PayeeDraft
import com.usesecuro.feature.payees.repositoryapi.PayeeSummary
import com.usesecuro.feature.payees.repositoryapi.PayeeTransaction
import com.usesecuro.feature.payees.repositoryapi.PayeeType
import com.usesecuro.feature.payees.repositoryapi.PayeesError
import com.usesecuro.feature.payees.repositoryapi.PayeesRepository
import com.usesecuro.feature.payees.repositoryapi.PayeesResult
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import java.math.BigDecimal

/** Test double for [PayeesRepository]. */
class FakePayeesRepository : PayeesRepository {
    val payees = MutableStateFlow<List<Payee>>(emptyList())
    var nextFailure: PayeesResult.Failure? = null
    val created = mutableListOf<PayeeDraft>()
    val updated = mutableListOf<Pair<String, PayeeDraft>>()
    val merges = mutableListOf<Pair<String, List<String>>>()
    val deletions = mutableListOf<List<String>>()

    override fun observePayees(): Flow<List<Payee>> = payees

    override fun observePayee(id: String): Flow<Payee?> = payees.map { all -> all.firstOrNull { it.id == id } }

    override suspend fun refresh(): PayeesError? = nextFailure?.error

    private fun <T> result(value: T): PayeesResult<T> = nextFailure ?: PayeesResult.Success(value)

    override suspend fun create(draft: PayeeDraft): PayeesResult<String> {
        created += draft
        return result("new-${created.size}")
    }

    override suspend fun update(id: String, draft: PayeeDraft): PayeesResult<Unit> {
        updated += id to draft
        return result(Unit)
    }

    override suspend fun setFavorite(id: String, favorite: Boolean): PayeesResult<Unit> {
        payees.value = payees.value.map { if (it.id == id) it.copy(isFavorite = favorite) else it }
        return result(Unit)
    }

    override suspend fun delete(ids: List<String>): PayeesResult<Int> {
        deletions += ids
        return result(ids.size).also { if (it is PayeesResult.Success) payees.value = payees.value.filterNot { p -> p.id in ids } }
    }

    override suspend fun merge(targetId: String, sourceIds: List<String>): PayeesResult<MergeResult> {
        merges += targetId to sourceIds
        return result(MergeResult(sourceIds.size, 7))
    }

    override suspend fun summary(id: String): PayeesResult<PayeeSummary> =
        result(PayeeSummary(BigDecimal("120.00"), BigDecimal.ZERO, 3, null, null, null))

    override suspend fun recentTransactions(id: String, limit: Int): PayeesResult<List<PayeeTransaction>> = result(emptyList())

    companion object {
        fun payee(
            id: String,
            name: String = id,
            count: Int = 0,
            type: PayeeType? = null,
            favorite: Boolean = false,
        ) = Payee(id, name, type, "manual", favorite, null, null, null, null, null, emptyList(), count)
    }
}
