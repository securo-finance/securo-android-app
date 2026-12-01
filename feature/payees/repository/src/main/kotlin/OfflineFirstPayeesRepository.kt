package com.usesecuro.feature.payees.repository

import com.usesecuro.core.model.Money
import kotlinx.coroutines.flow.first
import com.usesecuro.core.syncapi.SyncStatus
import com.usesecuro.core.network.TRANSACTION_TYPE_CREDIT
import com.usesecuro.core.network.ISO_DATE_LENGTH
import com.usesecuro.core.model.SessionState
import com.usesecuro.core.session.SessionManager
import com.usesecuro.core.syncapi.SyncRequester
import com.usesecuro.core.syncapi.Syncable
import com.usesecuro.feature.payees.data.local.PayeeDao
import com.usesecuro.feature.payees.data.local.PayeeEntity
import com.usesecuro.feature.payees.data.remote.PayeeDto
import com.usesecuro.feature.payees.data.remote.PayeesRemoteDataSource
import com.usesecuro.feature.payees.repositoryapi.MergeResult
import com.usesecuro.feature.payees.repositoryapi.Payee
import com.usesecuro.feature.payees.repositoryapi.PayeeDraft
import com.usesecuro.feature.payees.repositoryapi.PayeeSummary
import com.usesecuro.feature.payees.repositoryapi.PayeeTransaction
import com.usesecuro.feature.payees.repositoryapi.PayeeType
import com.usesecuro.feature.payees.repositoryapi.PayeesError
import com.usesecuro.feature.payees.repositoryapi.PayeesRepository
import com.usesecuro.feature.payees.repositoryapi.PayeesResult
import com.usesecuro.feature.payees.repositoryapi.TaxId
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.datetime.LocalDate
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import java.math.RoundingMode
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Cached payees; every change goes to the server first and the cache follows. Merges and deletes
 * also ask for a sync, so transactions pick up their new payee.
 */
