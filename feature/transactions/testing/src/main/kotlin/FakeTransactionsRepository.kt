package com.usesecuro.feature.transactions.testing

import com.usesecuro.feature.transactions.repositoryapi.LinkedTransaction
import com.usesecuro.feature.transactions.repositoryapi.ReimbursementAllocation
import com.usesecuro.feature.transactions.repositoryapi.ReimbursementDraft
import com.usesecuro.feature.transactions.repositoryapi.ReimbursementSide
import com.usesecuro.feature.transactions.repositoryapi.TransactionReimbursements
import com.usesecuro.core.model.CurrencyCode
import com.usesecuro.core.model.Money
import com.usesecuro.core.model.SyncState
import com.usesecuro.feature.transactions.repositoryapi.LoanPart
import com.usesecuro.feature.transactions.repositoryapi.TransactionsError
import com.usesecuro.feature.transactions.repositoryapi.LoanPartDraft
import com.usesecuro.feature.transactions.repositoryapi.LoanPayment
import com.usesecuro.feature.transactions.repositoryapi.BulkResult
import com.usesecuro.feature.transactions.repositoryapi.BulkSkipReason
import com.usesecuro.feature.transactions.repositoryapi.InstallmentInfo
import com.usesecuro.feature.transactions.repositoryapi.NoteTags
import com.usesecuro.feature.transactions.repositoryapi.SeriesScope
import com.usesecuro.feature.transactions.repositoryapi.ServerMatches
import com.usesecuro.feature.transactions.repositoryapi.Transaction
import com.usesecuro.feature.transactions.repositoryapi.TransactionDraft
import com.usesecuro.feature.transactions.repositoryapi.TransactionSource
import com.usesecuro.feature.transactions.repositoryapi.TransactionSplit
import com.usesecuro.feature.transactions.repositoryapi.TransactionStatus
import com.usesecuro.feature.transactions.repositoryapi.TransactionType
import com.usesecuro.feature.transactions.repositoryapi.TransactionsRepository
import com.usesecuro.feature.transactions.repositoryapi.TransactionsResult
import com.usesecuro.feature.transactions.repositoryapi.TransferDraft
import com.usesecuro.feature.transactions.repositoryapi.TransferInfo
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.datetime.LocalDate
import java.math.BigDecimal

/** Test double for [TransactionsRepository]: tests set [transactions] and inspect what was called. */
class FakeTransactionsRepository : TransactionsRepository {
    val transactions = MutableStateFlow<List<Transaction>>(emptyList())
    val fetchedMonths = MutableStateFlow<Map<LocalDate, Long>>(emptyMap())

    var nextRefreshResult: TransactionsResult<Unit> = TransactionsResult.Success(Unit)
    val refreshedMonths = mutableListOf<LocalDate>()
    val created = mutableListOf<TransactionDraft>()
    val transfers = mutableListOf<TransferDraft>()
    val updates = mutableListOf<Triple<String, TransactionDraft, SeriesScope>>()
    val deleted = mutableListOf<Pair<String, SeriesScope>>()
    val discarded = mutableListOf<String>()
    val unlinked = mutableListOf<String>()

    override fun observeMonth(month: LocalDate): Flow<List<Transaction>> =
        transactions.map { all -> all.filter { it.listDate.year == month.year && it.listDate.month == month.month } }

    override fun observeAll(): Flow<List<Transaction>> =
        transactions.map { all -> all.sortedByDescending { it.listDate } }

    /** Emit to act as a sync that sent changes to Securo. */
    val serverChangesFlow = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    override val serverChanges: Flow<Unit> = serverChangesFlow

    override fun observeTransaction(id: String): Flow<Transaction?> =
        transactions.map { all -> all.firstOrNull { it.id == id } }

    override fun observeMonthFetchedAt(month: LocalDate): Flow<Long?> =
        fetchedMonths.map { it[month] }

    override suspend fun refresh(month: LocalDate): TransactionsResult<Unit> {
        refreshedMonths += month
        return nextRefreshResult
    }

    override suspend fun create(draft: TransactionDraft): String {
        created += draft
        return "local-${created.size}"
    }

    override suspend fun createTransfer(draft: TransferDraft): String {
        transfers += draft
        return "local-transfer-${transfers.size}"
    }

    override suspend fun update(id: String, draft: TransactionDraft, scope: SeriesScope) {
        updates += Triple(id, draft, scope)
    }

