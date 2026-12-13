package com.usesecuro.feature.budgets.repository

import com.usesecuro.core.network.ISO_DATE_LENGTH
import com.usesecuro.feature.budgets.data.remote.CopyMonthDto
import com.usesecuro.feature.budgets.repositoryapi.ForecastMonth
import com.usesecuro.feature.budgets.repositoryapi.RolloverLine
import com.usesecuro.feature.budgets.repositoryapi.BudgetOutlook
import com.usesecuro.feature.budgets.repositoryapi.BudgetSuggestion
import com.usesecuro.core.syncapi.SyncStatus
import com.usesecuro.core.common.session.PinnedWorkspace
import com.usesecuro.core.model.CurrencyCode
import com.usesecuro.core.model.Money
import com.usesecuro.core.model.SessionState
import com.usesecuro.core.model.SyncState
import com.usesecuro.core.session.SessionManager
import com.usesecuro.core.syncapi.SyncRequester
import com.usesecuro.core.syncapi.Syncable
import com.usesecuro.feature.accounts.repositoryapi.AccountsRepository
import com.usesecuro.feature.budgets.data.local.BudgetDao
import com.usesecuro.feature.budgets.data.local.BudgetEntity
import com.usesecuro.feature.budgets.data.local.BudgetSpendingCacheEntity
import com.usesecuro.feature.budgets.data.remote.BudgetComparisonDto
import com.usesecuro.feature.budgets.data.remote.BudgetsRemoteDataSource
import com.usesecuro.feature.budgets.repositoryapi.Budget
import com.usesecuro.feature.budgets.repositoryapi.BudgetDraft
import com.usesecuro.feature.budgets.repositoryapi.BudgetEditScope
import com.usesecuro.feature.budgets.repositoryapi.BudgetLine
import com.usesecuro.feature.budgets.repositoryapi.BudgetMonth
import com.usesecuro.feature.budgets.repositoryapi.BudgetSyncError
import com.usesecuro.feature.budgets.repositoryapi.BudgetsError
import com.usesecuro.feature.budgets.repositoryapi.BudgetsRepository
import com.usesecuro.feature.budgets.repositoryapi.BudgetsResult
import com.usesecuro.feature.categories.repositoryapi.CategoriesRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.datetime.LocalDate
import kotlinx.serialization.SerializationException
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import java.math.BigDecimal
import java.math.RoundingMode
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

/** Epoch millis and the current month; injectable for tests. */
interface BudgetsClock {
    fun nowMillis(): Long
    fun currentMonth(): LocalDate
}

/**
 * Offline-first budgets (spec section 6). Every budget row is cached, and which one applies to a
 * month is worked out here with the server's rule, so browsing and editing any month works
 * offline. Writes change Room first and are pushed on the next sync; spending figures are the
 * server's, cached per month.
 */
