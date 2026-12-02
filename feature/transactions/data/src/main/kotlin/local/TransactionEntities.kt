package com.usesecuro.feature.transactions.data.local

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Upsert
import com.usesecuro.core.model.SyncState
import kotlinx.coroutines.flow.Flow
import java.math.BigDecimal

/**
 * A transaction as cached on the device. Rows created offline use a [LOCAL_ID_PREFIX] id until the
 * server assigns one; a local transfer is one row (the debit side) with [transferToAccountId], and
 * a local installment series is one row with [installmentCount], expanded by the server on push.
 */
@Entity(
    tableName = "transactions",
    indices = [Index("listDate"), Index("accountId"), Index("transferPairId")],
)
data class TransactionEntity(
    @PrimaryKey val id: String,
    val accountId: String,
    val categoryId: String?,
    val description: String,
    /** Bank-synced rows: the bank's text once the user renamed it (Securo's `original_description`). */
    val originalDescription: String? = null,
    /**
     * The server sends `original_description` (Securo 0.16.3+), so it keeps the bank's text and a
     * bank-synced row's description can be renamed. Older servers: the description stays locked.
     */
    val serverKeepsOriginal: Boolean = false,
    val amount: BigDecimal,
    val currency: String,
    /** `YYYY-MM-DD`. */
    val date: String,
    /** `coalesce(effectiveBillDate, date)`: what month lists filter and sort on. */
    val listDate: String,
    val effectiveBillDate: String?,
    val type: String,
    val source: String?,
    val status: String,
    val notes: String?,
    val payeeName: String?,
    /** Securo's payee (Setup › Payees); [payeeName] is its name, or the provider's raw text. */
    val payeeId: String? = null,
    /** Securo's `splits` body (`{share_type, splits}`); `null` when not split. */
    val splitJson: String? = null,
    /** The split changed on the device: the next push sends it (Securo replaces the whole list). */
    val pendingSplit: Boolean = false,
    /** Securo 0.22 `payback` body; `null` when this income doesn't settle a group debt. */
    val paybackJson: String? = null,
    /** The payback changed on the device: the next push sends it. */
    val pendingPayback: Boolean = false,
    /** Securo's split across categories (0.18) as `[{category_id, amount}]`; `null` when not split. */
    val categoryLinesJson: String? = null,
    /** The split across categories changed on the device: the next push sends it (an empty one undoes it). */
    val pendingCategoryLines: Boolean = false,
    val amountPrimary: BigDecimal?,
    val fxFallback: Boolean,
    val transferPairId: String?,
    val attachmentCount: Int,
    val installmentNumber: Int?,
    val totalInstallments: Int?,
    val installmentSeriesId: String?,
    val recurringTransactionId: String?,
    val isIgnored: Boolean,
    val excludeFromPnl: Boolean,
    val isShared: Boolean,
    /** The category is `treat_as_transfer` or ignored. */
    val categoryNeutral: Boolean,
    /** Securo 0.21: flagged with an optional reminder ([flagDueDate], [flagNote]). */
    val isFlagged: Boolean = false,
    /** `YYYY-MM-DD`: the reminder's due date, or `null`. */
    val flagDueDate: String? = null,
    /** The reminder note (Securo caps it at 500 characters), or `null`. */
    val flagNote: String? = null,
    /** Securo 0.21: the card's last 4 digits for a bank-synced credit-card purchase, or `null`. */
    val cardMaskedNumber: String? = null,
    /** Securo 0.22: whether the money has moved; defaults paid (an older server doesn't send it). */
    val isPaid: Boolean = true,
    /** Securo 0.22: whether it's been reviewed; false until seen (set by sync/import). Defaults read. */
    val isRead: Boolean = true,
    /** Securo 0.24: `anchor` (others pay it back), `counterpart` (pays others back), or `null`. Server-computed. */
    val reimbursementRole: String? = null,
    /** For an anchor: its amount less what is paid back, signed with its direction (negative once paid back in full and more). */
    val reimbursementNet: BigDecimal? = null,
    /** For a counterpart: what is left of it once its links are taken off. */
    val reimbursementUnallocated: BigDecimal? = null,
    /** The server sends [reimbursementRole] (Securo 0.24+), so the row's reimbursements can be linked. */
    val serverLinksReimbursements: Boolean = false,
    val syncState: SyncState,
    val syncError: String? = null,
    /** Local only: the other account of a transfer created offline. */
    val transferToAccountId: String? = null,
    /**
     * Local only: what a cross-currency transfer created offline puts on [transferToAccountId], in
     * that account's currency (sent as Securo's `destination_amount`); `null` for one currency.
     */
    val transferToAmount: BigDecimal? = null,
    /** Local only: an installment series created offline. */
    val installmentCount: Int? = null,
    /** Local only: `apply_to` of a pending series edit or delete. */
    val pendingScope: String? = null,
    /**
     * Order within a day, newest first: the server's listing order for downloaded rows, the creation
     * time for rows made offline (so they stay on top until they sync).
     */
    val localOrder: Long = 0,
    /** The rate Securo used for [amountPrimary]. */
    val fxRateUsed: BigDecimal? = null,
    /** Local only: the form set or cleared the conversion, so the next push sends it. */
    val pendingConversion: Boolean = false,
    /** Local only: the form set or cleared [effectiveBillDate], so the next push sends it. */
    val pendingBillDate: Boolean = false,
    /** Securo's `reporting_date_override` (0.19): the period it counts in, ahead of the bill and bank dates. */
    val reportingDate: String? = null,
    /** The reporting date changed on the device: the next push sends it (`null` resets it). */
    val pendingReportingDate: Boolean = false,
    /**
     * Local only: the user unlinked the row from its recurring rule ([recurringTransactionId] is
     * already `null`), so the next push calls Securo's `unlink-recurring` before the PATCH.
     */
    val pendingUnlinkRecurring: Boolean = false,
    /**
     * Local only: the PATCH fields of the copy Securo last sent (`patchFields`, as JSON), kept when
     * a synced row is first edited on the device. The push sends only the fields that differ from
     * it, so an edit made elsewhere meanwhile to another field isn't overwritten; `null` sends all.
     */
    val syncedFields: String? = null,
) {
    val isLocalOnly: Boolean get() = id.startsWith(LOCAL_ID_PREFIX)

    companion object {
        const val LOCAL_ID_PREFIX = "local-"
    }
}

