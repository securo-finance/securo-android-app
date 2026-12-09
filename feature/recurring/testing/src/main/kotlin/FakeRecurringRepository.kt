package com.usesecuro.feature.recurring.testing

import com.usesecuro.feature.recurring.repositoryapi.PriceHistoryStatus
import com.usesecuro.feature.recurring.repositoryapi.PriceHistory
import com.usesecuro.feature.recurring.repositoryapi.RecentPriceChange
import com.usesecuro.core.model.CurrencyCode
import com.usesecuro.core.model.Money
import com.usesecuro.core.model.SyncState
import com.usesecuro.feature.recurring.repositoryapi.RecurringDraft
import com.usesecuro.feature.recurring.repositoryapi.RecurringError
import com.usesecuro.feature.recurring.repositoryapi.RecurringFrequency
import com.usesecuro.feature.recurring.repositoryapi.RecurringMonthSummary
import com.usesecuro.feature.recurring.repositoryapi.RecurringRepository
import com.usesecuro.feature.recurring.repositoryapi.RecurringResult
import com.usesecuro.feature.recurring.repositoryapi.RecurringTransaction
import com.usesecuro.feature.recurring.repositoryapi.RecurringType
import com.usesecuro.feature.recurring.repositoryapi.WeekendAdjustment
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.datetime.LocalDate
import java.math.BigDecimal

/** Test double for [RecurringRepository]. */
class FakeRecurringRepository : RecurringRepository {
    val rules = MutableStateFlow<List<RecurringTransaction>>(emptyList())

    var nextRefreshResult: RecurringResult<Unit> = RecurringResult.Success(Unit)
    var nextCreateError: RecurringError? = null
    var nextGenerateResult: RecurringResult<Int> = RecurringResult.Success(0)
    var refreshCount = 0
        private set
    val created = mutableListOf<RecurringDraft>()
    val updated = mutableListOf<Pair<String, RecurringDraft>>()
    val deleted = mutableListOf<String>()
    val discarded = mutableListOf<String>()

    override fun observeAll(): Flow<List<RecurringTransaction>> = rules

    /** Securo's summary, by month (its first day). */
    val monthSummaries = MutableStateFlow<Map<LocalDate, RecurringMonthSummary>>(emptyMap())

    override fun observeMonthSummary(month: LocalDate): Flow<RecurringMonthSummary?> =
        monthSummaries.map { it[month] }

    override fun observe(id: String): Flow<RecurringTransaction?> =
        rules.map { all -> all.firstOrNull { it.id == id } }

    override suspend fun refresh(): RecurringResult<Unit> {
        refreshCount++
        return nextRefreshResult
    }

    override suspend fun create(draft: RecurringDraft): RecurringResult<String> {
        nextCreateError?.let { return RecurringResult.Failure(it) }
        created += draft
        return RecurringResult.Success("local-${created.size}")
    }

    override suspend fun update(id: String, draft: RecurringDraft): RecurringResult<Unit> {
        nextCreateError?.let { return RecurringResult.Failure(it) }
        updated += id to draft
        return RecurringResult.Success(Unit)
    }

    override suspend fun delete(id: String) {
        deleted += id
    }

    override suspend fun discardLocalChanges(id: String) {
        discarded += id
    }

    override suspend fun generateNow(): RecurringResult<Int> = nextGenerateResult

    var priceHistoryResult: RecurringResult<PriceHistory> =
        RecurringResult.Success(PriceHistory(PriceHistoryStatus.NOT_ENOUGH_CHARGES, emptyList()))

    override suspend fun priceHistory(id: String): RecurringResult<PriceHistory> =
        priceHistoryResult

    var recentPriceChangesResult: RecurringResult<List<RecentPriceChange>> = RecurringResult.Success(emptyList())

    override suspend fun recentPriceChanges(): RecurringResult<List<RecentPriceChange>> =
        recentPriceChangesResult

    companion object {
        fun rule(
            id: String = "r1",
            description: String = "Rent",
            amount: String = "1000",
            type: RecurringType = RecurringType.EXPENSE,
            frequency: RecurringFrequency = RecurringFrequency.MONTHLY,
            next: LocalDate? = LocalDate(2026, 10, 5),
            isActive: Boolean = true,
            autoGenerate: Boolean = true,
            currency: String = "BRL",
            primary: String? = null,
            accountId: String = "acc",
        ) = RecurringTransaction(
            id = id,
            description = description,
            amount = Money(BigDecimal(amount).setScale(Money.SCALE), CurrencyCode(currency)),
            amountInPrimaryCurrency = primary?.let {
                Money(
                    BigDecimal(it).setScale(Money.SCALE),
                    CurrencyCode("BRL")
                )
            },
            type = type,
            frequency = frequency,
            weekendAdjustment = WeekendAdjustment.NONE,
            dayOfMonth = null,
            startDate = LocalDate(2026, 1, 5),
            endDate = null,
            accountId = accountId,
            accountName = "Wallet",
            categoryId = null,
            categoryName = null,
            categoryColor = null,
            nextOccurrence = next,
            isActive = isActive,
            autoGenerate = autoGenerate,
            syncState = SyncState.SYNCED,
            syncError = null,
        )
    }
}
