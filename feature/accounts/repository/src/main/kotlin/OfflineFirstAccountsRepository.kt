package com.usesecuro.feature.accounts.repository

import com.usesecuro.feature.accounts.repositoryapi.LoanBalanceInput
import com.usesecuro.feature.accounts.repositoryapi.LoanBalanceAdjustment
import com.usesecuro.feature.accounts.repositoryapi.LoanSchedule
import com.usesecuro.core.syncapi.SyncStatus
import com.usesecuro.core.model.CurrencyCode
import com.usesecuro.core.model.DateRange
import com.usesecuro.core.model.SessionState
import com.usesecuro.core.model.SyncState
import com.usesecuro.core.session.SessionManager
import com.usesecuro.core.syncapi.SyncRequester
import com.usesecuro.core.syncapi.Syncable
import com.usesecuro.feature.accounts.data.local.AccountDao
import com.usesecuro.feature.accounts.data.local.AccountEntity
import com.usesecuro.feature.accounts.data.local.AccountsMetaEntity
import com.usesecuro.feature.accounts.data.mapper.applyEdit
import com.usesecuro.feature.accounts.data.mapper.toModel
import com.usesecuro.feature.accounts.data.mapper.toNewEntity
import com.usesecuro.feature.accounts.data.remote.AccountsRemoteDataSource
import com.usesecuro.feature.accounts.repositoryapi.Account
import com.usesecuro.feature.accounts.repositoryapi.AccountDraft
import com.usesecuro.feature.accounts.repositoryapi.AccountSummary
import com.usesecuro.feature.accounts.repositoryapi.AccountsError
import com.usesecuro.feature.accounts.repositoryapi.AccountsRepository
import com.usesecuro.feature.accounts.repositoryapi.AccountsResult
import com.usesecuro.feature.accounts.repositoryapi.CreditCardBill
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Offline-first accounts (spec section 6): the UI reads Room; writes change Room first, mark the
 * row with a pending [SyncState], and ask for a sync. [sync] pushes pending rows, then pulls the
 * server's list, where server-computed values win.
 */
