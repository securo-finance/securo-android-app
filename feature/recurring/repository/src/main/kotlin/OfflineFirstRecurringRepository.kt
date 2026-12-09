package com.usesecuro.feature.recurring.repository

import com.usesecuro.feature.recurring.repositoryapi.PriceHistory
import com.usesecuro.feature.recurring.repositoryapi.RecentPriceChange
import com.usesecuro.core.syncapi.SyncStatus
import com.usesecuro.core.model.CurrencyCode
import com.usesecuro.core.model.Money
import com.usesecuro.core.model.SessionState
import com.usesecuro.core.model.SyncState
import com.usesecuro.core.session.SessionManager
import com.usesecuro.core.syncapi.SyncRequester
import com.usesecuro.core.syncapi.Syncable
import com.usesecuro.feature.accounts.repositoryapi.AccountsRepository
import com.usesecuro.feature.categories.repositoryapi.CategoriesRepository
import com.usesecuro.feature.recurring.data.local.RecurringDao
import com.usesecuro.feature.recurring.data.local.RecurringEntity
import com.usesecuro.feature.recurring.data.local.RecurringMonthSummaryEntity
import com.usesecuro.feature.recurring.data.local.RecurringSummaryDao
import com.usesecuro.core.common.time.MonthClock
import com.usesecuro.feature.recurring.repositoryapi.RecurringMonthSummary
import com.usesecuro.feature.recurring.data.remote.RecurringRemoteDataSource
import com.usesecuro.feature.recurring.repositoryapi.RecurringDraft
import com.usesecuro.feature.recurring.repositoryapi.RecurringError
import com.usesecuro.feature.recurring.repositoryapi.RecurringFrequency
import com.usesecuro.feature.recurring.repositoryapi.RecurringRepository
import com.usesecuro.feature.recurring.repositoryapi.RecurringResult
import com.usesecuro.feature.recurring.repositoryapi.RecurringTransaction
import com.usesecuro.feature.recurring.repositoryapi.RecurringType
import com.usesecuro.feature.recurring.repositoryapi.WeekendAdjustment
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.datetime.LocalDate
import java.math.RoundingMode
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Offline-first recurring rules. Securo computes next occurrences and generates transactions; the
 * app caches rules, queues changes, and asks the server to generate on demand.
 */
