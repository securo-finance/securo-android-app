package com.usesecuro.appdatabase

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import com.usesecuro.core.database.SecuroTypeConverters
import com.usesecuro.feature.accounts.data.local.AccountDao
import com.usesecuro.feature.accounts.data.local.AccountEntity
import com.usesecuro.feature.accounts.data.local.AccountsMetaEntity
import com.usesecuro.feature.assets.data.local.AssetDao
import com.usesecuro.feature.assets.data.local.AssetEntity
import com.usesecuro.feature.assets.data.local.AssetGroupEntity
import com.usesecuro.feature.assets.data.local.AssetValueEntity
import com.usesecuro.feature.budgets.data.local.BudgetDao
import com.usesecuro.feature.budgets.data.local.BudgetEntity
import com.usesecuro.feature.budgets.data.local.BudgetSpendingCacheEntity
import com.usesecuro.feature.categories.data.local.CategoryDao
import com.usesecuro.feature.categories.data.local.CategoryEntity
import com.usesecuro.feature.categories.data.local.CategoryGroupEntity
import com.usesecuro.feature.dashboard.data.local.DashboardCacheDao
import com.usesecuro.feature.dashboard.data.local.DashboardCacheEntity
import com.usesecuro.feature.goals.data.local.GoalDao
import com.usesecuro.feature.goals.data.local.GoalEntity
import com.usesecuro.feature.groups.data.local.SplitGroupDao
import com.usesecuro.feature.groups.data.local.SplitGroupEntity
import com.usesecuro.feature.notifications.data.local.NotificationDao
import com.usesecuro.feature.notifications.data.local.NotificationEntity
import com.usesecuro.feature.notifications.data.local.NotificationsMetaEntity
import com.usesecuro.feature.payees.data.local.PayeeDao
import com.usesecuro.feature.payees.data.local.PayeeEntity
import com.usesecuro.feature.recurring.data.local.RecurringDao
import com.usesecuro.feature.recurring.data.local.RecurringEntity
import com.usesecuro.feature.recurring.data.local.RecurringMonthSummaryEntity
import com.usesecuro.feature.recurring.data.local.RecurringSummaryDao
import com.usesecuro.feature.reports.data.local.ReportCacheDao
import com.usesecuro.feature.reports.data.local.ReportCacheEntity
import com.usesecuro.feature.rules.data.local.RuleDao
import com.usesecuro.feature.rules.data.local.RuleEntity
import com.usesecuro.feature.transactions.data.local.QueuedAttachmentEntity
import com.usesecuro.feature.transactions.data.local.TransactionIdSwapEntity
import com.usesecuro.feature.transactions.data.local.TransactionDao
import com.usesecuro.feature.transactions.data.local.TransactionEntity
import com.usesecuro.feature.transactions.data.local.TransactionFeeLinkEntity
import com.usesecuro.feature.transactions.data.local.TransactionMonthEntity

/**
 * The app's single encrypted database (spec section 4, `:app-database`), assembled from every
 * feature's entities. Features never add foreign keys across each other; they reference rows by id.
 */
@Database(
    entities = [
        AccountEntity::class,
        AccountsMetaEntity::class,
        DashboardCacheEntity::class,
        CategoryEntity::class,
        CategoryGroupEntity::class,
        BudgetEntity::class,
        BudgetSpendingCacheEntity::class,
        TransactionEntity::class,
        TransactionMonthEntity::class,
        TransactionFeeLinkEntity::class,
        QueuedAttachmentEntity::class,
        TransactionIdSwapEntity::class,
        RecurringEntity::class,
        RecurringMonthSummaryEntity::class,
        ReportCacheEntity::class,
        GoalEntity::class,
        AssetEntity::class,
        AssetGroupEntity::class,
        AssetValueEntity::class,
        PayeeEntity::class,
        NotificationEntity::class,
        NotificationsMetaEntity::class,
        SplitGroupEntity::class,
        RuleEntity::class,
    ],
    version = 1,
    // Raised once per production release, never for a change during development: debug builds
    // are reinstalled after a schema change. There are no migrations; an update with a higher
    // version rebuilds the cache and the next sync downloads everything again (see DatabaseModule).
    // The exported schemas are kept so migrations can come back.
    exportSchema = true,
)
@TypeConverters(SecuroTypeConverters::class)
abstract class SecuroDatabase : RoomDatabase() {
    abstract fun accountDao(): AccountDao

    abstract fun dashboardCacheDao(): DashboardCacheDao

    abstract fun categoryDao(): CategoryDao

    abstract fun budgetDao(): BudgetDao

    abstract fun transactionDao(): TransactionDao

    abstract fun recurringDao(): RecurringDao

    abstract fun recurringSummaryDao(): RecurringSummaryDao

    abstract fun reportCacheDao(): ReportCacheDao

    abstract fun goalDao(): GoalDao

    abstract fun assetDao(): AssetDao

    abstract fun payeeDao(): PayeeDao

    abstract fun notificationDao(): NotificationDao

    abstract fun splitGroupDao(): SplitGroupDao

    abstract fun ruleDao(): RuleDao
}