/**
 * Ties a fee transaction to the one it was charged on. Securo has no such link, so it lives on the
 * device: ids follow the swap from local to server ids, and a sign-out clears it with the rest.
 */
@Entity(tableName = "transaction_fee_links", indices = [Index(value = ["feeId"], unique = true)])
data class TransactionFeeLinkEntity(
    @PrimaryKey val mainId: String,
    val feeId: String,
    /** `percent` or `fixed`. */
    val mode: String,
    /** The percentage, or the fixed amount. */
    val value: BigDecimal,
    /** `both`: the fixed amount added to the percentage. */
    val fixedValue: BigDecimal? = null,
)

/**
 * A file the user attached to a transaction Securo doesn't have yet (or hasn't taken the file for
 * yet). The file itself is kept encrypted on the device under [id] (`EncryptedFileStore`, in this
 * workspace's folder); the push uploads it once the transaction has its server id, then deletes
 * both. Ids follow the swap from local to server ids ([TransactionDao.replace]).
 */
@Entity(tableName = "queued_attachments", indices = [Index("transactionId")])
data class QueuedAttachmentEntity(
    /** The stored file's id. */
    @PrimaryKey val id: String,
    val transactionId: String,
    /** Safe to show and send (already through `safeFileName`). */
    val filename: String,
    val contentType: String,
    /** Plain size in bytes. */
    val size: Long,
    val addedAtEpochMillis: Long,
    /**
     * `PENDING_CREATE` while waiting to upload (so the sync looks at this workspace); `CONFLICT`
     * once Securo refused it for good: the file is gone and [refusal] says why, shown once.
     */
    val syncState: SyncState = SyncState.PENDING_CREATE,
    /** `REFUSED` (Securo said no) or `LOST` (the kept copy couldn't be read); `null` while queued. */
    val refusal: String? = null,
    /** Securo's words for a refusal, already sanitized. */
    val refusalDetail: String? = null,
)

/**
 * A row made offline that the push swapped for Securo's ([TransactionDao.replace]): a form still
 * holding the local id queues its files on [serverId] instead of on a row that no longer exists.
 */
@Entity(tableName = "transaction_id_swaps")
data class TransactionIdSwapEntity(
    @PrimaryKey val localId: String,
    val serverId: String,
)

/** A month (`YYYY-MM-01`) whose transactions are on the device, and when it was downloaded. */
@Entity(tableName = "transaction_months")
data class TransactionMonthEntity(
    @PrimaryKey val month: String,
    val fetchedAtEpochMillis: Long,
)

@Dao
interface TransactionDao {
    /** One month (`from`/`to` inclusive), newest first, without rows waiting to be deleted. */
    @Query(
        "SELECT * FROM transactions WHERE listDate BETWEEN :from AND :to AND syncState != 'PENDING_DELETE' " +
                "ORDER BY listDate DESC, localOrder DESC, date DESC, description COLLATE NOCASE",
    )
    fun observeRange(from: String, to: String): Flow<List<TransactionEntity>>

