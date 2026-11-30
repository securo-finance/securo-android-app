package com.usesecuro.feature.recurring.data.local

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow
import java.math.BigDecimal

/**
 * Securo's month summary of the recurring rules (`GET /api/recurring-transactions/summary`), kept
 * so the Recurring screen shows it offline. The server converts each occurrence at the month's
 * rate, which the app can't do for rules without a converted amount.
 */
@Entity(tableName = "recurring_month_summary")
data class RecurringMonthSummaryEntity(
    /** First day of the month, `YYYY-MM-01`. */
    @PrimaryKey val month: String,
    /** The primary currency the server summed in. */
    val currency: String,
    val income: BigDecimal,
    val expenses: BigDecimal,
    val net: BigDecimal,
    /** Occurrences of transfer-like categories, kept out of the totals. */
    val transferCount: Int,
    /** Occurrences left out because the server had no exchange rate. */
    val unconvertedCount: Int,
)

@Dao
interface RecurringSummaryDao {
    @Query("SELECT * FROM recurring_month_summary WHERE month = :month")
    fun observe(month: String): Flow<RecurringMonthSummaryEntity?>

    @Upsert
    suspend fun upsert(summary: RecurringMonthSummaryEntity)

    @Query("DELETE FROM recurring_month_summary WHERE month = :month")
    suspend fun delete(month: String)

    /** Only the month the screen shows is kept. */
    @Query("DELETE FROM recurring_month_summary WHERE month != :month")
    suspend fun deleteOthers(month: String)
}
