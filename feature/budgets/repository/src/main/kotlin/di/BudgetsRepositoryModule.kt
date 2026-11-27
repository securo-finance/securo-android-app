package com.usesecuro.feature.budgets.repository.di

import com.usesecuro.core.syncapi.Syncable
import com.usesecuro.core.common.cache.CachePruner
import com.usesecuro.feature.budgets.data.local.BudgetDao
import com.usesecuro.feature.budgets.repository.BudgetsClock
import com.usesecuro.feature.budgets.repository.BudgetAlertsCheck
import com.usesecuro.feature.budgets.repository.BudgetAlertsChecker
import com.usesecuro.feature.budgets.repository.OfflineFirstBudgetsRepository
import com.usesecuro.feature.budgets.repositoryapi.BudgetsRepository
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.IntoSet
import kotlinx.datetime.LocalDate
import kotlinx.datetime.toKotlinLocalDate

@Module
@InstallIn(SingletonComponent::class)
internal interface BudgetsRepositoryModule {
    @Binds
    fun bindsBudgetsRepository(repository: OfflineFirstBudgetsRepository): BudgetsRepository

    /** Part of every background sync pass (`:sync:work`): keeps the current month fresh. */
    @Binds
    fun bindsBudgetAlertsCheck(checker: BudgetAlertsChecker): BudgetAlertsCheck

    @Binds
    @IntoSet
    fun bindsBudgetsSyncable(repository: OfflineFirstBudgetsRepository): Syncable

    companion object {
        /** Retention after each sync pass (`:sync:work`): spending figures before the cutoff go. */
        @Provides
        @IntoSet
        fun providesBudgetsRetention(dao: BudgetDao): CachePruner = CachePruner { month -> dao.deleteSpendingBefore(month.toString()) }

        @Provides
        fun providesBudgetsClock(): BudgetsClock = object : BudgetsClock {
            override fun nowMillis(): Long = System.currentTimeMillis()

            override fun currentMonth(): LocalDate = java.time.LocalDate.now().withDayOfMonth(1).toKotlinLocalDate()
        }
    }
}