    @Query("SELECT * FROM transactions WHERE id = :id AND syncState != 'PENDING_DELETE'")
    fun observe(id: String): Flow<TransactionEntity?>

    @Query("SELECT * FROM transactions WHERE id = :id")
    suspend fun get(id: String): TransactionEntity?

    /** The other side of a transfer. */
    @Query("SELECT * FROM transactions WHERE transferPairId = :pairId AND id != :id LIMIT 1")
    suspend fun counterpart(pairId: String, id: String): TransactionEntity?

    @Query("SELECT * FROM transactions WHERE transferPairId IN (:pairIds)")
    fun observeByPairIds(pairIds: List<String>): Flow<List<TransactionEntity>>

    @Query(
        "SELECT * FROM transactions WHERE syncState IN ('PENDING_CREATE', 'PENDING_UPDATE', 'PENDING_DELETE') " +
                "ORDER BY CASE syncState WHEN 'PENDING_CREATE' THEN 0 WHEN 'PENDING_UPDATE' THEN 1 ELSE 2 END, localOrder",
    )
    suspend fun pending(): List<TransactionEntity>

    @Upsert
    suspend fun upsert(transaction: TransactionEntity)

    @Upsert
    suspend fun upsertAll(transactions: List<TransactionEntity>)

    /** Marks every unreviewed row read after the server cleared them; a sync corrects any it didn't. */
    @Query("UPDATE transactions SET isRead = 1 WHERE isRead = 0")
    suspend fun markAllRead()

    @Query("DELETE FROM transactions WHERE id = :id")
    suspend fun delete(id: String)

    @Query("SELECT id FROM transactions WHERE syncState != 'SYNCED'")
    suspend fun idsWithLocalChanges(): List<String>

    @Query("DELETE FROM transactions WHERE syncState = 'SYNCED' AND listDate BETWEEN :from AND :to AND id NOT IN (:keep)")
    suspend fun deleteSyncedInRangeExcept(from: String, to: String, keep: List<String>)

    /** Applies the server's rows for a date range; rows with local changes keep them. */
    @Transaction
    suspend fun replaceRange(from: String, to: String, transactions: List<TransactionEntity>) {
        val localChanges = idsWithLocalChanges().toSet()
        deleteSyncedInRangeExcept(from, to, transactions.map { it.id })
        upsertAll(transactions.filterNot { it.id in localChanges })
    }

    /**
     * Stores rows downloaded outside a month (a server search, a new transfer side): rows with local
     * changes keep them, and a row already here keeps its place within its day.
     */
    @Transaction
    suspend fun storeDownloaded(transactions: List<TransactionEntity>) {
        val localChanges = idsWithLocalChanges().toSet()
        upsertAll(
            transactions.filterNot { it.id in localChanges }
                .map { row -> get(row.id)?.let { row.copy(localOrder = it.localOrder) } ?: row },
        )
    }

    /** Swaps an offline-created row for the server's copies (one, two for a transfer, N for installments). */
    @Transaction
    suspend fun replace(localId: String, server: List<TransactionEntity>) {
        val local = get(localId)
        delete(localId)
        upsertAll(server)
        // The fee link and queued files follow the new id: the same row, for a transfer the side
        // money left (the local row was that side: same account and type), for a series the first
        // installment (as the web attaches files).
        val target = server.singleOrNull()
            ?: server.filter { local != null && it.accountId == local.accountId && it.type == local.type }
                .minByOrNull { it.installmentNumber ?: 0 }
        target?.let {
            renameFeeMain(localId, it.id)
            renameFeeTransaction(localId, it.id)
            renameQueuedAttachments(localId, it.id)
            upsertIdSwap(TransactionIdSwapEntity(localId, it.id))
        }
    }

    @Upsert
    suspend fun upsertIdSwap(swap: TransactionIdSwapEntity)

    /** The server id a row made offline became, if the push already swapped it. */
    @Query("SELECT serverId FROM transaction_id_swaps WHERE localId = :localId")
    suspend fun swappedTo(localId: String): String?

    /** The id [id]'s row has now (its server id once swapped); `null` when it's gone or being deleted. */
    @Transaction
    suspend fun currentId(id: String): String? {
        val current = if (get(id) != null) id else swappedTo(id) ?: return null
        return current.takeIf { get(it)?.let { row -> row.syncState != SyncState.PENDING_DELETE } == true }
    }

