package com.usesecuro.feature.goals.testing

import com.usesecuro.feature.goals.repositoryapi.GoalHistory
import com.usesecuro.core.model.CurrencyCode
import com.usesecuro.core.model.Money
import com.usesecuro.core.model.SyncState
import com.usesecuro.feature.goals.repositoryapi.Goal
import com.usesecuro.feature.goals.repositoryapi.GoalDraft
import com.usesecuro.feature.goals.repositoryapi.GoalPace
import com.usesecuro.feature.goals.repositoryapi.GoalStatus
import com.usesecuro.feature.goals.repositoryapi.GoalTracking
import com.usesecuro.feature.goals.repositoryapi.GoalsRepository
import com.usesecuro.feature.goals.repositoryapi.GoalsResult
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.datetime.LocalDate
import java.math.BigDecimal

/** Test double for [GoalsRepository]. */
class FakeGoalsRepository : GoalsRepository {
    val goals = MutableStateFlow<List<Goal>>(emptyList())

    var nextRefreshResult: GoalsResult<Unit> = GoalsResult.Success(Unit)
    var refreshCount = 0
        private set
    val created = mutableListOf<GoalDraft>()
    val updated = mutableListOf<Pair<String, GoalDraft>>()
    val statusChanges = mutableListOf<Pair<String, GoalStatus>>()
    val deleted = mutableListOf<String>()
    val discarded = mutableListOf<String>()

    override fun observeAll(): Flow<List<Goal>> = goals

    override fun observe(id: String): Flow<Goal?> = goals.map { all -> all.firstOrNull { it.id == id } }

    override suspend fun refresh(): GoalsResult<Unit> {
        refreshCount++
        return nextRefreshResult
    }

    override suspend fun create(draft: GoalDraft): GoalsResult<String> {
        created += draft
        return GoalsResult.Success("local-${created.size}")
    }

    override suspend fun update(id: String, draft: GoalDraft): GoalsResult<Unit> {
        updated += id to draft
        return GoalsResult.Success(Unit)
    }

    override suspend fun setStatus(id: String, status: GoalStatus) {
        statusChanges += id to status
        goals.value = goals.value.map { if (it.id == id) it.copy(status = status) else it }
    }

    override suspend fun delete(id: String) {
        deleted += id
        goals.value = goals.value.filterNot { it.id == id }
    }

    override suspend fun discardLocalChanges(id: String) {
        discarded += id
    }

    /** Each goal's history by id; none is an empty one. */
    val histories = mutableMapOf<String, GoalsResult<GoalHistory>>()

    override suspend fun history(goal: Goal, today: LocalDate): GoalsResult<GoalHistory> =
        histories[goal.id] ?: GoalsResult.Success(GoalHistory(emptyList(), null))

    companion object {
        fun goal(
            id: String = "g1",
            name: String = "Emergency fund",
            target: String = "8000",
            current: String = "5000",
            currency: String = "BRL",
            status: GoalStatus = GoalStatus.ACTIVE,
            tracking: GoalTracking = GoalTracking.MANUAL,
            targetDate: LocalDate? = LocalDate(2027, 4, 1),
            monthly: String? = "428.57",
            pace: GoalPace? = GoalPace.AHEAD,
            accountId: String? = null,
        ): Goal {
            val code = CurrencyCode(currency)
            val targetAmount = BigDecimal(target).setScale(Money.SCALE)
            val currentAmount = BigDecimal(current).setScale(Money.SCALE)
            return Goal(
                id = id,
                name = name,
                target = Money(targetAmount, code),
                current = Money(currentAmount, code),
                targetDate = targetDate,
                tracking = tracking,
                accountId = accountId,
                assetId = null,
                assetGroupId = null,
                linkedName = null,
                status = status,
                icon = "target",
                color = "#3B82F6",
                progress = currentAmount.toDouble() / targetAmount.toDouble(),
                monthlyContribution = monthly?.let { Money(BigDecimal(it), code) },
                pace = pace,
                syncState = SyncState.SYNCED,
                syncError = null,
            )
        }
    }
}
