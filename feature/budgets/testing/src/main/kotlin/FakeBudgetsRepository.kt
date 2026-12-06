package com.usesecuro.feature.budgets.testing

import com.usesecuro.feature.budgets.repositoryapi.BudgetOutlook
import com.usesecuro.feature.budgets.repositoryapi.BudgetSuggestion
import com.usesecuro.core.model.CurrencyCode
import com.usesecuro.core.model.Money
import com.usesecuro.core.model.SyncState
import com.usesecuro.feature.budgets.repositoryapi.Budget
import com.usesecuro.feature.budgets.repositoryapi.BudgetDraft
import com.usesecuro.feature.budgets.repositoryapi.BudgetEditScope
import com.usesecuro.feature.budgets.repositoryapi.BudgetLine
import com.usesecuro.feature.budgets.repositoryapi.BudgetMonth
import com.usesecuro.feature.budgets.repositoryapi.BudgetsError
import com.usesecuro.feature.budgets.repositoryapi.BudgetsRepository
import com.usesecuro.feature.budgets.repositoryapi.BudgetsResult
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.datetime.LocalDate
import java.math.BigDecimal

/** Test double for [BudgetsRepository]: tests set [months] and inspect what was called. */
class FakeBudgetsRepository : BudgetsRepository {
    val months = MutableStateFlow<Map<LocalDate, BudgetMonth>>(emptyMap())
    val budgets = MutableStateFlow<Map<String, Budget>>(emptyMap())

    var nextRefreshResult: BudgetsResult<Unit> = BudgetsResult.Success(Unit)
    val refreshedMonths = mutableListOf<LocalDate>()
    val created = mutableListOf<BudgetDraft>()
    val updates = mutableListOf<Update>()
    val deleted = mutableListOf<String>()
    val discarded = mutableListOf<String>()

    data class Update(
        val id: String,
        val amount: BigDecimal,
        val month: LocalDate,
        val scope: BudgetEditScope
    )

    override fun observeMonth(month: LocalDate): Flow<BudgetMonth> =
        months.map { it[month] ?: BudgetMonth(month, emptyList(), CurrencyCode("BRL"), null) }

    override fun observeBudget(id: String): Flow<Budget?> = budgets.map { it[id] }

    override suspend fun refresh(month: LocalDate): BudgetsResult<Unit> {
        refreshedMonths += month
        return nextRefreshResult
    }

    override suspend fun create(draft: BudgetDraft): String {
        created += draft
        return "local-${created.size}"
    }

    override suspend fun updateAmount(
        id: String,
        amount: BigDecimal,
        month: LocalDate,
        scope: BudgetEditScope
    ) {
        updates += Update(id, amount, month, scope)
    }

    override suspend fun delete(id: String) {
        deleted += id
    }

    override suspend fun discardLocalChanges(id: String) {
        discarded += id
    }

    companion object {
        private val BRL = CurrencyCode("BRL")

        fun money(value: String) = Money(BigDecimal(value).setScale(Money.SCALE), BRL)

        fun budget(
            id: String = "b1",
            categoryId: String = "food",
            amount: String = "500",
            month: LocalDate = LocalDate(2026, 9, 1),
            isRecurring: Boolean = false,
            syncState: SyncState = SyncState.SYNCED,
        ) = Budget(id, categoryId, money(amount), month, isRecurring, syncState, syncError = null)

        fun line(
            categoryId: String = "food",
            name: String = categoryId,
            budget: Budget? = budget(categoryId = categoryId),
            spent: String = "0",
            settled: String = spent,
        ) = BudgetLine(
            categoryId,
            name,
            "#6366F1",
            "circle-help",
            null,
            budget,
            money(spent),
            money(settled),
            money("0")
        )

        val OfflineFailure: BudgetsResult<Unit> = BudgetsResult.Failure(BudgetsError.OFFLINE)
    }

    var suggestionsResult: BudgetsResult<List<BudgetSuggestion>> =
        BudgetsResult.Success(emptyList())
    var outlookResult: BudgetsResult<BudgetOutlook> = BudgetsResult.Failure(BudgetsError.OFFLINE)
    var copyResult: BudgetsResult<Int> = BudgetsResult.Success(0)
    val copies = mutableListOf<Pair<LocalDate, LocalDate>>()

    /** When set, [suggestions] waits for it, so a test can look at the screen while they load. */
    var suggestionsGate: CompletableDeferred<Unit>? = null

    override suspend fun suggestions(
        month: LocalDate,
        months: Int
    ): BudgetsResult<List<BudgetSuggestion>> {
        suggestionsGate?.await()
        return suggestionsResult
    }

    override suspend fun copyMonth(
        from: LocalDate,
        to: LocalDate,
        adjustmentPercent: BigDecimal,
        overwrite: Boolean
    ): BudgetsResult<Int> {
        copies += from to to
        return copyResult
    }

    override suspend fun outlook(month: LocalDate, months: Int): BudgetsResult<BudgetOutlook> =
        outlookResult
}
