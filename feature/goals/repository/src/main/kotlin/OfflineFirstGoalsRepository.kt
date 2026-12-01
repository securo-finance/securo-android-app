package com.usesecuro.feature.goals.repository

import com.usesecuro.feature.goals.repositoryapi.GoalHistory
import com.usesecuro.feature.goals.data.remote.HistorySource
import com.usesecuro.core.syncapi.SyncStatus
import com.usesecuro.core.common.unit.RATIO_SCALE
import com.usesecuro.core.model.CurrencyCode
import com.usesecuro.core.model.Money
import com.usesecuro.core.model.SessionState
import com.usesecuro.core.model.SyncState
import com.usesecuro.core.session.SessionManager
import com.usesecuro.core.syncapi.SyncRequester
import com.usesecuro.core.syncapi.Syncable
import com.usesecuro.feature.accounts.repositoryapi.AccountsRepository
import com.usesecuro.feature.goals.data.local.GoalDao
import com.usesecuro.feature.goals.data.local.GoalEntity
import com.usesecuro.feature.goals.data.remote.GoalsRemoteDataSource
import com.usesecuro.feature.goals.repositoryapi.Goal
import com.usesecuro.feature.goals.repositoryapi.GoalDraft
import com.usesecuro.feature.goals.repositoryapi.GoalPace
import com.usesecuro.feature.goals.repositoryapi.GoalStatus
import com.usesecuro.feature.goals.repositoryapi.GoalTracking
import com.usesecuro.feature.goals.repositoryapi.GoalsError
import com.usesecuro.feature.goals.repositoryapi.GoalsRepository
import com.usesecuro.feature.goals.repositoryapi.GoalsResult
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.datetime.LocalDate
import java.math.BigDecimal
import java.math.RoundingMode
import java.time.Instant
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Offline-first goals. Securo computes tracked amounts, monthly contributions and the pace; the app
 * caches goals, queues changes and shows progress from the amounts it has.
 */
@Singleton
internal class OfflineFirstGoalsRepository @Inject constructor(
    private val dao: GoalDao,
    private val remote: GoalsRemoteDataSource,
    private val accountsRepository: AccountsRepository,
    private val syncRequester: SyncRequester,
    private val sessionManager: SessionManager,
    /** Counts each refresh as sync activity, so a workspace switch waits for it. */
    private val activity: SyncStatus,
) : GoalsRepository, Syncable {

    private val syncMutex = Mutex()

    override fun observeAll(): Flow<List<Goal>> = combine(dao.observeVisible(), accountsRepository.observeAccounts()) { rows, accounts ->
        val names = accounts.associate { it.id to it.name }
        rows.map { it.toModel(names) }
    }

    override fun observe(id: String): Flow<Goal?> = combine(dao.observe(id), accountsRepository.observeAccounts()) { row, accounts ->
        row?.toModel(accounts.associate { it.id to it.name })
    }

    override suspend fun refresh(): GoalsResult<Unit> = activity.track { syncMutex.withLock { pushThenPull() } }

    override suspend fun sync(): Boolean {
        if (sessionManager.state.value != SessionState.SignedIn) return true
        return refresh() is GoalsResult.Success
    }

    override suspend fun pushChanges(): Boolean {
        if (sessionManager.state.value != SessionState.SignedIn) return true
        return syncMutex.withLock { pushPending() == null }
    }

    override suspend fun create(draft: GoalDraft): GoalsResult<String> {
        val row = GoalEntity(
            id = GoalEntity.LOCAL_ID_PREFIX + UUID.randomUUID(),
            name = draft.name.trim(),
            targetAmount = BigDecimal.ZERO,
            currentAmount = BigDecimal.ZERO,
            currency = draft.currency.value,
            targetDate = null,
            trackingType = GoalTracking.MANUAL.wireName,
            accountId = null,
            assetId = null,
            assetGroupId = null,
            status = GoalStatus.ACTIVE.wireName,
            icon = null,
            color = null,
            position = 0,
            createdAt = Instant.now().toString(),
            monthlyContribution = null,
            onTrack = null,
            accountName = null,
            assetName = null,
            assetGroupName = null,
            syncState = SyncState.PENDING_CREATE,
        ).withDraft(draft)
        dao.upsert(row)
        syncRequester.requestSync()
        return GoalsResult.Success(row.id)
    }

    override suspend fun update(id: String, draft: GoalDraft): GoalsResult<Unit> {
        val row = dao.get(id) ?: return GoalsResult.Failure(GoalsError.NOT_FOUND)
        dao.upsert(row.withDraft(draft).pending())
        syncRequester.requestSync()
        return GoalsResult.Success(Unit)
    }

    override suspend fun setStatus(id: String, status: GoalStatus) {
        val row = dao.get(id) ?: return
        dao.upsert(row.copy(status = status.wireName).pending())
        syncRequester.requestSync()
    }

    override suspend fun delete(id: String) {
        val row = dao.get(id) ?: return
        if (row.isLocalOnly) {
            dao.delete(id)
        } else {
            dao.upsert(row.copy(syncState = SyncState.PENDING_DELETE, syncError = null))
            syncRequester.requestSync()
        }
    }

    override suspend fun history(goal: Goal, today: LocalDate): GoalsResult<GoalHistory> =
        remote.history(
            HistorySource(goal.id, goal.tracking, goal.accountId, goal.assetId, goal.assetGroupId, goal.target.currency.value),
            today,
        )

    override suspend fun discardLocalChanges(id: String) {
        val row = dao.get(id) ?: return
        if (row.isLocalOnly) {
            dao.delete(id)
        } else {
            dao.upsert(row.copy(syncState = SyncState.SYNCED, syncError = null))
            refresh()
        }
    }

    private fun GoalEntity.pending() =
        copy(syncState = if (syncState == SyncState.PENDING_CREATE) SyncState.PENDING_CREATE else SyncState.PENDING_UPDATE, syncError = null)

    private suspend fun pushPending(): GoalsResult.Failure? {
        for (row in dao.pending()) {
            val result: GoalsResult<*> = when (row.syncState) {
                SyncState.PENDING_CREATE -> remote.create(row).also { created ->
                    if (created is GoalsResult.Success) dao.replace(row.id, created.value)
                }
                SyncState.PENDING_UPDATE -> remote.update(row).also { updated ->
                    if (updated is GoalsResult.Success) dao.upsert(updated.value)
                }
                SyncState.PENDING_DELETE -> remote.delete(row.id).also { deleted ->
                    if (deleted is GoalsResult.Success) dao.delete(row.id)
                }
                SyncState.SYNCED, SyncState.CONFLICT -> continue
            }
            if (result !is GoalsResult.Failure) continue
            when (result.error) {
                GoalsError.OFFLINE, GoalsError.UNTRUSTED_CERTIFICATE, GoalsError.SERVER_ERROR -> return result
                GoalsError.NOT_FOUND -> dao.delete(row.id)
                GoalsError.REJECTED, GoalsError.READ_ONLY ->
                    dao.upsert(row.copy(syncState = SyncState.CONFLICT, syncError = result.message ?: result.error.name))
            }
        }
        return null
    }

    private suspend fun pushThenPull(): GoalsResult<Unit> {
        pushPending()?.let { return it }
        return when (val server = remote.fetchAll()) {
            is GoalsResult.Failure -> server
            is GoalsResult.Success -> {
                dao.replaceWithServer(server.value)
                GoalsResult.Success(Unit)
            }
        }
    }
}