@Singleton
internal class OfflineFirstBudgetsRepository @Inject constructor(
    private val dao: BudgetDao,
    private val remote: BudgetsRemoteDataSource,
    private val categoriesRepository: CategoriesRepository,
    private val accountsRepository: AccountsRepository,
    private val syncRequester: SyncRequester,
    private val sessionManager: SessionManager,
    private val clock: BudgetsClock,
    /** Counts each refresh as sync activity, so a workspace switch waits for it. */
    private val activity: SyncStatus,
    /** Budget notifications, after the current month's figures arrive. */
    private val alerts: BudgetAlertsCheck,
) : BudgetsRepository, Syncable {

    private val syncMutex = Mutex()
    private val json = Json { ignoreUnknownKeys = true }
    private val spendingSerializer = ListSerializer(BudgetComparisonDto.serializer())

    override fun observeMonth(month: LocalDate): Flow<BudgetMonth> {
        val key = month.toString()
        return combine(
            dao.observeVisible(),
            dao.observeSpending(key),
            categoriesRepository.observeCategories(),
            categoriesRepository.observeGroups(),
            accountsRepository.primaryCurrency,
        ) { rows, spendingEntry, categories, groups, primary ->
            val currency = primary ?: CurrencyCode(DEFAULT_CURRENCY)
            val spending =
                spendingEntry?.let(::decodeSpending).orEmpty().associateBy { it.categoryId }
            val categoryById = categories.associateBy { it.id }
            val groupName = groups.associate { it.id to it.name }
            val budgets = effectiveBudgets(rows, key)
            fun money(value: BigDecimal) =
                Money(value.abs().setScale(Money.SCALE, RoundingMode.HALF_EVEN), currency)

            val categoryIds = budgets.keys + spending.values
                .filter { it.actualAmount.signum() != 0 || it.spentAmount.signum() != 0 }
                .map { it.categoryId }
            val lines = categoryIds.map { id ->
                val category = categoryById[id]
                val figures = spending[id]
                BudgetLine(
                    categoryId = id,
                    categoryName = category?.name ?: figures?.categoryName.orEmpty(),
                    categoryColor = category?.color ?: figures?.categoryColor ?: FALLBACK_COLOR,
                    categoryIcon = category?.icon ?: figures?.categoryIcon ?: FALLBACK_ICON,
                    groupName = category?.groupId?.let(groupName::get) ?: figures?.groupName,
                    budget = budgets[id]?.toModel(currency),
                    spent = money(figures?.spentAmount ?: BigDecimal.ZERO),
                    settled = money(figures?.actualAmount ?: BigDecimal.ZERO),
                    previousMonthSpent = money(figures?.previousMonthAmount ?: BigDecimal.ZERO),
                )
            }
            BudgetMonth(month, lines, currency, spendingEntry?.fetchedAtEpochMillis)
        }
    }

    override fun observeBudget(id: String): Flow<Budget?> =
        combine(dao.observe(id), accountsRepository.primaryCurrency) { row, primary ->
            row?.toModel(primary ?: CurrencyCode(DEFAULT_CURRENCY))
        }

    override suspend fun suggestions(
        month: LocalDate,
        months: Int
    ): BudgetsResult<List<BudgetSuggestion>> {
        val currency = primaryCurrency()
        return when (val result = remote.suggestions(month.toString(), months)) {
            is BudgetsResult.Failure -> result
            is BudgetsResult.Success -> BudgetsResult.Success(
                result.value.map {
                    BudgetSuggestion(
                        it.categoryId,
                        it.categoryName,
                        it.categoryIcon,
                        it.categoryColor,
                        it.amount.money(currency),
                        it.existingBudget
                    )
                },
            )
        }
    }

    override suspend fun copyMonth(
        from: LocalDate,
        to: LocalDate,
        adjustmentPercent: BigDecimal,
        overwrite: Boolean
    ): BudgetsResult<Int> {
        // Changes made offline reach Securo first, so the copy starts from what the user sees.
        refresh(from).let { if (it is BudgetsResult.Failure) return it }
        val copied = remote.copyMonth(
            CopyMonthDto(
                from.toString(),
                to.toString(),
                adjustmentPercent,
                overwrite
            )
        )
        if (copied is BudgetsResult.Success) refresh(to)
        return copied
    }

    override suspend fun outlook(month: LocalDate, months: Int): BudgetsResult<BudgetOutlook> {
        val currency = primaryCurrency()
        val rollover = remote.rollover(month.toString())
        if (rollover is BudgetsResult.Failure) return rollover
        val forecast = remote.forecast(month.toString(), months)
        if (forecast is BudgetsResult.Failure) return forecast
        val summary = (rollover as BudgetsResult.Success).value
        return BudgetsResult.Success(
            BudgetOutlook(
                month = month,
                budgeted = summary.budgeted.money(currency),
                spent = summary.spent.money(currency),
                projected = summary.projected.money(currency),
                surplus = summary.surplus.money(currency),
                categories = summary.categories.map {
                    RolloverLine(
                        it.categoryName,
                        it.budgeted.money(currency),
                        it.projected.money(currency),
                        it.remaining.money(currency)
                    )
                },
                forecast = (forecast as BudgetsResult.Success).value.items.map {
                    ForecastMonth(
                        LocalDate.parse(it.month.take(ISO_DATE_LENGTH)),
                        it.budget.money(currency),
                        it.spend.money(currency),
                        it.variance.money(currency)
                    )
                },
            ),
        )
    }

    /** Securo answers in the primary currency. */
    private suspend fun primaryCurrency(): CurrencyCode =
        accountsRepository.primaryCurrency.first() ?: CurrencyCode(DEFAULT_SUGGESTION_CURRENCY)

    private fun BigDecimal.money(currency: CurrencyCode) =
        Money(setScale(Money.SCALE, RoundingMode.HALF_EVEN), currency)

    override suspend fun refresh(month: LocalDate): BudgetsResult<Unit> = activity.track {
        syncMutex.withLock {
            val pushed = pushThenPull()
            if (pushed is BudgetsResult.Failure) return@withLock pushed
            fetchSpending(month.toString())
        }.also { result ->
            if (result is BudgetsResult.Success && month.firstOfMonth() == clock.currentMonth()
                    .firstOfMonth() && isForActiveWorkspace()
            ) {
                alerts.check(observeMonth(month).first())
            }
        }
    }

    /** Work pinned to another workspace (the sync's other workspaces) never notifies. */
    private fun isForActiveWorkspace(): Boolean =
        PinnedWorkspace.current()?.let { it == sessionManager.activeTarget() } ?: true

    override suspend fun sync(): Boolean {
        if (sessionManager.state.value != SessionState.SignedIn) return true
        return refresh(clock.currentMonth()) is BudgetsResult.Success
    }

    override suspend fun pushChanges(): Boolean {
        if (sessionManager.state.value != SessionState.SignedIn) return true
        return syncMutex.withLock { pushPending() == null }
    }

    override suspend fun create(draft: BudgetDraft): String {
        val row = BudgetEntity(
            id = BudgetEntity.LOCAL_ID_PREFIX + UUID.randomUUID(),
            categoryId = draft.categoryId,
            amount = draft.amount.setScale(Money.SCALE, RoundingMode.HALF_EVEN),
            month = draft.month.firstOfMonth(),
            isRecurring = draft.isRecurring,
            syncState = SyncState.PENDING_CREATE,
        )
        dao.upsert(row)
        syncRequester.requestSync()
        return row.id
    }

    override suspend fun updateAmount(
        id: String,
        amount: BigDecimal,
        month: LocalDate,
        scope: BudgetEditScope
    ) {
        val row = dao.get(id) ?: return
        val value = amount.setScale(Money.SCALE, RoundingMode.HALF_EVEN)
        val shownMonth = month.firstOfMonth()
        val splitsRecurring = row.isRecurring && when (scope) {
            BudgetEditScope.ALL_MONTHS -> false
            // Starting this very month, "from here on" is the budget itself.
            BudgetEditScope.FROM_MONTH -> row.month != shownMonth
            BudgetEditScope.ONLY_MONTH -> true
        }
        if (splitsRecurring) {
            // Same result as the web's PATCH with `effective_month`, but works offline: a new row
            // (recurring from this month, or a one-month override) that wins from this month.
            create(
                BudgetDraft(
                    row.categoryId,
                    value,
                    month,
                    isRecurring = scope == BudgetEditScope.FROM_MONTH
                )
            )
            return
        }
        val state =
            if (row.syncState == SyncState.PENDING_CREATE) SyncState.PENDING_CREATE else SyncState.PENDING_UPDATE
        dao.upsert(row.copy(amount = value, syncState = state, syncError = null))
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

    override suspend fun discardLocalChanges(id: String) {
        val row = dao.get(id) ?: return
        if (row.isLocalOnly) {
            dao.delete(id)
        } else {
            dao.upsert(row.copy(syncState = SyncState.SYNCED, syncError = null))
            syncMutex.withLock { pushThenPull() }
        }
    }

    private suspend fun fetchSpending(month: String): BudgetsResult<Unit> =
        when (val result = remote.comparison(month)) {
            is BudgetsResult.Failure -> result
            is BudgetsResult.Success -> {
                dao.upsertSpending(
                    BudgetSpendingCacheEntity(
                        month,
                        json.encodeToString(spendingSerializer, result.value),
                        clock.nowMillis()
                    )
                )
                dao.trimSpending(keep = CACHED_MONTHS)
                BudgetsResult.Success(Unit)
            }
        }

    private suspend fun pushPending(): BudgetsResult.Failure? {
        for (row in dao.pending()) {
            val failure = push(row)
            if (failure != null) return failure
        }
        return null
    }

    private suspend fun pushThenPull(): BudgetsResult<Unit> {
        pushPending()?.let { return it }
        return when (val server = remote.fetchAll()) {
            is BudgetsResult.Failure -> server
            is BudgetsResult.Success -> {
                dao.replaceWithServer(server.value)
                BudgetsResult.Success(Unit)
            }
        }
    }

    /** Returns a failure only when the whole sync should stop (connection or server trouble). */
    private suspend fun push(row: BudgetEntity): BudgetsResult.Failure? {
        val result: BudgetsResult<*> = when (row.syncState) {
            SyncState.PENDING_CREATE -> remote.create(row).also { created ->
                if (created is BudgetsResult.Success) dao.replace(row.id, created.value)
            }

            SyncState.PENDING_UPDATE -> remote.update(row).also { updated ->
                if (updated is BudgetsResult.Success) dao.upsert(updated.value)
            }

            SyncState.PENDING_DELETE -> remote.delete(row.id).also { deleted ->
                if (deleted is BudgetsResult.Success) dao.delete(row.id)
            }

            SyncState.SYNCED, SyncState.CONFLICT -> return null
        }
        if (result !is BudgetsResult.Failure) return null
        return when (result.error) {
            BudgetsError.OFFLINE, BudgetsError.UNTRUSTED_CERTIFICATE, BudgetsError.SERVER_ERROR, BudgetsError.UNSUPPORTED -> result
            BudgetsError.NOT_FOUND -> {
                dao.delete(row.id)
                null
            }

            BudgetsError.REJECTED, BudgetsError.READ_ONLY -> {
                dao.upsert(
                    row.copy(
                        syncState = SyncState.CONFLICT,
                        syncError = result.toSyncError().name
                    )
                )
                null
            }
        }
    }

    private fun decodeSpending(entry: BudgetSpendingCacheEntity): List<BudgetComparisonDto>? = try {
        json.decodeFromString(spendingSerializer, entry.json)
    } catch (_: SerializationException) {
        // Saved by an older app version: ignore; the next refresh replaces it.
        null
    } catch (_: IllegalArgumentException) {
        null
    }

    private companion object {
        const val DEFAULT_CURRENCY = "USD"
        const val FALLBACK_COLOR = "#6B7280"
        const val FALLBACK_ICON = "circle-help"
        const val CACHED_MONTHS = 13
    }
}

/**
 * The budget each category has in [month] (`YYYY-MM-01`), with Securo's rule
 * (`budget_service.get_budgets`): a one-month budget for that month wins; otherwise the latest
 * recurring budget that started on or before it.
 */
internal fun effectiveBudgets(rows: List<BudgetEntity>, month: String): Map<String, BudgetEntity> {
    val result = LinkedHashMap<String, BudgetEntity>()
    rows.filter { !it.isRecurring && it.month == month }.forEach { result[it.categoryId] = it }
    rows.filter { it.isRecurring && it.month <= month }
        .groupBy { it.categoryId }
        .forEach { (categoryId, recurring) ->
            if (categoryId !in result) result[categoryId] = recurring.maxBy { it.month }
        }
    return result
}

/**
 * What the category spent this month, as the web's budgets page shows it: `projected_amount`
 * (posted, pending and future transactions plus the recurring ones still due). A server too old
 * to send it falls back to the posted figure.
 */
private val BudgetComparisonDto.spentAmount: BigDecimal get() = projectedAmount ?: actualAmount

private fun LocalDate.firstOfMonth(): String = LocalDate(year, month, 1).toString()

private fun BudgetEntity.toModel(currency: CurrencyCode) = Budget(
    id = id,
    categoryId = categoryId,
    amount = Money(amount, currency),
    month = LocalDate.parse(month),
    isRecurring = isRecurring,
    syncState = syncState,
    syncError = syncError?.let { name ->
        BudgetSyncError.entries.firstOrNull { it.name == name } ?: BudgetSyncError.REJECTED
    },
)

/** Securo answers a duplicate with the database's unique-constraint message. */
private fun BudgetsResult.Failure.toSyncError(): BudgetSyncError = when {
    error == BudgetsError.READ_ONLY -> BudgetSyncError.READ_ONLY
    message?.contains("unique", ignoreCase = true) == true || message?.contains(
        "duplicate",
        ignoreCase = true
    ) == true -> BudgetSyncError.DUPLICATE

    else -> BudgetSyncError.REJECTED
}

/** Securo's own default currency, when the primary one isn't known yet. */
private const val DEFAULT_SUGGESTION_CURRENCY = "USD"