@Singleton
internal class OfflineFirstPayeesRepository @Inject constructor(
    private val dao: PayeeDao,
    private val remote: PayeesRemoteDataSource,
    private val syncRequester: SyncRequester,
    private val sessionManager: SessionManager,
    /** Counts each refresh as sync activity, so a workspace switch waits for it. */
    private val activity: SyncStatus,
) : PayeesRepository, Syncable {

    override fun observePayees(): Flow<List<Payee>> =
        dao.observeAll().map { rows -> rows.map { it.toModel() } }

    override fun observePayee(id: String): Flow<Payee?> = dao.observe(id).map { it?.toModel() }

    override suspend fun refresh(): PayeesError? = activity.track {
        when (val result = remote.list()) {
            is PayeesResult.Failure -> result.error
            is PayeesResult.Success -> {
                dao.replaceAll(result.value.map { it.toEntity() })
                null
            }
        }
    }

    override suspend fun sync(): Boolean {
        if (sessionManager.state.value != SessionState.SignedIn) return true
        return refresh() == null
    }

    // Changes are tracked as sync activity: a workspace switch waits, and the answer is cached in
    // the workspace the change was made in.
    override suspend fun create(draft: PayeeDraft): PayeesResult<String> =
        activity.track { remote.create(draft.toJson()).also { cache(it) } }.map { it.id }

    override suspend fun update(id: String, draft: PayeeDraft): PayeesResult<Unit> =
        activity.track { remote.update(id, draft.toJson()).also { cache(it) } }.map { }

    override suspend fun setFavorite(id: String, favorite: Boolean): PayeesResult<Unit> =
        activity.track {
            remote.update(
                id,
                buildJsonObject { put("is_favorite", JsonPrimitive(favorite)) }).also { cache(it) }
        }.map { }

    override suspend fun delete(ids: List<String>): PayeesResult<Int> = activity.track {
        remote.delete(ids).also { result -> if (result is PayeesResult.Success) afterReassigning() }
    }

    override suspend fun merge(
        targetId: String,
        sourceIds: List<String>
    ): PayeesResult<MergeResult> = activity.track {
        remote.merge(targetId, sourceIds.filter { it != targetId }).also { result ->
            if (result is PayeesResult.Success) afterReassigning()
        }
    }.map { MergeResult(it.merged, it.transactionsReassigned) }

    /** Payees disappeared or took others' transactions: refresh them, and sync transactions. */
    private suspend fun afterReassigning() {
        refresh()
        syncRequester.requestSync()
    }

    private suspend fun cache(result: PayeesResult<PayeeDto>) {
        if (result !is PayeesResult.Success) return
        val entity = result.value.toEntity()
        // An update's answer carries no transaction count (it reads as 0): keep the one the
        // device has, or a starred payee showed "0 transactions" until the next refresh.
        val known = dao.observe(entity.id).first()
        dao.upsertAll(listOf(known?.let { entity.copy(transactionCount = it.transactionCount) }
            ?: entity))
    }

    override suspend fun summary(id: String): PayeesResult<PayeeSummary> = remote.summary(id).map {
        PayeeSummary(
            totalSpent = it.totalSpent.abs().setScale(Money.SCALE, RoundingMode.HALF_EVEN),
            totalReceived = it.totalReceived.abs().setScale(Money.SCALE, RoundingMode.HALF_EVEN),
            transactionCount = it.transactionCount,
            mostCommonCategoryId = it.mostCommonCategory?.id,
            mostCommonCategoryName = it.mostCommonCategory?.name,
            lastTransactionDate = it.lastTransactionDate?.take(ISO_DATE_LENGTH)
                ?.let(LocalDate::parse),
        )
    }

    override suspend fun recentTransactions(
        id: String,
        limit: Int
    ): PayeesResult<List<PayeeTransaction>> = remote.transactions(id, limit).map { items ->
        items.map {
            PayeeTransaction(
                id = it.id,
                date = LocalDate.parse(it.date.take(ISO_DATE_LENGTH)),
                description = it.description,
                amount = it.amount.abs().setScale(Money.SCALE, RoundingMode.HALF_EVEN),
                currency = it.currency,
                isIncome = it.type == TRANSACTION_TYPE_CREDIT,
                categoryId = it.categoryId,
            )
        }
    }
}

private inline fun <T, R> PayeesResult<T>.map(transform: (T) -> R): PayeesResult<R> = when (this) {
    is PayeesResult.Failure -> this
    is PayeesResult.Success -> PayeesResult.Success(transform(value))
}

/**
 * Only what the app edits: contact details and tax IDs are left out, so the server keeps whatever
 * the web set (an absent field is left alone; a `null` would clear it).
 */
private fun PayeeDraft.toJson(): JsonObject = buildJsonObject {
    put("name", JsonPrimitive(name.trim()))
    put("type", type?.wireName?.let(::JsonPrimitive) ?: JsonNull)
    put("notes", notes?.trim()?.takeIf { it.isNotEmpty() }?.let(::JsonPrimitive) ?: JsonNull)
}

internal fun PayeeDto.toEntity() = PayeeEntity(
    id = id,
    name = name,
    type = type,
    source = source,
    isFavorite = isFavorite,
    notes = notes,
    email = email,
    phone = phone,
    address = address,
    website = website,
    taxIds = taxIds.joinToString("\n") { "${it.kind}=${it.value}" },
    transactionCount = transactionCount,
)

internal fun PayeeEntity.toModel() = Payee(
    id = id,
    name = name,
    type = PayeeType.fromWire(type),
    source = source,
    isFavorite = isFavorite,
    notes = notes,
    email = email,
    phone = phone,
    address = address,
    website = website,
    taxIds = taxIds.lines().filter { '=' in it }
        .map { TaxId(it.substringBefore('='), it.substringAfter('=')) },
    transactionCount = transactionCount,
)