    /**
     * Queues [attachment] on its transaction's current row, in one transaction with the check, so a
     * push swapping the id meanwhile can't leave it on a row that's gone. Returns the id used, or
     * `null` (nothing stored) when the transaction is gone.
     */
    @Transaction
    suspend fun queueAttachment(attachment: QueuedAttachmentEntity): String? {
        val id = currentId(attachment.transactionId) ?: return null
        upsertQueuedAttachment(attachment.copy(transactionId = id))
        return id
    }

    @Query("SELECT * FROM transaction_fee_links")
    fun observeFeeLinks(): Flow<List<TransactionFeeLinkEntity>>

    @Query("SELECT * FROM transaction_fee_links")
    suspend fun feeLinks(): List<TransactionFeeLinkEntity>

    /** The fee charged on [mainId]. */
    @Query("SELECT * FROM transaction_fee_links WHERE mainId = :mainId")
    suspend fun feeLinkOf(mainId: String): TransactionFeeLinkEntity?

    /** The transaction [feeId] is the fee of. */
    @Query("SELECT * FROM transaction_fee_links WHERE feeId = :feeId")
    suspend fun feeLinkFor(feeId: String): TransactionFeeLinkEntity?

    @Upsert
    suspend fun upsertFeeLink(link: TransactionFeeLinkEntity)

    @Query("DELETE FROM transaction_fee_links WHERE mainId = :mainId")
    suspend fun deleteFeeLink(mainId: String)

    @Query("UPDATE transaction_fee_links SET mainId = :newId WHERE mainId = :oldId")
    suspend fun renameFeeMain(oldId: String, newId: String)

    @Query("UPDATE transaction_fee_links SET feeId = :newId WHERE feeId = :oldId")
    suspend fun renameFeeTransaction(oldId: String, newId: String)

    /** A transaction and its fee, saved together. */
    @Transaction
    suspend fun insertWithFee(
        main: TransactionEntity,
        fee: TransactionEntity,
        link: TransactionFeeLinkEntity
    ) {
        upsert(main)
        upsert(fee)
        upsertFeeLink(link)
    }

    /** Files waiting to upload to [transactionId], oldest first. */
    @Query("SELECT * FROM queued_attachments WHERE transactionId = :transactionId AND syncState = 'PENDING_CREATE' ORDER BY addedAtEpochMillis")
    fun observeQueuedAttachments(transactionId: String): Flow<List<QueuedAttachmentEntity>>

    /** Every file waiting to upload, oldest first. */
    @Query("SELECT * FROM queued_attachments WHERE syncState = 'PENDING_CREATE' ORDER BY addedAtEpochMillis")
    suspend fun queuedAttachments(): List<QueuedAttachmentEntity>

    /** Every row, refused ones included (their files are gone). */
    @Query("SELECT id FROM queued_attachments")
    suspend fun queuedAttachmentIds(): List<String>

    @Query("SELECT * FROM queued_attachments WHERE transactionId = :transactionId")
    suspend fun queuedAttachmentsOf(transactionId: String): List<QueuedAttachmentEntity>

    @Query("SELECT * FROM queued_attachments WHERE id = :id")
    suspend fun queuedAttachment(id: String): QueuedAttachmentEntity?

    @Upsert
    suspend fun upsertQueuedAttachment(attachment: QueuedAttachmentEntity)

    @Query("DELETE FROM queued_attachments WHERE id = :id")
    suspend fun deleteQueuedAttachment(id: String)

    /** A file reached Securo: the row counts it until the next download says the same. */
    @Query("UPDATE transactions SET attachmentCount = attachmentCount + 1 WHERE id = :id")
    suspend fun incrementAttachmentCount(id: String)

    @Query("UPDATE queued_attachments SET transactionId = :newId WHERE transactionId = :oldId")
    suspend fun renameQueuedAttachments(oldId: String, newId: String)

    @Query("SELECT fetchedAtEpochMillis FROM transaction_months WHERE month = :month")
    fun observeMonthFetchedAt(month: String): Flow<Long?>

    @Upsert
    suspend fun upsertMonth(month: TransactionMonthEntity)

    /**
     * Retention (spec section 6): synced rows and months older than [before] (`YYYY-MM-DD`), except
     * months downloaded at or after [keepFetchedSince] (the user opened them lately).
     */
    @Query(
        "DELETE FROM transactions WHERE syncState = 'SYNCED' AND listDate < :before AND substr(listDate, 1, 8) || '01' NOT IN " +
                "(SELECT month FROM transaction_months WHERE fetchedAtEpochMillis >= :keepFetchedSince)",
    )
    suspend fun deleteSyncedBefore(before: String, keepFetchedSince: Long)

    @Query("DELETE FROM transaction_months WHERE month < :before AND fetchedAtEpochMillis < :keepFetchedSince")
    suspend fun deleteMonthsBefore(before: String, keepFetchedSince: Long)
}