    override suspend fun delete(id: String, scope: SeriesScope) {
        deleted += id to scope
    }

    /** Ids hidden by [holdForDelete] and not yet deleted or released. */
    val held = MutableStateFlow<Set<String>>(emptySet())

    override suspend fun holdForDelete(id: String) {
        held.value += id
    }

    override suspend fun deleteHeld(id: String) {
        if (id !in held.value) return
        delete(id, SeriesScope.THIS)
        held.value -= id
    }

    override fun releaseHeld(id: String) {
        held.value -= id
    }

    override suspend fun unlinkRecurring(id: String) {
        unlinked += id
        transactions.value = transactions.value.map {
            if (it.id == id) it.copy(
                recurringId = null,
                isRecurring = false
            ) else it
        }
    }

    /** Each bulk call: its name ("category", "addTags", "removeTags", "delete", "addToGroup"), the ids and the argument. */
    val bulkCalls = mutableListOf<Triple<String, List<String>, Any?>>()

    override suspend fun setCategory(ids: Collection<String>, categoryId: String?): BulkResult {
        bulkCalls += Triple("category", ids.toList(), categoryId)
        return bulk(
            ids,
            { if (it.transfer != null) BulkSkipReason.TRANSFER else if (it.feeOfId != null) BulkSkipReason.FEE else null }) {
            it.copy(categoryId = categoryId)
        }
    }

    override suspend fun addTags(ids: Collection<String>, tags: List<String>): BulkResult {
        bulkCalls += Triple("addTags", ids.toList(), tags)
        return bulk(ids) { it.copy(notes = NoteTags.add(it.notes, tags)) }
    }

    override suspend fun removeTags(ids: Collection<String>, tags: List<String>): BulkResult {
        bulkCalls += Triple("removeTags", ids.toList(), tags)
        return bulk(ids) { it.copy(notes = NoteTags.remove(it.notes, tags)) }
    }

    override suspend fun markPosted(ids: Collection<String>): BulkResult {
        bulkCalls += Triple("markPosted", ids.toList(), emptyList<String>())
        return bulk(ids) { if (it.isBankSynced) it else it.copy(status = TransactionStatus.POSTED) }
    }

    override suspend fun deleteAll(ids: Collection<String>): BulkResult {
        bulkCalls += Triple("delete", ids.toList(), null)
        val result = bulk(ids) { it }
        val gone = ids.toSet()
        transactions.value = transactions.value.filterNot { it.id in gone && !it.isShared }
        return result
    }

    override suspend fun addToGroup(ids: Collection<String>, split: TransactionSplit): BulkResult {
        bulkCalls += Triple("addToGroup", ids.toList(), split)
        return bulk(
            ids,
            {
                when {
                    it.transfer != null -> BulkSkipReason.TRANSFER
                    it.feeOfId != null -> BulkSkipReason.FEE
                    it.installment != null -> BulkSkipReason.INSTALLMENT
                    it.split != null -> BulkSkipReason.ALREADY_SPLIT
                    else -> null
                }
            },
        ) { it.copy(split = split) }
    }

    /** What [linkAsTransfer] answers; a success pairs both rows. */
    var nextLinkResult: TransactionsResult<Unit> = TransactionsResult.Success(Unit)
    val linked = mutableListOf<Pair<String, String>>()

    override suspend fun linkAsTransfer(
        debitId: String,
        creditId: String
    ): TransactionsResult<Unit> {
        linked += debitId to creditId
        val result = nextLinkResult
        if (result is TransactionsResult.Success) {
            val rows = transactions.value
            val debit = rows.first { it.id == debitId }
            val credit = rows.first { it.id == creditId }
            transactions.value = rows.map { row ->
                when (row.id) {
                    debitId -> row.copy(
                        transfer = TransferInfo(
                            "pair",
                            credit.accountId,
                            credit.accountName,
                            creditId
                        )
                    )

                    creditId -> row.copy(
                        transfer = TransferInfo(
                            "pair",
                            debit.accountId,
                            debit.accountName,
                            debitId
                        )
                    )

                    else -> row
                }
            }
        }
        return result
    }

    val reviewed = mutableListOf<String>()
    var markAllReviewedCount = 0
        private set

    /** When set, [markReviewed] answers it (e.g. offline) and changes nothing. */
    var markReviewedFailure: TransactionsError? = null

