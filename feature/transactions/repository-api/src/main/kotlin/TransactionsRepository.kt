package com.usesecuro.feature.transactions.repositoryapi

import kotlinx.coroutines.flow.Flow
import kotlinx.datetime.LocalDate

/**
 * Bridge to the transactions feature. Offline-first (spec section 6): the current month ± 2 are
 * kept on the device by every sync, older months are fetched when opened and kept for 24 months.
 * Creating (transfers and installment series included), editing and deleting work offline and
 * reach the server on the next sync.
 */
interface TransactionsRepository {
    /** Transactions whose [Transaction.listDate] falls in [month] (first day), newest first. */
    fun observeMonth(month: LocalDate): Flow<List<Transaction>>

    /** Every transaction on the device (the synced window and months opened), newest first. */
    fun observeAll(): Flow<List<Transaction>>

    /**
     * Emits once a sync has sent new, edited or deleted transactions to Securo, so screens built
     * from Securo's own figures (the Dashboard) can fetch them again.
     */
    val serverChanges: Flow<Unit>

    fun observeTransaction(id: String): Flow<Transaction?>

    /** When [month] was last downloaded; `null` if it is not on the device. */
    fun observeMonthFetchedAt(month: LocalDate): Flow<Long?>

    /** Pushes local changes, then downloads [month]. */
    suspend fun refresh(month: LocalDate): TransactionsResult<Unit>

    /** Returns the new transaction's id (a local one until the server assigns its own). */
    suspend fun create(draft: TransactionDraft): String

    suspend fun createTransfer(draft: TransferDraft): String

    /** For installment series, [scope] picks which installments change (the others keep theirs). */
    suspend fun update(id: String, draft: TransactionDraft, scope: SeriesScope = SeriesScope.THIS)

    /** Deleting one side of a transfer deletes both. */
    suspend fun delete(id: String, scope: SeriesScope = SeriesScope.THIS)

    /**
     * The first half of an undoable delete: hides [id] from every list (with the rows a delete takes
     * along, a transfer's other side and a fee) without changing anything yet. [deleteHeld] deletes
     * it like [delete]; [releaseHeld] shows it again. Held rows aren't saved: if the app dies first,
     * the transaction stays.
     */
    suspend fun holdForDelete(id: String)

    /** Deletes a row [holdForDelete] hid (only that one, never a whole series), then shows nothing of it. */
    suspend fun deleteHeld(id: String)

    /** Undo: shows a row [holdForDelete] hid again, unchanged. */
    fun releaseHeld(id: String)

    /**
     * Unlinks a synced transaction from its recurring rule (Securo's `unlink-recurring`): only the
     * link goes, the rule keeps its next date. Shown on the device right away, sent on the next sync.
     */
    suspend fun unlinkRecurring(id: String)

    /**
     * Bulk action (the web's selection bar), offline-first like the others below: each row changes
     * on the device and is queued like a single edit for the next sync; shared rows are skipped.
     * Puts [ids] in [categoryId] (`null` leaves them uncategorized); transfers and fees are skipped.
     */
    suspend fun setCategory(ids: Collection<String>, categoryId: String?): BulkResult

    /** Appends the `#tags` ([NoteTags.parse]) each row's notes lack; [BulkResult.changed] counts the rows that changed. */
    suspend fun addTags(ids: Collection<String>, tags: List<String>): BulkResult

    /** Removes the `#tags` from each row's notes. */
    suspend fun removeTags(ids: Collection<String>, tags: List<String>): BulkResult

    /** Marks pending rows as posted (Securo 0.16.6); bank-synced rows keep the bank's status. */
    suspend fun markPosted(ids: Collection<String>): BulkResult

    /** Deletes each row like [delete] (only that installment of a series; a transfer's other side and a fee go too). */
    suspend fun deleteAll(ids: Collection<String>): BulkResult

    /**
     * Splits each row with a group's members (Securo's bulk add-to-group, `equal` or `percent`
     * only): sets the same [split] the form would and queues it for the next sync. Transfers, fees,
     * installment series, shared rows and rows already split are skipped.
     */
    suspend fun addToGroup(ids: Collection<String>, split: TransactionSplit): BulkResult

    /**
     * Pairs an expense and an income on two accounts as one transfer (Securo's `link-transfer`).
     * Online only: Securo makes the pair. Both rows must be synced, neither a transfer already.
     */
    suspend fun linkAsTransfer(debitId: String, creditId: String): TransactionsResult<Unit>

    /** Securo 0.22: marks [id] reviewed (online); clears its "New" badge. */
    suspend fun markReviewed(id: String): TransactionsResult<Unit>

    /** Securo 0.22: marks every unreviewed row of this workspace reviewed; returns how many changed. */
    suspend fun markAllReviewed(): TransactionsResult<Int>

    /**
     * The one-row "Link as transfer" (Securo's `create-counterpart`): records the other side of
     * [id] on [toAccountId] (a manual account) and pairs both as one transfer. Online only, like
     * [linkAsTransfer]: the row must be synced, not shared and not in a transfer already.
     */
    suspend fun createTransferCounterpart(id: String, toAccountId: String): TransactionsResult<Unit>

    /**
     * Searches Securo (`GET /api/transactions?q=`), beyond the months on the device. The newest
     * matches are stored like a downloaded month (rows with local changes keep them), so they open
     * in the form and show offline; synced rows older than the retention period go at the next sync.
     */
    suspend fun searchServer(query: String): TransactionsResult<ServerMatches>

    /** Drops a refused local change and takes the server's version again. */
    suspend fun discardLocalChanges(id: String)

    /** Securo 0.23: [id]'s loan breakdown (online only); no parts when it has none. */
    suspend fun loanPayment(id: String): TransactionsResult<LoanPayment>

    /** Replaces [id]'s loan breakdown; the parts must add up to the payment. The loans' balances follow. */
    suspend fun saveLoanPayment(id: String, parts: List<LoanPartDraft>): TransactionsResult<LoanPayment>

    suspend fun removeLoanPayment(id: String): TransactionsResult<Unit>

    /** Securo 0.24: [id]'s reimbursement links, online. */
    suspend fun reimbursements(id: String): TransactionsResult<TransactionReimbursements>

    /**
     * Replaces every counterpart of the anchor [anchorId] (an empty list unlinks them all), then syncs:
     * the rows' nets change, and with them the reports.
     */
    suspend fun saveReimbursements(anchorId: String, allocations: List<ReimbursementDraft>): TransactionsResult<TransactionReimbursements>

    /** Rows that could pay [id] back, or that it could pay back ([side]); Securo suggests them, [query] searches. */
    suspend fun reimbursementCandidates(id: String, side: ReimbursementSide, query: String?): TransactionsResult<List<LinkedTransaction>>
}

/** What a server search found: the ids stored on the device (newest first) out of [total] matches. */
data class ServerMatches(val ids: List<String>, val total: Int)