@Singleton
internal class OfflineFirstAccountsRepository @Inject constructor(
    private val dao: AccountDao,
    private val remote: AccountsRemoteDataSource,
    private val syncRequester: SyncRequester,
    private val sessionManager: SessionManager,
    /** Counts each refresh as sync activity, so a workspace switch waits for it. */
    private val activity: SyncStatus,
) : AccountsRepository, Syncable {

    /** One push/pull at a time, so a row is never pushed twice. */
    private val syncMutex = Mutex()

    override val primaryCurrency: Flow<CurrencyCode?> =
        dao.observePrimaryCurrency().map { code -> code?.let(::CurrencyCode) }

    override fun observeAccounts(): Flow<List<Account>> =
        combine(dao.observeVisible(), dao.observePrimaryCurrency()) { rows, primary ->
            rows.map { it.toModel(primary) }
        }

    override fun observeAccount(id: String): Flow<Account?> =
        combine(dao.observe(id), dao.observePrimaryCurrency()) { row, primary ->
            row?.toModel(
                primary
            )
        }

    override suspend fun refresh(): AccountsResult<Unit> =
        activity.track { syncMutex.withLock { pushThenPull() } }

    override suspend fun sync(): Boolean {
        // Nothing to do while signed out or locked: requests would carry no token.
        if (sessionManager.state.value != SessionState.SignedIn) return true
        return refresh() is AccountsResult.Success
    }

    override suspend fun pushChanges(): Boolean {
        if (sessionManager.state.value != SessionState.SignedIn) return true
        return syncMutex.withLock { pushPending() == null }
    }

    override suspend fun create(draft: AccountDraft): String {
        val row = draft.toNewEntity()
        dao.upsert(row)
        syncRequester.requestSync()
        return row.id
    }

    override suspend fun update(id: String, draft: AccountDraft) {
        val row = dao.get(id) ?: return
        dao.upsert(row.applyEdit(draft))
        syncRequester.requestSync()
    }

    override suspend fun delete(id: String) {
        val row = dao.get(id) ?: return
        if (row.isLocalOnly) {
            // Never reached the server: nothing to tell it.
            dao.delete(id)
        } else {
            dao.upsert(row.copy(syncState = SyncState.PENDING_DELETE, syncError = null))
            syncRequester.requestSync()
        }
    }

    override suspend fun discardLocalChanges(id: String) {
        val row = dao.get(id) ?: return
        if (row.isLocalOnly) {
            dao.delete(id)
        } else {
            // Mark as synced so the next pull overwrites it with the server's copy.
            dao.upsert(row.copy(syncState = SyncState.SYNCED, syncError = null))
            refresh()
        }
    }

    override suspend fun close(id: String): AccountsResult<Unit> =
        serverAction(id) { remote.close(id) }

    override suspend fun reopen(id: String): AccountsResult<Unit> =
        serverAction(id) { remote.reopen(id) }

    override suspend fun summary(id: String, range: DateRange): AccountsResult<AccountSummary> {
        val row = dao.get(id) ?: return AccountsResult.Failure(AccountsError.NOT_FOUND)
        if (row.isLocalOnly) return AccountsResult.Failure(AccountsError.OFFLINE)
        return remote.summary(id, row.currency, range)
    }

    override suspend fun loanSchedule(id: String): AccountsResult<LoanSchedule> {
        val row = dao.get(id) ?: return AccountsResult.Failure(AccountsError.NOT_FOUND)
        if (row.isLocalOnly) return AccountsResult.Failure(AccountsError.NOT_FOUND)
        return remote.loanSchedule(id)
    }

    override suspend fun adjustLoanBalance(
        id: String,
        input: LoanBalanceInput,
    ): AccountsResult<LoanBalanceAdjustment> = activity.track {
        val row = dao.get(id) ?: return@track AccountsResult.Failure(AccountsError.NOT_FOUND)
        if (row.syncState != SyncState.SYNCED) {
            // Push the pending create or edit first, so the server knows the loan.
            refresh()
            if (dao.get(id)?.syncState != SyncState.SYNCED) {
                return@track AccountsResult.Failure(AccountsError.OFFLINE)
            }
        }
        val result = remote.adjustLoanBalance(id, row.currency, input)
        if (result is AccountsResult.Success && result.value.adjustment.amount.signum() != 0) {
            // The server added a transaction: the balance and the transactions change.
            refresh()
            syncRequester.requestSync()
        }
        result
    }

    override suspend fun bills(id: String): AccountsResult<List<CreditCardBill>> {
        val row = dao.get(id) ?: return AccountsResult.Failure(AccountsError.NOT_FOUND)
        if (row.isLocalOnly) return AccountsResult.Success(emptyList())
        return remote.bills(id)
    }

    /**
     * Close and reopen need the server: the server decides what closing means for balances. Tracked
     * as sync activity, so a workspace switch waits and the answer is cached where it was asked.
     */
    private suspend fun serverAction(
        id: String,
        call: suspend () -> AccountsResult<AccountEntity>,
    ): AccountsResult<Unit> = activity.track { serverActionNow(id, call) }

    private suspend fun serverActionNow(
        id: String,
        call: suspend () -> AccountsResult<AccountEntity>,
    ): AccountsResult<Unit> {
        val row = dao.get(id) ?: return AccountsResult.Failure(AccountsError.NOT_FOUND)
        if (row.syncState != SyncState.SYNCED) {
            // Push the pending create or edit first, so the server knows the account.
            refresh()
            if (dao.get(id)?.syncState != SyncState.SYNCED) return AccountsResult.Failure(
                AccountsError.OFFLINE
            )
        }
        return when (val result = call()) {
            is AccountsResult.Success -> {
                dao.upsert(result.value)
                AccountsResult.Success(Unit)
            }

            is AccountsResult.Failure -> result
        }
    }

    private suspend fun pushPending(): AccountsResult.Failure? {
        for (row in dao.pending()) {
            val failure = push(row)
            // Offline or server down: stop, keep everything queued, retry on the next sync.
            if (failure != null) return failure
        }
        return null
    }

    private suspend fun pushThenPull(): AccountsResult<Unit> {
        pushPending()?.let { return it }
        return when (val server = remote.fetchAll()) {
            is AccountsResult.Failure -> server
            is AccountsResult.Success -> {
                dao.replaceWithServer(server.value)
                (remote.primaryCurrency() as? AccountsResult.Success)?.value?.let { code ->
                    dao.upsertMeta(AccountsMetaEntity(primaryCurrency = code))
                }
                AccountsResult.Success(Unit)
            }
        }
    }

    /** Returns a failure only when the whole sync should stop (connection or server trouble). */
    private suspend fun push(row: AccountEntity): AccountsResult.Failure? {
        val result: AccountsResult<*> = when (row.syncState) {
            SyncState.PENDING_CREATE -> remote.create(row).also { created ->
                if (created is AccountsResult.Success) dao.replace(row.id, created.value)
            }

            SyncState.PENDING_UPDATE -> remote.update(row).also { updated ->
                if (updated is AccountsResult.Success) dao.upsert(updated.value)
            }

            SyncState.PENDING_DELETE -> remote.delete(row.id).also { deleted ->
                if (deleted is AccountsResult.Success) dao.delete(row.id)
            }

            SyncState.SYNCED, SyncState.CONFLICT -> return null
        }
        if (result !is AccountsResult.Failure) return null
        return when (result.error) {
            AccountsError.OFFLINE, AccountsError.UNTRUSTED_CERTIFICATE, AccountsError.SERVER_ERROR, AccountsError.UNSUPPORTED -> result
            // Already gone on the server: an update or delete has nothing left to do.
            AccountsError.NOT_FOUND -> {
                dao.delete(row.id)
                null
            }
            // Refused (validation, read-only role, bank-connected): keep the change, show why,
            // and let the user fix or discard it (spec section 6, Push first).
            AccountsError.REJECTED, AccountsError.READ_ONLY -> {
                dao.upsert(
                    row.copy(
                        syncState = SyncState.CONFLICT,
                        syncError = result.message ?: result.error.name
                    )
                )
                null
            }
        }
    }
}
