package com.usesecuro.feature.transactions.repository

import com.usesecuro.feature.transactions.data.remote.toCategoryLinesJson
import com.usesecuro.feature.transactions.repositoryapi.LoanPartDraft
import com.usesecuro.feature.transactions.repositoryapi.LoanPayment
import com.usesecuro.feature.transactions.repositoryapi.CategoryLine
import com.usesecuro.feature.transactions.data.remote.categoryLinesFromJson
import com.usesecuro.core.syncapi.SyncStatus
import kotlinx.coroutines.withContext
import kotlinx.coroutines.NonCancellable
import com.usesecuro.feature.transactions.data.remote.splitFromJson
import com.usesecuro.feature.transactions.data.remote.toSplitJson
import com.usesecuro.feature.transactions.data.remote.toPaybackJson
import com.usesecuro.feature.transactions.data.remote.patchFields
import com.usesecuro.core.model.CurrencyCode
import com.usesecuro.core.model.Money
import com.usesecuro.core.model.SessionState
import com.usesecuro.core.common.session.PinnedWorkspace
import com.usesecuro.core.common.session.WorkspaceTarget
import com.usesecuro.core.model.SyncState
import com.usesecuro.core.session.SessionManager
import com.usesecuro.core.syncapi.SyncRequester
import com.usesecuro.core.syncapi.Syncable
import com.usesecuro.feature.accounts.repositoryapi.Account
import com.usesecuro.feature.accounts.repositoryapi.AccountsRepository
import com.usesecuro.feature.categories.repositoryapi.CategoriesRepository
import com.usesecuro.feature.categories.repositoryapi.CategoriesResult
import com.usesecuro.feature.categories.repositoryapi.Category
import com.usesecuro.feature.categories.repositoryapi.CategoryDraft
import com.usesecuro.feature.categories.repositoryapi.FeeCategory
import com.usesecuro.feature.categories.repositoryapi.isFeeCategory
import com.usesecuro.feature.transactions.data.local.TransactionDao
import com.usesecuro.feature.transactions.data.local.TransactionEntity
import com.usesecuro.feature.transactions.data.local.TransactionFeeLinkEntity
import com.usesecuro.feature.transactions.data.local.TransactionMonthEntity
import com.usesecuro.feature.transactions.data.remote.TransactionsRemoteDataSource
import com.usesecuro.feature.transactions.repositoryapi.BulkResult
import com.usesecuro.feature.transactions.repositoryapi.BulkSkipReason
import com.usesecuro.feature.transactions.repositoryapi.NoteTags
import com.usesecuro.feature.transactions.repositoryapi.FeeDraft
import com.usesecuro.feature.transactions.repositoryapi.FeeMode
import com.usesecuro.feature.transactions.repositoryapi.FeeSpec
import com.usesecuro.feature.transactions.repositoryapi.InstallmentInfo
import com.usesecuro.feature.transactions.repositoryapi.SeriesScope
import com.usesecuro.feature.transactions.repositoryapi.Transaction
import com.usesecuro.feature.transactions.repositoryapi.TransactionDraft
import com.usesecuro.feature.transactions.repositoryapi.TransactionSource
import com.usesecuro.feature.transactions.repositoryapi.ServerMatches
import com.usesecuro.feature.transactions.repositoryapi.TransactionSplit
import com.usesecuro.feature.transactions.repositoryapi.TransactionStatus
import com.usesecuro.feature.transactions.repositoryapi.TransactionType
import com.usesecuro.feature.transactions.repositoryapi.TransactionsError
import com.usesecuro.feature.transactions.repositoryapi.ReimbursementDraft
import com.usesecuro.feature.transactions.repositoryapi.ReimbursementLink
import com.usesecuro.feature.transactions.repositoryapi.ReimbursementSide
import com.usesecuro.feature.transactions.repositoryapi.TransactionReimbursements
import com.usesecuro.feature.transactions.repositoryapi.ReimbursementRole
import com.usesecuro.feature.transactions.repositoryapi.TransactionsRepository
import com.usesecuro.feature.transactions.repositoryapi.TransactionsResult
import com.usesecuro.feature.transactions.repositoryapi.TransferDraft
import com.usesecuro.feature.transactions.repositoryapi.TransferInfo
import java.math.BigDecimal
import java.math.RoundingMode
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.datetime.DatePeriod
import kotlinx.datetime.LocalDate
import kotlinx.datetime.minus
import kotlinx.datetime.plus

/** Epoch millis and the current month; injectable for tests. */
interface TransactionsClock {
    fun nowMillis(): Long
    fun currentMonth(): LocalDate
}

/**
 * Offline-first transactions (spec section 6). Every sync pushes local changes, then downloads the
 * current month ± 2; other months download when opened. Synced rows older than 24 months are
 * dropped. Account and category names come from those features' bridges.
 */