    override suspend fun markReviewed(id: String): TransactionsResult<Unit> {
        markReviewedFailure?.let { return TransactionsResult.Failure(it) }
        reviewed += id
        transactions.value = transactions.value.map { if (it.id == id) it.copy(isRead = true) else it }
        return TransactionsResult.Success(Unit)
    }

    override suspend fun markAllReviewed(): TransactionsResult<Int> {
        val count = transactions.value.count { !it.isRead }
        markAllReviewedCount += count
        transactions.value = transactions.value.map { it.copy(isRead = true) }
        return TransactionsResult.Success(count)
    }

    /** What [createTransferCounterpart] answers; a success adds the other side on that account and pairs both. */
    var nextCounterpartResult: TransactionsResult<Unit> = TransactionsResult.Success(Unit)
    val counterparts = mutableListOf<Pair<String, String>>()

    override suspend fun createTransferCounterpart(
        id: String,
        toAccountId: String
    ): TransactionsResult<Unit> {
        counterparts += id to toAccountId
        val result = nextCounterpartResult
        if (result is TransactionsResult.Success) {
            val anchor = transactions.value.first { it.id == id }
            val otherId = "$id-counterpart"
            val other = anchor.copy(
                id = otherId,
                accountId = toAccountId,
                accountName = null,
                type = if (anchor.type == TransactionType.DEBIT) TransactionType.CREDIT else TransactionType.DEBIT,
                transfer = TransferInfo("pair", anchor.accountId, anchor.accountName, id),
            )
            transactions.value = transactions.value.map {
                if (it.id == id) it.copy(
                    transfer = TransferInfo(
                        "pair",
                        toAccountId,
                        null,
                        otherId
                    )
                ) else it
            } + other
        }
        return result
    }

    /** What [searchServer] answers; its rows are added to [transactions] on success. */
    var nextServerSearch: TransactionsResult<List<Transaction>> =
        TransactionsResult.Success(emptyList())
    val serverSearches = mutableListOf<String>()

    override suspend fun searchServer(query: String): TransactionsResult<ServerMatches> {
        serverSearches += query
        return when (val result = nextServerSearch) {
            is TransactionsResult.Failure -> result
            is TransactionsResult.Success -> {
                val ids = result.value.map { it.id }.toSet()
                transactions.value = transactions.value.filterNot { it.id in ids } + result.value
                TransactionsResult.Success(
                    ServerMatches(
                        result.value.map { it.id },
                        result.value.size
                    )
                )
            }
        }
    }

    private fun bulk(
        ids: Collection<String>,
        skip: (Transaction) -> BulkSkipReason? = { null },
        edit: (Transaction) -> Transaction
    ): BulkResult {
        val skipped = mutableMapOf<BulkSkipReason, Int>()
        var changed = 0
        transactions.value = transactions.value.map { transaction ->
            if (transaction.id !in ids) return@map transaction
            val reason = if (transaction.isShared) BulkSkipReason.SHARED else skip(transaction)
            if (reason != null) {
                skipped.merge(reason, 1, Int::plus)
                transaction
            } else {
                changed++
                edit(transaction)
            }
        }
        return BulkResult(changed, skipped)
    }

    override suspend fun discardLocalChanges(id: String) {
        discarded += id
    }

    /** Each payment's saved loan breakdown; [nextLoanError] fails the next call. */
    val loanPayments = mutableMapOf<String, LoanPayment>()
    var nextLoanError: TransactionsError? = null
    val savedLoanParts = mutableListOf<List<LoanPartDraft>>()

    override suspend fun loanPayment(id: String): TransactionsResult<LoanPayment> = loanResult {
        loanPayments[id] ?: LoanPayment(transactions.value.first { it.id == id }.amount, emptyList())
    }

    override suspend fun saveLoanPayment(id: String, parts: List<LoanPartDraft>): TransactionsResult<LoanPayment> = loanResult {
        savedLoanParts += parts
        val payment = transactions.value.first { it.id == id }.amount
        LoanPayment(
            payment,
            parts.map {
                LoanPart(it.loanAccountId, it.loanAccountId, Money(it.principal, payment.currency), Money(it.interest, payment.currency), false, false)
            },
        ).also { loanPayments[id] = it }
    }