/** The form's fields; links that don't match the tracking are cleared. */
private fun GoalEntity.withDraft(draft: GoalDraft) = copy(
    name = draft.name.trim(),
    targetAmount = draft.target.abs().setScale(Money.SCALE, RoundingMode.HALF_EVEN),
    currentAmount = if (draft.tracking == GoalTracking.MANUAL) draft.currentAmount.abs().setScale(Money.SCALE, RoundingMode.HALF_EVEN) else currentAmount,
    currency = draft.currency.value,
    targetDate = draft.targetDate?.toString(),
    trackingType = draft.tracking.wireName,
    accountId = draft.accountId.takeIf { draft.tracking == GoalTracking.ACCOUNT },
    assetId = draft.assetId.takeIf { draft.tracking == GoalTracking.ASSET },
    assetGroupId = draft.assetGroupId.takeIf { draft.tracking == GoalTracking.ASSET_GROUP },
    icon = draft.icon,
    color = draft.color,
)

internal fun GoalEntity.toModel(accountNames: Map<String, String>): Goal {
    val currency = CurrencyCode(currency)
    val tracking = GoalTracking.fromWire(trackingType)
    return Goal(
        id = id,
        name = name,
        target = Money(targetAmount, currency),
        current = Money(currentAmount, currency),
        targetDate = targetDate?.let(LocalDate::parse),
        tracking = tracking,
        accountId = accountId,
        assetId = assetId,
        assetGroupId = assetGroupId,
        linkedName = when (tracking) {
            GoalTracking.ACCOUNT -> accountId?.let(accountNames::get) ?: accountName
            GoalTracking.ASSET -> assetName
            GoalTracking.ASSET_GROUP -> assetGroupName
            GoalTracking.MANUAL, GoalTracking.NET_WORTH -> null
        },
        status = GoalStatus.fromWire(status),
        icon = icon,
        color = color,
        // Securo's formula: saved over target; anything saved against no target is 100%.
        progress = when {
            targetAmount.signum() > 0 -> currentAmount.divide(targetAmount, RATIO_SCALE, RoundingMode.HALF_EVEN).toDouble()
            currentAmount.signum() > 0 -> 1.0
            else -> 0.0
        },
        monthlyContribution = monthlyContribution?.let { Money(it, currency) },
        pace = GoalPace.fromWire(onTrack).takeIf { syncState == SyncState.SYNCED },
        syncState = syncState,
        syncError = syncError,
    )
}
