package com.usesecuro.appdatabase.di

import dagger.Binds
import com.usesecuro.core.common.session.WorkspaceCaches
import com.usesecuro.appdatabase.dao
import com.usesecuro.appdatabase.WorkspaceDatabases
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import com.usesecuro.core.common.session.SessionDataCleaner
import com.usesecuro.feature.accounts.data.local.AccountDao
import com.usesecuro.feature.assets.data.local.AssetDao
import com.usesecuro.feature.budgets.data.local.BudgetDao
import com.usesecuro.feature.categories.data.local.CategoryDao
import com.usesecuro.feature.dashboard.data.local.DashboardCacheDao
import com.usesecuro.feature.goals.data.local.GoalDao
import com.usesecuro.feature.groups.data.local.SplitGroupDao
import com.usesecuro.feature.notifications.data.local.NotificationDao
import com.usesecuro.feature.payees.data.local.PayeeDao
import com.usesecuro.feature.recurring.data.local.RecurringDao
import com.usesecuro.feature.recurring.data.local.RecurringSummaryDao
import com.usesecuro.feature.reports.data.local.ReportCacheDao
import com.usesecuro.feature.rules.data.local.RuleDao
import com.usesecuro.feature.transactions.data.local.TransactionDao
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.IntoSet
import java.io.File
import net.zetetic.database.sqlcipher.SupportOpenHelperFactory

@Module
@InstallIn(SingletonComponent::class)
internal object DatabaseModule {

    @Provides
    fun providesAccountDao(databases: WorkspaceDatabases): AccountDao = databases.dao { it.accountDao() }

    @Provides
    fun providesDashboardCacheDao(databases: WorkspaceDatabases): DashboardCacheDao = databases.dao { it.dashboardCacheDao() }

    @Provides
    fun providesCategoryDao(databases: WorkspaceDatabases): CategoryDao = databases.dao { it.categoryDao() }

    @Provides
    fun providesBudgetDao(databases: WorkspaceDatabases): BudgetDao = databases.dao { it.budgetDao() }

    @Provides
    fun providesTransactionDao(databases: WorkspaceDatabases): TransactionDao = databases.dao { it.transactionDao() }

    @Provides
    fun providesRecurringDao(databases: WorkspaceDatabases): RecurringDao = databases.dao { it.recurringDao() }

    @Provides
    fun providesRecurringSummaryDao(databases: WorkspaceDatabases): RecurringSummaryDao = databases.dao { it.recurringSummaryDao() }

    @Provides
    fun providesReportCacheDao(databases: WorkspaceDatabases): ReportCacheDao = databases.dao { it.reportCacheDao() }

    @Provides
    fun providesGoalDao(databases: WorkspaceDatabases): GoalDao = databases.dao { it.goalDao() }

    @Provides
    fun providesAssetDao(databases: WorkspaceDatabases): AssetDao = databases.dao { it.assetDao() }

    @Provides
    fun providesPayeeDao(databases: WorkspaceDatabases): PayeeDao = databases.dao { it.payeeDao() }

    @Provides
    fun providesNotificationDao(databases: WorkspaceDatabases): NotificationDao = databases.dao { it.notificationDao() }

    @Provides
    fun providesSplitGroupDao(databases: WorkspaceDatabases): SplitGroupDao = databases.dao { it.splitGroupDao() }

    @Provides
    fun providesRuleDao(databases: WorkspaceDatabases): RuleDao = databases.dao { it.ruleDao() }

    /** Signing out wipes every workspace's cached rows (spec section 6). */
    @Provides
    @IntoSet
    fun providesDatabaseCleaner(databases: WorkspaceDatabases): SessionDataCleaner = SessionDataCleaner { databases.clearAll() }
}

@Module
@InstallIn(SingletonComponent::class)
internal interface WorkspaceCachesModule {
    @Binds
    fun bindsWorkspaceCaches(databases: WorkspaceDatabases): WorkspaceCaches
}

/** Defers creating SQLCipher's factory (and reading the key) until the database is opened. */
internal class LazyPassphraseOpenHelperFactory(
    private val passphrase: (database: File) -> ByteArray,
) : SupportSQLiteOpenHelper.Factory {
    override fun create(configuration: SupportSQLiteOpenHelper.Configuration): SupportSQLiteOpenHelper =
        LazyOpenHelper(configuration, passphrase)
}

private class LazyOpenHelper(
    private val configuration: SupportSQLiteOpenHelper.Configuration,
    passphrase: (database: File) -> ByteArray,
) : SupportSQLiteOpenHelper {
    /** Room sets this while building the database (on the main thread): kept until the helper exists. */
    @Volatile
    private var writeAheadLogging: Boolean? = null

    private val lazyDelegate = lazy {
        // Loading the native library reads from disk: here, on Room's query thread, not at injection.
        System.loadLibrary("sqlcipher")
        val key = passphrase(configuration.context.getDatabasePath(configuration.name))
        SupportOpenHelperFactory(key).create(configuration).also { helper -> writeAheadLogging?.let(helper::setWriteAheadLoggingEnabled) }
    }
    private val delegate by lazyDelegate

    override val databaseName: String? get() = configuration.name

    override val writableDatabase: SupportSQLiteDatabase get() = delegate.writableDatabase

    override val readableDatabase: SupportSQLiteDatabase get() = delegate.readableDatabase

    override fun setWriteAheadLoggingEnabled(enabled: Boolean) {
        // Creating the helper here would unwrap the passphrase on the caller's (main) thread.
        if (lazyDelegate.isInitialized()) delegate.setWriteAheadLoggingEnabled(enabled) else writeAheadLogging = enabled
    }

    override fun close() {
        // Nothing to close if the database was never opened.
        if (lazyDelegate.isInitialized()) delegate.close()
    }
}