@Singleton
internal class OfflineFirstRecurringRepository @Inject constructor(
    private val dao: RecurringDao,
    private val remote: RecurringRemoteDataSource,
    private val accountsRepository: AccountsRepository,
    private val categoriesRepository: CategoriesRepository,
    private val syncRequester: SyncRequester,
    private val sessionManager: SessionManager,
    /** Counts each refresh as sync activity, so a workspace switch waits for it. */
    private val activity: SyncStatus,
    private val summaryDao: RecurringSummaryDao,
    private val monthClock: MonthClock,
) : RecurringRepository, Syncable {

    private val syncMutex = Mutex()

    override fun observeAll(): Flow<List<RecurringTransaction>> = combine(
        dao.observeVisible(),
        accountsRepository.observeAccounts(),
        categoriesRepository.observeCategories(),
        accountsRepository.primaryCurrency,
    ) { rows, accounts, categories, primary ->
        val accountNames = accounts.associate { it.id to it.name }
        val categoryById = categories.associateBy { it.id }
        rows.map { row -> row.toModel(accountNames, categoryById, primary) }
    }

    override fun observe(id: String): Flow<RecurringTransaction?> = combine(
        dao.observe(id),
        accountsRepository.observeAccounts(),
        categoriesRepository.observeCategories(),
        accountsRepository.primaryCurrency,
    ) { row, accounts, categories, primary ->
        row?.toModel(
            accounts.associate { it.id to it.name },
            categories.associateBy { it.id },
            primary
        )
    }

    override suspend fun refresh(): RecurringResult<Unit> = activity.track {
        syncMutex.withLock { pushThenPull() }.also { if (it is RecurringResult.Success) pullMonthSummary() }
    }

    override fun observeMonthSummary(month: LocalDate): Flow<RecurringMonthSummary?> =
        summaryDao.observe(month.toString()).map { it?.toModel() }

    override suspend fun sync(): Boolean {
        if (sessionManager.state.value != SessionState.SignedIn) return true
        return refresh() is RecurringResult.Success
    }

    override suspend fun pushChanges(): Boolean {
        if (sessionManager.state.value != SessionState.SignedIn) return true
        return syncMutex.withLock { pushPending() == null }
    }

    override suspend fun create(draft: RecurringDraft): RecurringResult<String> {
        if (isDuplicate(
                draft,
                exceptId = null
            )
        ) return RecurringResult.Failure(RecurringError.DUPLICATE)
        val currency = currencyOf(draft)
        val row = RecurringEntity(
            id = RecurringEntity.LOCAL_ID_PREFIX + UUID.randomUUID(),
            description = draft.description.trim(),
            amount = draft.amount.abs().setScale(Money.SCALE, RoundingMode.HALF_EVEN),
            currency = currency.value,
            type = draft.type.wireName,
            frequency = draft.frequency.wireName,
            weekendAdjustment = draft.weekendAdjustment.wireName,
            dayOfMonth = draft.dayOfMonth.takeIf { draft.frequency.usesDayOfMonth },
            startDate = draft.startDate.toString(),
            endDate = draft.endDate?.toString(),
            accountId = draft.accountId,
            categoryId = draft.categoryId,
            isActive = true,
            autoGenerate = draft.autoGenerate,
            // The server's first occurrence; with skip_first it moves on when the server answers.
            nextOccurrence = draft.startDate.toString(),
            amountPrimary = null,
            syncState = SyncState.PENDING_CREATE,
            skipFirst = draft.skipFirst,
        )
        dao.upsert(row)
        syncRequester.requestSync()
        return RecurringResult.Success(row.id)
    }

    override suspend fun update(id: String, draft: RecurringDraft): RecurringResult<Unit> {
        val row = dao.get(id) ?: return RecurringResult.Failure(RecurringError.NOT_FOUND)
        if (isDuplicate(
                draft,
                exceptId = id
            )
        ) return RecurringResult.Failure(RecurringError.DUPLICATE)
        val state =
            if (row.syncState == SyncState.PENDING_CREATE) SyncState.PENDING_CREATE else SyncState.PENDING_UPDATE
        dao.upsert(
            row.withDraft(draft, currencyOf(draft))
                .copy(isActive = draft.isActive, syncState = state, syncError = null)
        )
        syncRequester.requestSync()
        return RecurringResult.Success(Unit)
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

    override suspend fun discardLocalChanges(id: String) {
        val row = dao.get(id) ?: return
        if (row.isLocalOnly) {
            dao.delete(id)
        } else {
            dao.upsert(row.copy(syncState = SyncState.SYNCED, syncError = null))
            refresh()
        }
    }

    /** Tracked as sync activity: it pushes and downloads, so a workspace switch waits for it. */
    override suspend fun generateNow(): RecurringResult<Int> = activity.track { generate() }

    // Read online and kept in memory: Securo recomputes it from the linked transactions each time.
    override suspend fun priceHistory(id: String): RecurringResult<PriceHistory> =
        remote.priceHistory(id)

    override suspend fun recentPriceChanges(): RecurringResult<List<RecentPriceChange>> =
        remote.recentPriceChanges()

    private suspend fun generate(): RecurringResult<Int> {
        // Rules created offline must exist on the server before it can generate them.
        val pushed = syncMutex.withLock { pushThenPull() }
        if (pushed is RecurringResult.Failure) return pushed
        val result = remote.generate()
        if (result is RecurringResult.Success) {
            // Next occurrences moved; the new transactions arrive with the next sync.
            refresh()
            syncRequester.requestSync()
        }
        return result
    }

    /**
     * This month's summary, after the rules (so it sums what the server now has). A failure keeps
     * the last one; a server without the endpoint (older Securo answers 404, or 422 reading
     * "summary" as a rule id) has none, so the screen falls back to its own estimate.
     */
    private suspend fun pullMonthSummary() {
        val month = monthClock.currentMonth()
        when (val result = remote.monthSummary(month)) {
            is RecurringResult.Success -> {
                summaryDao.upsert(result.value)
                summaryDao.deleteOthers(month.toString())
            }

            is RecurringResult.Failure ->
                if (result.error == RecurringError.NOT_FOUND || result.error == RecurringError.REJECTED) {
                    summaryDao.delete(month.toString())
                }
        }
    }

    /** The picked currency, else the account's (Securo's own default would be USD). */
    private suspend fun currencyOf(draft: RecurringDraft): CurrencyCode = draft.currency
        ?: accountsRepository.observeAccount(draft.accountId).first()?.currency
        ?: accountsRepository.primaryCurrency.first()
        ?: CurrencyCode(DEFAULT_CURRENCY)

    /**
     * Securo keeps rules unique by description, frequency and start date, and answers a clash with
     * a server error that would block the sync queue; so clashes are refused here.
     */
    private suspend fun isDuplicate(draft: RecurringDraft, exceptId: String?): Boolean =
        dao.visible().any {
            it.id != exceptId &&
                    it.description.equals(draft.description.trim(), ignoreCase = false) &&
                    it.frequency == draft.frequency.wireName &&
                    it.startDate == draft.startDate.toString()
        }

    private suspend fun pushPending(): RecurringResult.Failure? {
        for (row in dao.pending()) {
            val result: RecurringResult<*> = when (row.syncState) {
                SyncState.PENDING_CREATE -> remote.create(row).also { created ->
                    if (created is RecurringResult.Success) dao.replace(row.id, created.value)
                }

                SyncState.PENDING_UPDATE -> remote.update(row).also { updated ->
                    if (updated is RecurringResult.Success) dao.upsert(updated.value)
                }

                SyncState.PENDING_DELETE -> remote.delete(row.id).also { deleted ->
                    if (deleted is RecurringResult.Success) dao.delete(row.id)
                }

                SyncState.SYNCED, SyncState.CONFLICT -> continue
            }
            if (result !is RecurringResult.Failure) continue
            when (result.error) {
                RecurringError.OFFLINE, RecurringError.UNTRUSTED_CERTIFICATE, RecurringError.SERVER_ERROR -> return result
                RecurringError.NOT_FOUND -> dao.delete(row.id)
                RecurringError.REJECTED, RecurringError.READ_ONLY, RecurringError.DUPLICATE ->
                    dao.upsert(
                        row.copy(
                            syncState = SyncState.CONFLICT,
                            syncError = result.message ?: result.error.name
                        )
                    )
            }
        }
        return null
    }

    private suspend fun pushThenPull(): RecurringResult<Unit> {
        pushPending()?.let { return it }
        return when (val server = remote.fetchAll()) {
            is RecurringResult.Failure -> server
            is RecurringResult.Success -> {
                dao.replaceWithServer(server.value)
                RecurringResult.Success(Unit)
            }
        }
    }

    private fun RecurringEntity.toModel(
        accountNames: Map<String, String>,
        categories: Map<String, com.usesecuro.feature.categories.repositoryapi.Category>,
        primary: CurrencyCode?,
    ): RecurringTransaction {
        val category = categoryId?.let(categories::get)
        val currency = CurrencyCode(currency)
        return RecurringTransaction(
            id = id,
            description = description,
            amount = Money(amount, currency),
            amountInPrimaryCurrency = amountPrimary?.takeIf { primary != null && primary != currency }
                ?.let { Money(it, primary!!) },
            type = RecurringType.fromWire(type),
            frequency = RecurringFrequency.fromWire(frequency),
            weekendAdjustment = WeekendAdjustment.fromWire(weekendAdjustment),
            dayOfMonth = dayOfMonth,
            startDate = LocalDate.parse(startDate),
            endDate = endDate?.let(LocalDate::parse),
            accountId = accountId,
            accountName = accountId?.let(accountNames::get),
            categoryId = categoryId,
            categoryName = category?.name,
            categoryColor = category?.color,
            categoryIcon = category?.icon,
            nextOccurrence = nextOccurrence?.let(LocalDate::parse),
            isActive = isActive,
            autoGenerate = autoGenerate,
            syncState = syncState,
            syncError = syncError,
        )
    }

    private companion object {
        const val DEFAULT_CURRENCY = "USD"
    }
}

/** `null` when the cached row can't be read (an invalid currency or month): the card then shows its own estimate. */
private fun RecurringMonthSummaryEntity.toModel(): RecurringMonthSummary? = try {
    val currency = CurrencyCode(currency)
    RecurringMonthSummary(
        month = LocalDate.parse(month),
        income = Money(income, currency),
        expenses = Money(expenses, currency),
        net = Money(net, currency),
        transferCount = transferCount,
        unconvertedCount = unconvertedCount,
    )
} catch (_: IllegalArgumentException) {
    null
}

/**
 * The user's fields; the day of month only applies to monthly-based schedules. A new amount or
 * currency drops the converted amount: Securo doesn't convert again on an update (its twice-daily
 * FX job does, for rules in another currency), so the old one would be summed as if current.
 */
private fun RecurringEntity.withDraft(
    draft: RecurringDraft,
    currency: CurrencyCode
): RecurringEntity {
    val amount = draft.amount.abs().setScale(Money.SCALE, RoundingMode.HALF_EVEN)
    val sameValue = amount.compareTo(this.amount) == 0 && currency.value == this.currency
    return copy(
        description = draft.description.trim(),
        amount = amount,
        currency = currency.value,
        amountPrimary = amountPrimary.takeIf { sameValue },
        type = draft.type.wireName,
        frequency = draft.frequency.wireName,
        weekendAdjustment = draft.weekendAdjustment.wireName,
        dayOfMonth = draft.dayOfMonth.takeIf { draft.frequency.usesDayOfMonth },
        startDate = draft.startDate.toString(),
        endDate = draft.endDate?.toString(),
        accountId = draft.accountId,
        categoryId = draft.categoryId,
        autoGenerate = draft.autoGenerate,
    )
}