    override suspend fun removeLoanPayment(id: String): TransactionsResult<Unit> = loanResult { loanPayments.remove(id); Unit }

    /** Rows a link can name (the candidates, and anything linked); [nextReimbursementError] fails the next call. */
    var reimbursementRows = listOf<LinkedTransaction>()
    var nextReimbursementError: TransactionsError? = null

    /** Each anchor's saved counterparts. */
    val reimbursementLinks = mutableMapOf<String, List<ReimbursementDraft>>()
    val candidateQueries = mutableListOf<Pair<ReimbursementSide, String?>>()

    override suspend fun reimbursements(id: String): TransactionsResult<TransactionReimbursements> =
        reimbursementResult { reimbursementsOf(id) }

    override suspend fun saveReimbursements(anchorId: String, allocations: List<ReimbursementDraft>) = reimbursementResult {
        reimbursementLinks[anchorId] = allocations
        reimbursementsOf(anchorId)
    }

    override suspend fun reimbursementCandidates(id: String, side: ReimbursementSide, query: String?) = reimbursementResult {
        candidateQueries += side to query
        reimbursementRows.filter { it.id != id && (query == null || it.description.contains(query, ignoreCase = true)) }
    }

    private fun reimbursementsOf(id: String): TransactionReimbursements {
        fun row(rowId: String) = reimbursementRows.first { it.id == rowId }
        val counterparts = reimbursementLinks[id].orEmpty().map { ReimbursementAllocation(id, it.counterpartId, it.amount, row(it.counterpartId)) }
        val anchors = reimbursementLinks.flatMap { (anchor, drafts) ->
            drafts.filter { it.counterpartId == id }.map { ReimbursementAllocation(anchor, id, it.amount, row(anchor)) }
        }
        val own = reimbursementRows.firstOrNull { it.id == id }?.amount?.amount ?: BigDecimal.ZERO
        return TransactionReimbursements(
            counterparts = counterparts,
            anchors = anchors,
            unallocated = own - anchors.sumOf { it.amount },
            overAllocated = false,
            net = if (counterparts.isEmpty()) null else own - counterparts.sumOf { it.amount },
        )
    }

    private inline fun <T> reimbursementResult(block: () -> T): TransactionsResult<T> =
        nextReimbursementError?.let { nextReimbursementError = null; TransactionsResult.Failure(it) } ?: TransactionsResult.Success(block())

    private inline fun <T> loanResult(block: () -> T): TransactionsResult<T> =
        nextLoanError?.let { nextLoanError = null; TransactionsResult.Failure(it) } ?: TransactionsResult.Success(block())

    companion object {
        fun transaction(
            id: String = "t1",
            description: String = "Coffee",
            amount: String = "10.00",
            type: TransactionType = TransactionType.DEBIT,
            date: LocalDate = LocalDate(2026, 9, 10),
            accountId: String = "acc",
            accountName: String = "Wallet",
            categoryId: String? = "food",
            categoryName: String? = "Food",
            status: TransactionStatus = TransactionStatus.POSTED,
            source: TransactionSource = TransactionSource.MANUAL,
            transfer: TransferInfo? = null,
            installment: InstallmentInfo? = null,
            isIgnored: Boolean = false,
            isFlagged: Boolean = false,
            isPaid: Boolean = true,
            isRead: Boolean = true,
            cardMaskedNumber: String? = null,
            notes: String? = null,
            currency: String = "BRL",
            syncState: SyncState = SyncState.SYNCED,
        ) = Transaction(
            id = id,
            accountId = accountId,
            accountName = accountName,
            categoryId = categoryId,
            categoryName = categoryName,
            categoryColor = "#6366F1",
            description = description,
            amount = Money(BigDecimal(amount).setScale(Money.SCALE), CurrencyCode(currency)),
            type = type,
            status = status,
            source = source,
            date = date,
            listDate = date,
            notes = notes,
            payeeName = null,
            amountInPrimaryCurrency = null,
            isFxEstimate = false,
            transfer = transfer,
            installment = installment,
            attachmentCount = 0,
            isRecurring = false,
            isIgnored = isIgnored,
            excludeFromReports = false,
            isShared = false,
            categoryIsNeutral = false,
            syncState = syncState,
            syncError = null,
            isFlagged = isFlagged,
            cardMaskedNumber = cardMaskedNumber,
            isPaid = isPaid,
            isRead = isRead,
        )
    }
}