@Singleton
internal class OfflineFirstTransactionsRepository @Inject constructor(
    private val dao: TransactionDao,
    private val remote: TransactionsRemoteDataSource,
    private val accountsRepository: AccountsRepository,
    private val categoriesRepository: CategoriesRepository,
    private val syncRequester: SyncRequester,
    private val sessionManager: SessionManager,
    private val clock: TransactionsClock,
    /** Counts each refresh as sync activity, so a workspace switch waits for it. */
    private val activity: SyncStatus,
    /** Files attached before their transaction reached Securo: uploaded after each push. */
    private val attachmentQueue: OfflineAttachmentQueue,
    /** Retention leaves alone what a server search just stored. */
    private val recentSearch: RecentServerSearch,
) : TransactionsRepository, Syncable {

    private val syncMutex = Mutex()
    private val _serverChanges = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    override val serverChanges: Flow<Unit> = _serverChanges
    private val feeCategoryMutex = Mutex()

    /** Rows hidden for an undoable delete ([holdForDelete]): the rows hidden, by the row asked for. */
    private val held = MutableStateFlow<Map<String, Set<String>>>(emptyMap())

    /** The workspace each held delete belongs to: the person may switch before the Undo goes. */
    private val heldIn = ConcurrentHashMap<String, WorkspaceTarget>()

    override fun observeMonth(month: LocalDate): Flow<List<Transaction>> {
        val first = month.firstOfMonth()
        val last = first.plus(DatePeriod(months = 1)).minus(DatePeriod(days = 1))
        return observeRange(first.toString(), last.toString())
    }

    // ISO dates sort as text, so this range covers every row.
    override fun observeAll(): Flow<List<Transaction>> = observeRange("0000-01-01", "9999-12-31")

    private fun observeRange(from: String, to: String): Flow<List<Transaction>> {
        val shown = combine(dao.observeRange(from, to), held) { rows, held ->
            val hidden = held.values.flatten().toSet()
            if (hidden.isEmpty()) rows else rows.filterNot { it.id in hidden }
        }
        return combine(
            shown,
            accountsRepository.observeAccounts(),
            categoriesRepository.observeCategories(),
            accountsRepository.primaryCurrency,
            dao.observeFeeLinks(),
        ) { rows, accounts, categories, primary, links ->
            val context = MappingContext(
                accounts.associateBy { it.id },
                categories.associateBy { it.id },
                primary,
                links
            )
            val byPair = rows.filter { it.transferPairId != null }.groupBy { it.transferPairId }
            rows.map { row ->
                val counterpart =
                    row.transferPairId?.let { pairId -> byPair[pairId]?.firstOrNull { it.id != row.id } }
                row.toModel(context, counterpart)
            }
        }
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    override fun observeTransaction(id: String): Flow<Transaction?> =
        dao.observe(id).flatMapLatest { row ->
            if (row == null) return@flatMapLatest flowOf(null)
            combine(
                accountsRepository.observeAccounts(),
                categoriesRepository.observeCategories(),
                accountsRepository.primaryCurrency,
                dao.observeFeeLinks(),
            ) { accounts, categories, primary, links ->
                val counterpart = row.transferPairId?.let { dao.counterpart(it, row.id) }
                row.toModel(
                    MappingContext(
                        accounts.associateBy { it.id },
                        categories.associateBy { it.id },
                        primary,
                        links
                    ), counterpart
                )
            }
        }

    override fun observeMonthFetchedAt(month: LocalDate): Flow<Long?> =
        dao.observeMonthFetchedAt(month.firstOfMonth().toString())

    override suspend fun refresh(month: LocalDate): TransactionsResult<Unit> = activity.track {
        syncMutex.withLock {
            categorizeFees()
            val pushed = push()
            if (pushed != null) return@withLock pushed
            pull(month.firstOfMonth(), month.firstOfMonth())
        }
    }

    override suspend fun pushChanges(): Boolean {
        if (sessionManager.state.value != SessionState.SignedIn) return true
        return syncMutex.withLock {
            categorizeFees()
            push() == null
        }
    }

    override suspend fun sync(): Boolean {
        if (sessionManager.state.value != SessionState.SignedIn) return true
        return syncMutex.withLock {
            categorizeFees()
            val pushed = push()
            if (pushed != null) return@withLock false
            val current = clock.currentMonth().firstOfMonth()
            val result = pull(
                current.minus(DatePeriod(months = WINDOW_MONTHS)),
                current.plus(DatePeriod(months = WINDOW_MONTHS))
            )
            // Retention (spec section 6) runs after the pass, as the user chose: TransactionsRetention.
            result is TransactionsResult.Success
        }
    }

    override suspend fun create(draft: TransactionDraft): String {
        val row = newRow(
            accountId = draft.accountId,
            type = draft.type,
            amount = draft.amount,
            description = draft.description,
            date = draft.date,
            categoryId = draft.categoryId,
            notes = draft.notes,
            status = draft.status,
            source = TransactionSource.MANUAL,
        ).copy(
            installmentCount = draft.installments?.takeIf { it >= 2 },
            payeeId = draft.payeeId,
            payeeName = draft.payeeName.takeIf { draft.payeeId != null },
            splitJson = draft.split?.takeIf { draft.installments == null }?.toSplitJson(),
            // Securo 0.18: a split across categories goes with the create; the row has no category then.
            categoryLinesJson = draft.categoryLines?.takeIf { draft.installments == null }
                ?.toCategoryLinesJson(),
        )
            .withCurrency(draft)
            .withBillDate(draft.billDate?.takeIf { draft.installments == null })
        val fee = draft.fee?.takeIf { row.installmentCount == null }
        if (fee == null) {
            dao.upsert(row)
        } else {
            val feeRow = newFeeRow(row, row.amount, fee)
            dao.insertWithFee(
                row,
                feeRow,
                TransactionFeeLinkEntity(
                    row.id,
                    feeRow.id,
                    fee.spec.mode.wireName,
                    fee.spec.value,
                    fee.spec.fixed
                )
            )
        }
        syncRequester.requestSync()
        return row.id
    }

    override suspend fun createTransfer(draft: TransferDraft): String {
        // One local row (the debit side) until the server records both sides.
        val row = newRow(
            accountId = draft.fromAccountId,
            type = TransactionType.DEBIT,
            amount = draft.amount,
            description = draft.description,
            date = draft.date,
            categoryId = null,
            notes = draft.notes,
            status = TransactionStatus.POSTED,
            source = TransactionSource.TRANSFER,
        ).let {
            it.copy(
                transferToAccountId = draft.toAccountId,
                transferToAmount = destinationAmount(it, draft.toAccountId, draft.destinationAmount)
            )
        }
        val fee = draft.fee
        if (fee == null) {
            dao.upsert(row)
        } else {
            val feeRow = newFeeRow(row, row.amount, fee)
            dao.insertWithFee(
                row,
                feeRow,
                TransactionFeeLinkEntity(
                    row.id,
                    feeRow.id,
                    fee.spec.mode.wireName,
                    fee.spec.value,
                    fee.spec.fixed
                )
            )
        }
        syncRequester.requestSync()
        return row.id
    }

    /**
     * The amount received a transfer not sent yet carries: only across currencies, since Securo
     * refuses a `destination_amount` between accounts that share one.
     */
    private suspend fun destinationAmount(
        debit: TransactionEntity,
        toAccountId: String,
        amount: BigDecimal?
    ): BigDecimal? {
        val toCurrency = accountsRepository.observeAccount(toAccountId).first()?.currency?.value
        return amount?.takeIf { toCurrency != null && toCurrency != debit.currency }?.abs()
            ?.setScale(Money.SCALE, RoundingMode.HALF_EVEN)
    }

    override suspend fun update(id: String, draft: TransactionDraft, scope: SeriesScope) {
        val row = dao.get(id) ?: return
        val fullEdit = row.source != TransactionSource.SYNC.wireName && !row.isShared
        // Bank-synced rows on a server that keeps the bank's text: only the description is renamed.
        val rename = !fullEdit && !row.isShared && row.serverKeepsOriginal
        val isTransfer = row.transferPairId != null || row.transferToAccountId != null
        val date = if (fullEdit) draft.date.toString() else row.date
        val description = when {
            fullEdit -> draft.description.trim()
            rename -> draft.description.trim().ifEmpty { row.description }
            else -> row.description
        }
        // The bill a credit-card purchase counts on can change on bank-synced rows too, not on shared ones.
        val billDate =
            if (draft.changeBillDate && !row.isShared) draft.billDate?.toString() else row.effectiveBillDate
        // The period it counts in (Securo 0.19), which bank-synced rows can change too.
        val reportingDate =
            if (draft.changeReportingDate && !row.isShared) draft.reportingDate?.toString() else row.reportingDate
        // A split across categories set, changed or undone in the form; otherwise the row's own.
        val lines =
            if (draft.changeCategoryLines && !row.isShared && !isTransfer) draft.categoryLines?.toCategoryLinesJson() else row.categoryLinesJson
        val edited = row.copy(
            categoryId = when {
                lines != null -> null
                isTransfer && row.transferToAccountId != null -> null
                else -> draft.categoryId
            },
            categoryLinesJson = lines,
            pendingCategoryLines = row.pendingCategoryLines || (draft.changeCategoryLines && lines != row.categoryLinesJson),
            payeeId = if (isTransfer) row.payeeId else draft.payeeId,
            payeeName = when {
                isTransfer || draft.payeeId == row.payeeId -> row.payeeName
                else -> draft.payeeName.takeIf { draft.payeeId != null }
            },
            notes = draft.notes?.trim()?.ifEmpty { null },
            isIgnored = draft.isIgnored,
            excludeFromPnl = draft.excludeFromReports,
            isFlagged = draft.isFlagged,
            flagDueDate = draft.flagDueDate?.toString(),
            flagNote = draft.flagNote?.trim()?.ifEmpty { null },
            isPaid = draft.isPaid,
            description = description,
            // Like Securo: the first rename keeps the bank's text, so it can be restored.
            originalDescription = row.originalDescription
                ?: row.description.takeIf { rename && description != it },
            amount = if (fullEdit) draft.amount.abs()
                .setScale(Money.SCALE, RoundingMode.HALF_EVEN) else row.amount,
            date = date,
            // Moves to its bill's month right away, like Securo's lists.
            effectiveBillDate = billDate,
            listDate = reportingDate ?: billDate ?: date,
            pendingBillDate = row.pendingBillDate || billDate != row.effectiveBillDate,
            reportingDate = reportingDate,
            pendingReportingDate = row.pendingReportingDate || reportingDate != row.reportingDate,
            status = if (fullEdit) draft.status.wireName else row.status,
            type = if (fullEdit && !isTransfer) draft.type.wireName else row.type,
            accountId = if (fullEdit && !isTransfer) draft.accountId else row.accountId,
            installmentCount = if (row.isLocalOnly) draft.installments?.takeIf { it >= 2 }
                ?: row.installmentCount else null,
            pendingScope = scope.wireName.takeIf { row.installmentSeriesId != null && scope != SeriesScope.THIS },
        ).queuedFrom(row).let { edited ->
            // A transfer not sent yet still carries its amount received; a synced side edits its own amount.
            val toAccountId = row.transferToAccountId
            if (toAccountId == null || draft.destinationAmount == null) {
                edited
            } else {
                edited.copy(
                    transferToAmount = destinationAmount(
                        edited,
                        toAccountId,
                        draft.destinationAmount
                    )
                )
            }
        }
        val converted =
            (if (fullEdit && !isTransfer) edited.withCurrency(draft) else edited).withSplit(
                draft,
                isTransfer
            ).withPayback(draft)
        dao.upsert(converted)
        followFee(converted, draft)
        syncRequester.requestSync()
    }

    /** The draft's split, marked to send only when it differs from the row's (a push replaces Securo's list). */
    private fun TransactionEntity.withSplit(
        draft: TransactionDraft,
        isTransfer: Boolean
    ): TransactionEntity {
        if (isTransfer) return this
        val current = splitFromJson(splitJson)
        val wanted = draft.split
        val unchanged = if (wanted == null) current == null else wanted.sameAs(current)
        return if (unchanged) this else copy(splitJson = wanted?.toSplitJson(), pendingSplit = true)
    }

    /** Securo 0.22: sets the income's group-debt payback when the form provides one (never clears it). */
    private fun TransactionEntity.withPayback(draft: TransactionDraft): TransactionEntity {
        val payback = draft.payback ?: return this
        return copy(paybackJson = payback.toPaybackJson(), pendingPayback = true)
    }

    /** A new row on the bill [billDate] picked by hand (it lists in that month); `null` keeps the card's cycle. */
    private fun TransactionEntity.withBillDate(billDate: LocalDate?): TransactionEntity =
        if (billDate == null) this else copy(
            effectiveBillDate = billDate.toString(),
            listDate = billDate.toString()
        )

    /** The currency the form chose and the conversion it typed, if any; an untouched conversion stays Securo's. */
    private fun TransactionEntity.withCurrency(draft: TransactionDraft): TransactionEntity {
        val currency = draft.currency?.uppercase() ?: currency
        val typed = draft.amountPrimary != null || draft.fxRate != null
        return when {
            typed -> copy(
                currency = currency,
                amountPrimary = draft.amountPrimary?.abs()?.setScale(Money.SCALE, RoundingMode.HALF_EVEN),
                fxRateUsed = draft.fxRate,
                pendingConversion = true,
            )

            draft.clearConversion -> copy(
                currency = currency,
                amountPrimary = null,
                fxRateUsed = null,
                pendingConversion = true
            )

            else -> copy(currency = currency)
        }
    }

    /** Keeps a transaction's fee in step: created, updated from the new amount, or deleted. */
    private suspend fun followFee(main: TransactionEntity, draft: TransactionDraft) {
        val link = feeLinkAround(main)
        val fee =
            link?.let { dao.get(it.feeId) }?.takeIf { it.syncState != SyncState.PENDING_DELETE }
        val eligible = main.installmentSeriesId == null && main.installmentCount == null
        // The row the fee hangs on: for a transfer, the side money left.
        val owner = link?.let { dao.get(it.mainId) } ?: main.moneyOutSide()
        // Its new amount: the edited row's, unless the other side of a transfer in another currency was edited.
        val base = main.amount.takeIf { owner.id == main.id || owner.currency == main.currency }
        val wanted = draft.fee?.takeIf { eligible }
        when {
            link != null && (draft.removeFee || !eligible) -> {
                fee?.let { remove(it) }
                dao.deleteFeeLink(link.mainId)
            }

            wanted != null && fee == null -> {
                link?.let { dao.deleteFeeLink(it.mainId) }
                val feeRow = newFeeRow(
                    owner.copy(date = main.date, status = main.status),
                    base ?: owner.amount,
                    wanted
                )
                dao.upsert(feeRow)
                dao.upsertFeeLink(
                    TransactionFeeLinkEntity(
                        owner.id,
                        feeRow.id,
                        wanted.spec.mode.wireName,
                        wanted.spec.value,
                        wanted.spec.fixed
                    )
                )
            }

            wanted != null && fee != null -> {
                dao.upsert(
                    fee.following(
                        owner,
                        base,
                        main,
                        wanted.spec,
                        wanted.description,
                        wanted.notes,
                        wanted.categoryId
                    )
                )
                dao.upsertFeeLink(
                    link.copy(
                        mode = wanted.spec.mode.wireName,
                        value = wanted.spec.value,
                        fixedValue = wanted.spec.fixed
                    )
                )
            }

            link != null && fee != null -> {
                val followed = fee.following(
                    owner,
                    base,
                    main,
                    FeeSpec(FeeMode.fromWire(link.mode), link.value, link.fixedValue),
                    null,
                    null
                )
                if (followed != fee) dao.upsert(followed)
            }
            // The fee was deleted elsewhere: nothing left to follow.
            link != null -> dao.deleteFeeLink(link.mainId)
        }
    }

    /** The fee link of [row] or, for a transfer, of its other side (the fee sits on the side money left). */
    private suspend fun feeLinkAround(row: TransactionEntity): TransactionFeeLinkEntity? =
        dao.feeLinkOf(row.id) ?: row.transferPairId?.let { pair ->
            dao.counterpart(pair, row.id)?.let { dao.feeLinkOf(it.id) }
        }

    /** A transfer's debit side, where a new fee goes; any other row is itself. */
    private suspend fun TransactionEntity.moneyOutSide(): TransactionEntity =
        transferPairId?.takeIf { type == TransactionType.CREDIT.wireName }
            ?.let { dao.counterpart(it, id) } ?: this

    /**
     * The fee after its transaction changed: on [owner]'s account and currency, dated like [main], and
     * the amount its rule gives on [base] (`null` keeps the amount).
     */
    private fun TransactionEntity.following(
        owner: TransactionEntity,
        base: java.math.BigDecimal?,
        main: TransactionEntity,
        spec: FeeSpec,
        description: String?,
        notes: String?,
        /** A category picked for the fee (the lock off); `null` keeps the fee's own. */
        categoryId: String? = null,
    ): TransactionEntity {
        // On the same card as its transaction, the fee counts on the same bill.
        val billDate =
            if (owner.accountId == main.accountId) main.effectiveBillDate else effectiveBillDate
        val next = copy(
            accountId = owner.accountId,
            currency = owner.currency,
            amount = base?.let(spec::amountFor) ?: amount,
            date = main.date,
            effectiveBillDate = billDate,
            listDate = reportingDate ?: billDate ?: main.date,
            pendingBillDate = pendingBillDate || billDate != effectiveBillDate,
            status = main.status,
            description = description?.trim() ?: this.description,
            notes = notes?.trim()?.ifEmpty { null } ?: this.notes,
            categoryId = categoryId ?: this.categoryId,
        )
        if (next == this) return this
        return next.queuedFrom(this)
    }

    /**
     * [this], edited from [before], waiting to reach Securo: still a create if it never got there,
     * else an update that keeps the fields of Securo's copy, so the push sends only what changed.
     */
    private fun TransactionEntity.queuedFrom(before: TransactionEntity): TransactionEntity = copy(
        syncState = if (before.syncState == SyncState.PENDING_CREATE) SyncState.PENDING_CREATE else SyncState.PENDING_UPDATE,
        syncError = null,
        syncedFields = before.syncedFields
            ?: before.takeIf { it.syncState == SyncState.SYNCED }?.patchFields()?.toString(),
    )

    /** A fee is an expense on [main]'s account, worked out on [base]: in "Taxes & Fees" unless another category was picked. */
    private suspend fun newFeeRow(
        main: TransactionEntity,
        base: java.math.BigDecimal,
        fee: FeeDraft
    ): TransactionEntity = newRow(
        accountId = main.accountId,
        type = TransactionType.DEBIT,
        amount = fee.spec.amountFor(base),
        description = fee.description,
        date = LocalDate.parse(main.date),
        categoryId = fee.categoryId ?: feeCategoryId(),
        notes = fee.notes,
        status = TransactionStatus.fromWire(main.status),
        source = TransactionSource.MANUAL,
    ).copy(currency = main.currency, localOrder = main.localOrder - 1)
        .withBillDate(main.effectiveBillDate?.let(LocalDate::parse))

    /**
     * The id of "Taxes & Fees", created when it's missing. `null` offline: the fee is saved without
     * a category and gets it on the next sync ([categorizeFees]).
     */
    private suspend fun feeCategoryId(): String? = feeCategoryMutex.withLock {
        categoriesRepository.observeCategories().first().firstOrNull { it.isFeeCategory }
            ?.let { return@withLock it.id }
        when (val created = categoriesRepository.createCategory(
            CategoryDraft(
                FeeCategory.NAME,
                FeeCategory.ICON,
                FeeCategory.COLOR,
                groupId = null
            )
        )) {
            is CategoriesResult.Success -> created.value
            is CategoriesResult.Failure -> null
        }
    }

    /** Fees saved offline, before "Taxes & Fees" existed, get it now. */
    private suspend fun categorizeFees() {
        val uncategorized = dao.feeLinks().mapNotNull { dao.get(it.feeId) }
            .filter { it.categoryId == null && it.syncState != SyncState.PENDING_DELETE }
        if (uncategorized.isEmpty()) return
        val categoryId = feeCategoryId() ?: return
        uncategorized.forEach {
            dao.upsert(it.copy(categoryId = categoryId).queuedFrom(it))
        }
    }

    override suspend fun delete(id: String, scope: SeriesScope) {
        val row = dao.get(id) ?: return
        deleteRow(row, scope)
        syncRequester.requestSync()
    }

    override suspend fun holdForDelete(id: String) {
        val row = dao.get(id) ?: return
        val hidden = buildSet {
            add(id)
            row.transferPairId?.let { dao.counterpart(it, id) }?.let { add(it.id) }
            feeLinkAround(row)?.let { add(it.feeId) }
        }
        heldIn[id] = PinnedWorkspace.current() ?: sessionManager.activeTarget()
        held.update { it + (id to hidden) }
    }

    override suspend fun deleteHeld(id: String) {
        if (id !in held.value) return
        // In the workspace it was held in, even after a switch (the active one has other rows).
        val target = heldIn.remove(id) ?: sessionManager.activeTarget()
        // Deleted first, shown again after: the rows never flash back in between.
        PinnedWorkspace.pin(target) { delete(id, SeriesScope.THIS) }
        held.update { it - id }
    }

    override fun releaseHeld(id: String) {
        heldIn.remove(id)
        held.update { it - id }
    }

    override suspend fun setCategory(ids: Collection<String>, categoryId: String?): BulkResult =
        bulkEdit(
            ids = ids,
            countUnchanged = true,
            skipReason = { row ->
                when {
                    row.transferPairId != null || row.transferToAccountId != null -> BulkSkipReason.TRANSFER
                    // A fee tied to its transaction stays in "Taxes & Fees".
                    dao.feeLinkFor(row.id) != null -> BulkSkipReason.FEE
                    row.categoryLinesJson != null -> BulkSkipReason.CATEGORY_SPLIT
                    else -> null
                }
            },
        ) { it.copy(categoryId = categoryId) }

    override suspend fun addTags(ids: Collection<String>, tags: List<String>): BulkResult =
        bulkEdit(ids, countUnchanged = false) { it.copy(notes = NoteTags.add(it.notes, tags)) }

    override suspend fun markPosted(ids: Collection<String>): BulkResult =
        bulkEdit(ids, countUnchanged = false) { row ->
            if (row.source == TransactionSource.SYNC.wireName) row else row.copy(status = TransactionStatus.POSTED.wireName)
        }

    override suspend fun removeTags(ids: Collection<String>, tags: List<String>): BulkResult =
        bulkEdit(ids, countUnchanged = false) { it.copy(notes = NoteTags.remove(it.notes, tags)) }

    override suspend fun addToGroup(ids: Collection<String>, split: TransactionSplit): BulkResult {
        val json = split.toSplitJson()
        return bulkEdit(
            ids = ids,
            countUnchanged = false,
            skipReason = { row ->
                when {
                    row.transferPairId != null || row.transferToAccountId != null -> BulkSkipReason.TRANSFER
                    dao.feeLinkFor(row.id) != null -> BulkSkipReason.FEE
                    row.installmentInfo() != null -> BulkSkipReason.INSTALLMENT
                    // Like Securo: a split already made is never replaced.
                    splitFromJson(row.splitJson) != null -> BulkSkipReason.ALREADY_SPLIT
                    else -> null
                }
            },
        ) { it.copy(splitJson = json, pendingSplit = true) }
    }

    /** Tracked: Securo's answer is stored, so it must land in the workspace it was asked in. */
    override suspend fun linkAsTransfer(
        debitId: String,
        creditId: String
    ): TransactionsResult<Unit> =
        activity.track { linkTransfer(debitId, creditId) }

    private suspend fun linkTransfer(debitId: String, creditId: String): TransactionsResult<Unit> {
        val debit = dao.get(debitId)
        val credit = dao.get(creditId)
        if (debit == null || credit == null || !linkable(
                debit,
                credit
            )
        ) return TransactionsResult.Failure(TransactionsError.REJECTED)
        return when (val result = remote.linkTransfer(debitId, creditId)) {
            is TransactionsResult.Failure -> result
            is TransactionsResult.Success -> {
                // Only the pair changes on Securo; shown at once, the next sync brings the rest.
                val pairId = result.value ?: UUID.randomUUID().toString()
                listOf(debitId, creditId).forEach { id ->
                    dao.get(id)?.let { dao.upsert(it.copy(transferPairId = pairId)) }
                }
                announceServerChanges()
                syncRequester.requestSync()
                TransactionsResult.Success(Unit)
            }
        }
    }

    /** Tracked: Securo clears the mark, and the cleared state is stored in that workspace. */
    override suspend fun markReviewed(id: String): TransactionsResult<Unit> = activity.track {
        when (val result = remote.markRead(id)) {
            is TransactionsResult.Failure -> result
            is TransactionsResult.Success -> {
                dao.get(id)?.let { dao.upsert(it.copy(isRead = true)) }
                TransactionsResult.Success(Unit)
            }
        }
    }

    override suspend fun markAllReviewed(): TransactionsResult<Int> = activity.track {
        when (val result = remote.markAllRead()) {
            is TransactionsResult.Failure -> result
            is TransactionsResult.Success -> {
                // The server cleared this workspace's rows; a sync fixes any shared ones it kept.
                dao.markAllRead()
                announceServerChanges()
                syncRequester.requestSync()
                TransactionsResult.Success(result.value)
            }
        }
    }

    /** Securo's rules for linking, plus synced: a pending edit would reach Securo as a transfer edit. */
    private fun linkable(debit: TransactionEntity, credit: TransactionEntity): Boolean =
        listOf(
            debit,
            credit
        ).all { it.syncState == SyncState.SYNCED && !it.isShared && it.transferPairId == null && it.transferToAccountId == null } &&
                debit.accountId != credit.accountId &&
                debit.type == TransactionType.DEBIT.wireName &&
                credit.type == TransactionType.CREDIT.wireName

    /** Tracked like [linkAsTransfer]: both sides Securo answers are stored. */
    override suspend fun createTransferCounterpart(
        id: String,
        toAccountId: String
    ): TransactionsResult<Unit> = activity.track {
        val anchor = dao.get(id)?.takeIf {
            it.syncState == SyncState.SYNCED && !it.isShared && it.transferPairId == null && it.transferToAccountId == null && it.accountId != toAccountId
        } ?: return@track TransactionsResult.Failure(TransactionsError.REJECTED)
        when (val result = remote.createCounterpart(id, toAccountId)) {
            is TransactionsResult.Failure -> result
            is TransactionsResult.Success -> {
                // The new side sits with the row it mirrors (same day) until the month downloads again.
                dao.storeDownloaded(result.value.map { if (it.id == id) it else it.copy(localOrder = anchor.localOrder) })
                announceServerChanges()
                syncRequester.requestSync()
                TransactionsResult.Success(Unit)
            }
        }
    }

    /** Tracked: the matches are stored, so they must land in the workspace they were asked in. */
    override suspend fun loanPayment(id: String): TransactionsResult<LoanPayment> = remote.loanPayment(id)

    // The loans' balances change with the principal: the next sync brings them.
    override suspend fun saveLoanPayment(id: String, parts: List<LoanPartDraft>): TransactionsResult<LoanPayment> =
        remote.saveLoanPayment(id, parts).also { if (it is TransactionsResult.Success) syncRequester.requestSync() }

    override suspend fun reimbursements(id: String): TransactionsResult<TransactionReimbursements> = remote.reimbursements(id)

    override suspend fun saveReimbursements(
        anchorId: String,
        allocations: List<ReimbursementDraft>,
    ): TransactionsResult<TransactionReimbursements> =
        remote.saveReimbursements(anchorId, allocations).also { if (it is TransactionsResult.Success) syncRequester.requestSync() }

    override suspend fun reimbursementCandidates(id: String, side: ReimbursementSide, query: String?) =
        remote.reimbursementCandidates(id, side, query)

    override suspend fun removeLoanPayment(id: String): TransactionsResult<Unit> =
        remote.removeLoanPayment(id).also { if (it is TransactionsResult.Success) syncRequester.requestSync() }

    override suspend fun searchServer(query: String): TransactionsResult<ServerMatches> =
        activity.track {
            val text = query.trim()
            if (text.isEmpty()) return@track TransactionsResult.Success(
                ServerMatches(
                    emptyList(),
                    0
                )
            )
            when (val result = remote.search(text, SERVER_SEARCH_LIMIT)) {
                is TransactionsResult.Failure -> result
                is TransactionsResult.Success -> {
                    recentSearch.lastAtMillis = clock.nowMillis()
                    dao.storeDownloaded(result.value.rows)
                    TransactionsResult.Success(
                        ServerMatches(
                            result.value.rows.map { it.id },
                            result.value.total
                        )
                    )
                }
            }
        }

    /**
     * Applies [edit] to each row of [ids] and queues it like a single edit. Shared rows, and those
     * [skipReason] names, are skipped; rows [edit] leaves as they were count only with [countUnchanged].
     */
    private suspend fun bulkEdit(
        ids: Collection<String>,
        countUnchanged: Boolean,
        skipReason: suspend (TransactionEntity) -> BulkSkipReason? = { null },
        edit: (TransactionEntity) -> TransactionEntity,
    ): BulkResult {
        var changed = 0
        var wrote = false
        val skipped = mutableMapOf<BulkSkipReason, Int>()
        for (id in ids.distinct()) {
            val row = dao.get(id)?.takeIf { it.syncState != SyncState.PENDING_DELETE } ?: continue
            val reason = if (row.isShared) BulkSkipReason.SHARED else skipReason(row)
            if (reason != null) {
                skipped.merge(reason, 1, Int::plus)
                continue
            }
            val edited = edit(row)
            if (edited == row) {
                if (countUnchanged) changed++
                continue
            }
            dao.upsert(edited.queuedFrom(row))
            changed++
            wrote = true
        }
        if (wrote) syncRequester.requestSync()
        return BulkResult(changed, skipped)
    }

    override suspend fun deleteAll(ids: Collection<String>): BulkResult {
        // Read first: deleting one row can take another selected one with it (a transfer's other side, a fee).
        val rows = ids.distinct().mapNotNull { dao.get(it) }
            .filter { it.syncState != SyncState.PENDING_DELETE }
        val skipped = mutableMapOf<BulkSkipReason, Int>()
        var deleted = 0
        for (row in rows) {
            if (row.isShared) {
                skipped.merge(BulkSkipReason.SHARED, 1, Int::plus)
                continue
            }
            dao.get(row.id)?.takeIf { it.syncState != SyncState.PENDING_DELETE }
                ?.let { deleteRow(it, SeriesScope.THIS) }
            deleted++
        }
        if (deleted > 0) syncRequester.requestSync()
        return BulkResult(deleted, skipped)
    }

    /** Deletes [row] on the device (queued for Securo unless it never got there), with its fee and its transfer's other side. */
    private suspend fun deleteRow(row: TransactionEntity, scope: SeriesScope) {
        val id = row.id
        // Deleting a transaction (either side of a transfer) deletes its fee; deleting a fee only unties it.
        feeLinkAround(row)?.let { link ->
            dao.get(link.feeId)?.let { remove(it) }
            dao.deleteFeeLink(link.mainId)
        }
        dao.feeLinkFor(id)?.let { dao.deleteFeeLink(it.mainId) }
        // Files still waiting to upload go with it.
        attachmentQueue.dropFor(id)
        if (row.isLocalOnly) {
            dao.delete(id)
            return
        }
        dao.upsert(
            row.copy(
                syncState = SyncState.PENDING_DELETE,
                syncError = null,
                pendingScope = scope.wireName.takeIf { row.installmentSeriesId != null && scope != SeriesScope.THIS },
            ),
        )
        // Securo deletes both sides of a transfer; hide the other one now too.
        row.transferPairId?.let { pairId ->
            dao.counterpart(pairId, row.id)?.let {
                dao.upsert(
                    it.copy(
                        syncState = SyncState.PENDING_DELETE,
                        syncError = null
                    )
                )
            }
        }
    }

    /** A single row: gone if the server never saw it, else waiting to be deleted there. */
    private suspend fun remove(row: TransactionEntity) {
        attachmentQueue.dropFor(row.id)
        if (row.isLocalOnly) {
            dao.delete(row.id)
        } else {
            dao.upsert(row.copy(syncState = SyncState.PENDING_DELETE, syncError = null))
        }
    }

    override suspend fun unlinkRecurring(id: String) {
        val row = dao.get(id) ?: return
        // Rows made offline are never linked; a shared row isn't the user's to change.
        if (row.recurringTransactionId == null || row.isLocalOnly || row.isShared) return
        dao.upsert(
            row.copy(recurringTransactionId = null, pendingUnlinkRecurring = true).queuedFrom(row),
        )
        syncRequester.requestSync()
    }

    override suspend fun discardLocalChanges(id: String) {
        val row = dao.get(id) ?: return
        if (row.isLocalOnly) {
            dao.feeLinkOf(id)?.let { link ->
                dao.get(link.feeId)?.let { remove(it) }
                dao.deleteFeeLink(id)
            }
            attachmentQueue.dropFor(id)
            dao.delete(id)
        } else {
            dao.upsert(
                row.copy(
                    syncState = SyncState.SYNCED,
                    syncError = null,
                    pendingScope = null,
                    pendingUnlinkRecurring = false,
                    syncedFields = null,
                )
            )
            refresh(LocalDate.parse(row.listDate))
        }
    }

    private suspend fun newRow(
        accountId: String,
        type: TransactionType,
        amount: java.math.BigDecimal,
        description: String,
        date: LocalDate,
        categoryId: String?,
        notes: String?,
        status: TransactionStatus,
        source: TransactionSource,
    ): TransactionEntity {
        val currency = accountsRepository.observeAccount(accountId).first()?.currency
            ?: accountsRepository.primaryCurrency.first()
            ?: CurrencyCode(DEFAULT_CURRENCY)
        return TransactionEntity(
            id = TransactionEntity.LOCAL_ID_PREFIX + UUID.randomUUID(),
            accountId = accountId,
            categoryId = categoryId,
            description = description.trim(),
            amount = amount.abs().setScale(Money.SCALE, RoundingMode.HALF_EVEN),
            currency = currency.value,
            date = date.toString(),
            listDate = date.toString(),
            effectiveBillDate = null,
            type = type.wireName,
            source = source.wireName,
            status = status.wireName,
            notes = notes?.trim()?.ifEmpty { null },
            payeeName = null,
            amountPrimary = null,
            fxFallback = false,
            transferPairId = null,
            attachmentCount = 0,
            installmentNumber = null,
            totalInstallments = null,
            installmentSeriesId = null,
            recurringTransactionId = null,
            isIgnored = false,
            excludeFromPnl = false,
            isShared = false,
            categoryNeutral = false,
            syncState = SyncState.PENDING_CREATE,
            localOrder = clock.nowMillis(),
        )
    }

    /** Downloads the months from [firstMonth] to [lastMonth] (first days), one request range. */
    private suspend fun pull(
        firstMonth: LocalDate,
        lastMonth: LocalDate
    ): TransactionsResult<Unit> {
        val to = lastMonth.plus(DatePeriod(months = 1)).minus(DatePeriod(days = 1))
        return when (val result = remote.fetchRange(firstMonth.toString(), to.toString())) {
            is TransactionsResult.Failure -> result
            is TransactionsResult.Success -> {
                // Securo lists each day newest first (by when rows were created); keep that order
                // instead of sorting a day by description, which floated "Fee: …" rows to the top.
                val rows = result.value
                dao.replaceRange(
                    firstMonth.toString(),
                    to.toString(),
                    rows.mapIndexed { index, row -> row.copy(localOrder = (rows.size - index).toLong()) })
                var month = firstMonth
                while (month <= lastMonth) {
                    dao.upsertMonth(TransactionMonthEntity(month.toString(), clock.nowMillis()))
                    month = month.plus(DatePeriod(months = 1))
                }
                TransactionsResult.Success(Unit)
            }
        }
    }

    /**
     * Pushes every local change; returns a failure only when the whole sync should stop. Once Securo
     * has taken any, the accounts are downloaded again: their balances are the server's, and the
     * accounts sync runs alongside this one, so it may have read them before these changes arrived.
     */
    private suspend fun push(): TransactionsResult.Failure? {
        var sent = false
        try {
            val failure = pushPending { sent = true }
            // Rows first: a queued file needs its transaction's server id.
            if (failure == null) attachmentQueue.upload()
            return failure
        } finally {
            if (sent) {
                announceServerChanges()
                withContext(NonCancellable) { accountsRepository.refresh() }
            }
        }
    }

    /**
     * Tells the screens (the Dashboard refetches its month) that Securo's figures changed, unless
     * this work is pinned to a workspace that isn't the active one (the sync pushing or downloading
     * it): the screens show the active workspace, whose figures didn't change.
     */
    private fun announceServerChanges() {
        val pinned = PinnedWorkspace.current()
        if (pinned == null || pinned == sessionManager.activeTarget()) _serverChanges.tryEmit(Unit)
    }

    /** Sends each pending row; [onSent] after each one Securo accepted. */
    private suspend fun pushPending(onSent: () -> Unit): TransactionsResult.Failure? {
        for (row in dao.pending()) {
            // A row may be gone already (e.g. the other side of a deleted transfer).
            val current = dao.get(row.id) ?: continue
            val result: TransactionsResult<*> = when (current.syncState) {
                SyncState.PENDING_CREATE -> remote.create(current).also { created ->
                    if (created is TransactionsResult.Success) dao.replace(
                        current.id,
                        created.value
                    )
                }

                SyncState.PENDING_UPDATE -> remote.update(current).also { updated ->
                    if (updated is TransactionsResult.Success) dao.upsert(updated.value)
                }

                SyncState.PENDING_DELETE -> remote.delete(current.id, current.pendingScope)
                    .also { deleted ->
                        if (deleted is TransactionsResult.Success) dao.delete(current.id)
                    }

                SyncState.SYNCED, SyncState.CONFLICT -> continue
            }
            if (result !is TransactionsResult.Failure) {
                onSent()
                continue
            }
            when (result.error) {
                TransactionsError.OFFLINE, TransactionsError.UNTRUSTED_CERTIFICATE, TransactionsError.SERVER_ERROR, TransactionsError.TOO_LARGE, TransactionsError.UNSUPPORTED -> return result
                TransactionsError.NOT_FOUND -> dao.delete(current.id)
                TransactionsError.REJECTED, TransactionsError.READ_ONLY -> dao.upsert(
                    current.copy(
                        syncState = SyncState.CONFLICT,
                        syncError = result.message ?: result.error.name
                    ),
                )
            }
        }
        return null
    }

    private class MappingContext(
        val accounts: Map<String, Account>,
        val categories: Map<String, Category>,
        val primary: CurrencyCode?,
        links: List<TransactionFeeLinkEntity>,
    ) {
        val feeByMain = links.associateBy { it.mainId }
        val mainByFee = links.associate { it.feeId to it.mainId }
    }

    private fun TransactionEntity.toModel(
        context: MappingContext,
        counterpart: TransactionEntity?
    ): Transaction {
        val category = categoryId?.let(context.categories::get)
        val currency = CurrencyCode(currency)
        val lines = categoryLinesFromJson(categoryLinesJson).map { line ->
            CategoryLine(
                line.categoryId,
                context.categories[line.categoryId]?.name,
                Money(line.amount, currency),
                line.sharePct,
            )
        }
        val primaryAmount =
            amountPrimary?.takeIf { context.primary != null && context.primary != currency }
        return Transaction(
            id = id,
            accountId = accountId,
            accountName = context.accounts[accountId]?.name,
            categoryId = categoryId,
            // A split row names its parts ("Food + Health"), so lists don't read it as uncategorized.
            categoryName = category?.name ?: lines.mapNotNull { it.categoryName }
                .takeIf { it.isNotEmpty() }?.joinToString(" + "),
            categoryColor = category?.color,
            categoryIcon = category?.icon,
            description = description,
            amount = Money(amount, currency),
            type = TransactionType.fromWire(type),
            status = TransactionStatus.fromWire(status),
            source = TransactionSource.fromWire(source),
            date = LocalDate.parse(date),
            listDate = LocalDate.parse(listDate),
            notes = notes,
            payeeName = payeeName,
            payeeId = payeeId,
            split = splitFromJson(splitJson),
            categoryLines = lines,
            amountInPrimaryCurrency = primaryAmount?.let { Money(it, context.primary!!) },
            isFxEstimate = fxFallback,
            transfer = when {
                transferToAccountId != null -> TransferInfo(
                    pairId = null,
                    counterpartAccountId = transferToAccountId,
                    counterpartAccountName = context.accounts[transferToAccountId]?.name,
                    counterpartAmount = transferToAmount?.let { received ->
                        context.accounts[transferToAccountId]?.currency?.let { Money(received, it) }
                    },
                )

                transferPairId != null -> TransferInfo(
                    pairId = transferPairId,
                    counterpartAccountId = counterpart?.accountId,
                    counterpartAccountName = counterpart?.accountId?.let { context.accounts[it]?.name },
                    counterpartId = counterpart?.takeIf { it.syncState != SyncState.PENDING_DELETE }?.id,
                    counterpartAmount = counterpart?.let {
                        Money(
                            it.amount,
                            CurrencyCode(it.currency)
                        )
                    },
                )

                else -> null
            },
            installment = installmentInfo(),
            attachmentCount = attachmentCount,
            isRecurring = recurringTransactionId != null,
            isIgnored = isIgnored,
            excludeFromReports = excludeFromPnl,
            isShared = isShared,
            categoryIsNeutral = category?.let { !it.countsAsSpending } ?: categoryNeutral,
            syncState = syncState,
            syncError = syncError,
            recurringId = recurringTransactionId,
            isFlagged = isFlagged,
            flagDueDate = flagDueDate?.let(LocalDate::parse),
            flagNote = flagNote,
            cardMaskedNumber = cardMaskedNumber,
            isPaid = isPaid,
            isRead = isRead,
            reimbursement = ReimbursementRole.fromWire(reimbursementRole)?.let { role ->
                ReimbursementLink(role, reimbursementNet, reimbursementUnallocated)
            },
            reimbursementsSupported = serverLinksReimbursements,
            fee = feeLink(context, counterpart)?.let {
                FeeSpec(
                    FeeMode.fromWire(it.mode),
                    it.value,
                    it.fixedValue
                )
            },
            feeId = feeLink(context, counterpart)?.feeId,
            feeOfId = context.mainByFee[id],
            fxRate = fxRateUsed,
            originalDescription = originalDescription,
            renameSupported = serverKeepsOriginal,
            billDate = effectiveBillDate?.let(LocalDate::parse),
            reportingDate = reportingDate?.let(LocalDate::parse),
        )
    }

    /** This row's fee link, or its transfer counterpart's (the fee hangs on the side money left). */
    private fun TransactionEntity.feeLink(
        context: MappingContext,
        counterpart: TransactionEntity?
    ) =
        context.feeByMain[id] ?: counterpart?.let { context.feeByMain[it.id] }

    private companion object {
        const val DEFAULT_CURRENCY = "USD"
        const val WINDOW_MONTHS = 2

        /** A server search brings the newest matches only (one page). */
        const val SERVER_SEARCH_LIMIT = 100
    }
}

private fun LocalDate.firstOfMonth() = LocalDate(year, month, 1)

private fun TransactionEntity.installmentInfo(): InstallmentInfo? {
    val number = installmentNumber
    val total = totalInstallments
    val localCount = installmentCount
    return when {
        number != null && total != null -> InstallmentInfo(number, total, installmentSeriesId)
        localCount != null -> InstallmentInfo(1, localCount, null)
        else -> null
    }
}
