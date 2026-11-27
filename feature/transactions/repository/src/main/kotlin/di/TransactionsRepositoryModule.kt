package com.usesecuro.feature.transactions.repository.di

import com.usesecuro.feature.transactions.repository.OfflineAttachmentQueue
import com.usesecuro.feature.transactions.repository.OnlineTransactionAttachmentsRepository
import com.usesecuro.feature.transactions.repositoryapi.AttachmentQueue
import com.usesecuro.feature.transactions.repositoryapi.TransactionAttachmentsRepository
import com.usesecuro.core.syncapi.Syncable
import com.usesecuro.core.common.cache.CachePruner
import com.usesecuro.feature.transactions.repository.TransactionsRetention
import com.usesecuro.feature.transactions.repository.OfflineFirstTransactionsRepository
import com.usesecuro.feature.transactions.repository.TransactionsClock
import com.usesecuro.feature.transactions.repositoryapi.TransactionsRepository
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
internal interface TransactionsRepositoryModule {
    @Binds
    fun bindsTransactionsRepository(repository: OfflineFirstTransactionsRepository): TransactionsRepository

    @Binds
    fun bindsTransactionAttachmentsRepository(repository: OnlineTransactionAttachmentsRepository): TransactionAttachmentsRepository

    @Binds
    fun bindsAttachmentQueue(queue: OfflineAttachmentQueue): AttachmentQueue

    /** Part of every background sync pass (`:sync:work`). */
    @Binds
    @IntoSet
    fun bindsTransactionsSyncable(repository: OfflineFirstTransactionsRepository): Syncable

    /** Retention after each sync pass (`:sync:work`). */
    @Binds
    @IntoSet
    fun bindsTransactionsRetention(retention: TransactionsRetention): CachePruner

    companion object {
        @Provides
        fun providesTransactionsClock(): TransactionsClock = object : TransactionsClock {
            override fun nowMillis(): Long = System.currentTimeMillis()

            override fun currentMonth(): LocalDate = java.time.LocalDate.now().withDayOfMonth(1).toKotlinLocalDate()
        }
    }
}
