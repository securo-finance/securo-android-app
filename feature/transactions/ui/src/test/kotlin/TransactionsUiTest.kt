package com.usesecuro.feature.transactions.ui

import com.usesecuro.feature.transactions.repositoryapi.TransactionsError
import com.usesecuro.feature.transactions.ui.editor.TransactionForm
import com.usesecuro.feature.transactions.testing.FakeAttachmentQueue
import com.usesecuro.feature.transactions.testing.FakeTransactionAttachmentsRepository
import com.usesecuro.core.testing.files.FakeDocumentFiles
import kotlinx.coroutines.Dispatchers
import com.usesecuro.feature.settings.testing.FakeSettingsRepository
import com.usesecuro.feature.groups.testing.FakeGroupsRepository
import com.usesecuro.feature.groups.testing.FakeGroupsRepository.Companion.group
import com.usesecuro.feature.transactions.repositoryapi.ReimbursementLink
import com.usesecuro.feature.transactions.repositoryapi.ReimbursementRole
import com.usesecuro.feature.transactions.repositoryapi.SplitMethod
import com.usesecuro.feature.transactions.repositoryapi.SplitShare
import com.usesecuro.feature.transactions.repositoryapi.TransactionSplit
import com.usesecuro.feature.payees.testing.FakePayeesRepository
import com.usesecuro.feature.payees.testing.FakePayeesRepository.Companion.payee
import com.usesecuro.core.model.CurrencyCode
import com.usesecuro.core.model.Money
import com.usesecuro.core.model.SupportedCurrency
import com.usesecuro.core.testing.util.MainDispatcherRule
import com.usesecuro.feature.accounts.testing.FakeAccountsRepository
import com.usesecuro.feature.accounts.testing.FakeAccountsRepository.Companion.account
import com.usesecuro.feature.auth.testing.FakeAuthRepository
import com.usesecuro.feature.categories.testing.FakeCategoriesRepository
import com.usesecuro.feature.categories.testing.FakeCategoriesRepository.Companion.category
import com.usesecuro.feature.recurring.repositoryapi.RecurringFrequency
import com.usesecuro.feature.recurring.repositoryapi.RecurringType
import com.usesecuro.feature.recurring.testing.FakeRecurringRepository
import com.usesecuro.feature.transactions.repositoryapi.FeeMode
import com.usesecuro.feature.transactions.repositoryapi.FeeSpec
import com.usesecuro.feature.transactions.repositoryapi.InstallmentInfo
import com.usesecuro.feature.transactions.repositoryapi.SeriesScope
import com.usesecuro.feature.transactions.repositoryapi.TransactionSource
import com.usesecuro.feature.transactions.repositoryapi.TransactionStatus
import com.usesecuro.feature.transactions.repositoryapi.TransactionType
import com.usesecuro.feature.transactions.repositoryapi.TransferInfo
import com.usesecuro.feature.transactions.testing.FakeTransactionsRepository
import com.usesecuro.feature.transactions.testing.FakeTransactionsRepository.Companion.transaction
import com.usesecuro.feature.transactions.ui.editor.TransactionEditorViewModel
import com.usesecuro.feature.transactions.ui.editor.TransactionFormError
import com.usesecuro.feature.transactions.ui.editor.TransactionKind
import com.usesecuro.feature.transactions.ui.editor.withAmount
import com.usesecuro.feature.transactions.ui.editor.withConvertedAmount
import com.usesecuro.feature.transactions.ui.editor.withCurrency
import com.usesecuro.feature.transactions.ui.editor.withFxRate
import java.math.BigDecimal
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDate
import kotlinx.datetime.toKotlinLocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class TransactionsUiTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val repository = FakeTransactionsRepository()
    private val accounts = FakeAccountsRepository()
    private val categories = FakeCategoriesRepository()
    private val recurring = FakeRecurringRepository()
    private val brl = CurrencyCode("BRL")
    private val september = LocalDate(2026, 9, 1)

    private val transferOut = transaction(
        "out",
        type = TransactionType.DEBIT,
        accountId = "wallet",
        transfer = TransferInfo("p", "bank", "Bank"),
        categoryId = null
    )
    private val transferIn = transaction(
        "in",
        type = TransactionType.CREDIT,
        accountId = "bank",
        transfer = TransferInfo("p", "wallet", "Wallet"),
        categoryId = null
    )

    // --- Presentation ---

    @Test
    fun onlyTheUnreviewedFilterCountsAsTheTriage() {
        assertTrue(TransactionFilters(unreadOnly = true).isOnlyUnreviewed)
        // With anything else on, an empty list may just be the other filters hiding rows.
        assertFalse(TransactionFilters(unreadOnly = true, query = "rent").isOnlyUnreviewed)
        assertFalse(TransactionFilters(unreadOnly = true, accountId = "bank").isOnlyUnreviewed)
        assertFalse(TransactionFilters(unreadOnly = true, flaggedOnly = true).isOnlyUnreviewed)
        assertFalse(TransactionFilters().isOnlyUnreviewed)
    }

    @Test
    fun transfersShowOnceFromTheFilteredAccountsSide() {
        assertEquals(
            listOf("out"),
            collapseTransfers(listOf(transferOut, transferIn), accountId = null).map { it.id })
        assertEquals(
            listOf("in"),
            collapseTransfers(listOf(transferOut, transferIn), accountId = "bank").map { it.id })
        // A side alone stays.
        assertEquals(
            listOf("in"),
            collapseTransfers(listOf(transferIn), accountId = null).map { it.id })
    }

    @Test
    fun totalsLeaveOutTransfersIgnoredAndForeignAmountsWithoutRate() {
        val rows = listOf(
            transaction("salary", amount = "3000", type = TransactionType.CREDIT),
            transaction("rent", amount = "1000"),
            transaction("ignored", amount = "50", isIgnored = true),
            transaction("usd", amount = "20", currency = "USD"),
            transferOut,
            transferIn,
        )

        val p = buildPresentation(rows, TransactionFilters(), brl)

        assertEquals(BigDecimal("3000.00"), p.income.amount)
        assertEquals(BigDecimal("1000.00"), p.expense.amount)
        assertEquals(BigDecimal("2000.00"), p.net.amount)
        assertEquals(5, p.count)
    }

    @Test
    fun reimbursementFilterKeepsRowsByTheirSideOfALink() {
        val anchor = transaction(id = "dinner").copy(
            reimbursement = ReimbursementLink(ReimbursementRole.ANCHOR, net = BigDecimal("200.00")),
            reimbursementsSupported = true,
        )
        val counterpart = transaction(id = "pix", type = TransactionType.CREDIT).copy(
            reimbursement = ReimbursementLink(ReimbursementRole.COUNTERPART, unallocated = BigDecimal.ZERO),
            reimbursementsSupported = true,
        )
        val plain = transaction(id = "coffee").copy(reimbursementsSupported = true)
        val rows = listOf(anchor, counterpart, plain)
        fun ids(filter: ReimbursementFilter) =
            buildPresentation(rows, TransactionFilters(reimbursement = filter), brl).days.flatMap { it.transactions }.map { it.id }.toSet()

        assertEquals(setOf("dinner", "pix"), ids(ReimbursementFilter.LINKED))
        assertEquals(setOf("dinner"), ids(ReimbursementFilter.ANCHOR))
        assertEquals(setOf("pix"), ids(ReimbursementFilter.COUNTERPART))
        assertEquals(setOf("coffee"), ids(ReimbursementFilter.UNLINKED))
        assertTrue(buildPresentation(rows, TransactionFilters(), brl).reimbursementsSupported)
        assertTrue(counterpart.reimbursement!!.isFullyLinked)
    }

    @Test
    fun foreignAmountsUseTheirPrimaryValue() {
        val usd = transaction(
            "usd",
            amount = "20",
            currency = "USD"
        ).copy(amountInPrimaryCurrency = Money(BigDecimal("110.00"), brl))

        assertEquals(
            BigDecimal("110.00"),
            buildPresentation(listOf(usd), TransactionFilters(), brl).expense.amount
        )
    }

    @Test
    fun aSplitExpenseCountsYourShareNotTheWhole() {
        // A downloaded split row carries each member's amount; your share of the 100 is 40 (#1655).
        val split = TransactionSplit(
            SplitMethod.EXACT,
            listOf(
                SplitShare("m-you", BigDecimal("40.00")),
                SplitShare("m-a", BigDecimal("30.00")),
                SplitShare("m-b", BigDecimal("30.00")),
            ),
        )
        val rows = listOf(transaction("dinner", amount = "100.00").copy(split = split))

        val p = buildPresentation(rows, TransactionFilters(), brl, selfMemberIds = setOf("m-you"))

        assertEquals(BigDecimal("40.00"), p.expense.amount)
    }

    @Test
    fun aSplitKeepsTheWholeWhenYourMemberIsNotKnown() {
        val split = TransactionSplit(
            SplitMethod.EXACT,
            listOf(SplitShare("m-you", BigDecimal("40.00")), SplitShare("m-a", BigDecimal("60.00"))),
        )
        val rows = listOf(transaction("dinner", amount = "100.00").copy(split = split))

        // No self ids known: the total is never understated.
        assertEquals(BigDecimal("100.00"), buildPresentation(rows, TransactionFilters(), brl).expense.amount)
    }

    @Test
    fun aForeignSplitScalesItsPrimaryAmountByYourShare() {
        // 50 USD -> 250 BRL, your share 20 of 50; the footer counts 250 * 20/50 = 100 BRL.
        val split = TransactionSplit(
            SplitMethod.EXACT,
            listOf(SplitShare("m-you", BigDecimal("20.00")), SplitShare("m-a", BigDecimal("30.00"))),
        )
        val usd = transaction("usd", amount = "50", currency = "USD")
            .copy(amountInPrimaryCurrency = Money(BigDecimal("250.00"), brl), split = split)

        assertEquals(
            BigDecimal("100.00"),
            buildPresentation(listOf(usd), TransactionFilters(), brl, setOf("m-you")).expense.amount,
        )
    }

    @Test
    fun filtersAndSearchNarrowTheList() {
        val rows = listOf(
            transaction("coffee", description = "Café da manhã", categoryId = "food", isFlagged = true),
            transaction("uber", description = "Uber", categoryId = null),
            transaction(
                "salary",
                description = "Salary",
                type = TransactionType.CREDIT,
                status = TransactionStatus.PENDING
            ),
            transaction("rent", description = "Rent", categoryId = "food", isPaid = false),
            transaction("imported", description = "Imported", categoryId = "food", isRead = false),
            transferOut,
        )

        fun ids(filters: TransactionFilters) = buildPresentation(
            rows,
            filters,
            brl
        ).days.flatMap { day -> day.transactions.map { it.id } }

        // Accents and case do not matter.
        assertEquals(listOf("coffee"), ids(TransactionFilters(query = "CAFE")))
        assertEquals(
            listOf("uber"),
            ids(TransactionFilters(categoryId = TransactionFilters.UNCATEGORIZED))
        )
        assertEquals(listOf("salary"), ids(TransactionFilters(type = TypeFilter.INCOME)))
        assertEquals(listOf("out"), ids(TransactionFilters(type = TypeFilter.TRANSFER)))
        assertEquals(listOf("salary"), ids(TransactionFilters(pendingOnly = true)))
        assertEquals(listOf("coffee"), ids(TransactionFilters(flaggedOnly = true)))
        assertEquals(listOf("rent"), ids(TransactionFilters(unpaidOnly = true)))
        assertEquals(listOf("imported"), ids(TransactionFilters(unreadOnly = true)))
        // An account filter also shows transfers into it.
        assertEquals(listOf("out"), ids(TransactionFilters(accountId = "bank")))
    }

    @Test
    fun rowsAreGroupedByDay() {
        val rows = listOf(
            transaction("a", date = LocalDate(2026, 9, 12)),
            transaction("b", date = LocalDate(2026, 9, 12)),
            transaction("c", date = LocalDate(2026, 9, 3)),
        )

        val days = buildPresentation(rows, TransactionFilters(), brl).days

        assertEquals(listOf(LocalDate(2026, 9, 12), LocalDate(2026, 9, 3)), days.map { it.date })
        assertEquals(2, days.first().transactions.size)
    }

    // --- List ---

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun listRefreshesTheMonthAndFiltersOnTheDevice() = runTest {
        accounts.primaryCurrency.value = brl
        repository.transactions.value =
            listOf(transaction("a", description = "Market"), transaction("b", description = "Gas"))
        val viewModel = TransactionsViewModel(
            repository,
            accounts,
            categories,
            FakeGroupsRepository(),
            FakeDocumentFiles(),
            UnconfinedTestDispatcher(),
            settings = FakeSettingsRepository(),
        ) { september }
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.uiState.collect {} }
        advanceUntilIdle()
        assertEquals(listOf(september), repository.refreshedMonths)
        assertEquals(2, viewModel.uiState.value.presentation!!.count)

        viewModel.onFiltersChange(TransactionFilters(query = "gas"))
        advanceUntilIdle()

        assertEquals(1, viewModel.uiState.value.presentation!!.count)
        viewModel.selectMonth(LocalDate(2026, 8, 20))
        advanceUntilIdle()
        assertEquals(LocalDate(2026, 8, 1), repository.refreshedMonths.last())
    }

    // --- Editor ---

    private val auth = FakeAuthRepository()

    private val payees = FakePayeesRepository()

    private val groups = FakeGroupsRepository()

    private val settings = FakeSettingsRepository()

    private val attachmentQueue = FakeAttachmentQueue()

    private fun editor(
        id: String? = null,
        account: String? = null,
        duplicateOf: String? = null,
        pendingDelete: PendingTransactionDelete = PendingTransactionDelete(repository),
    ) =
        TransactionEditorViewModel(
            id,
            "2026-09-12",
            account,
            duplicateOf,
            repository,
            accounts,
            categories,
            recurring,
            auth,
            payees,
            groups,
            settings,
            Dispatchers.Main,
            attachmentQueue,
            FakeTransactionAttachmentsRepository(),
            FakeDocumentFiles(),
            pendingDelete,
        )

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun makeRecurringBuildsARuleFromTheSavedTransaction() = runTest {
        repository.transactions.value = listOf(
            transaction("salary", description = "Salary", amount = "2500.00", type = TransactionType.CREDIT)
        )
        val viewModel = editor(id = "salary")
        advanceUntilIdle()
        assertTrue(viewModel.uiState.value.canMakeRecurring)

        viewModel.makeRecurring(RecurringFrequency.QUARTERLY, endDate = null)
        advanceUntilIdle()

        val draft = recurring.created.single()
        assertEquals("Salary", draft.description)
        assertEquals(RecurringType.INCOME, draft.type)
        assertEquals(RecurringFrequency.QUARTERLY, draft.frequency)
        assertTrue(draft.skipFirst)
        assertTrue(viewModel.uiState.value.recurringCreated)
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun aSyncedTransferOffersItsOtherSideWhenItIsOnTheDevice() = runTest {
        val out =
            transferOut.copy(transfer = TransferInfo("p", "bank", "Bank", counterpartId = "in"))
        val into =
            transferIn.copy(transfer = TransferInfo("p", "wallet", "Wallet", counterpartId = "out"))
        repository.transactions.value = listOf(out, into)

        val fromOut = editor(id = "out")
        val fromIn = editor(id = "in")
        advanceUntilIdle()

        assertEquals("in", fromOut.uiState.value.otherSideId)
        assertEquals("out", fromIn.uiState.value.otherSideId)
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun noOtherSideForNonTransfersOfflineTransfersOrASideNotOnTheDevice() = runTest {
        repository.transactions.value = listOf(
            transaction("coffee"),
            // Created offline: one local row, no pair until the server links both sides.
            transaction(
                "local",
                accountId = "wallet",
                transfer = TransferInfo(null, "bank", "Bank"),
                categoryId = null
            ),
            // Synced, but the other side isn't cached.
            transferOut.copy(transfer = TransferInfo("p", "bank", "Bank", counterpartId = "in")),
        )

        val coffee = editor(id = "coffee")
        val local = editor(id = "local")
        val alone = editor(id = "out")
        advanceUntilIdle()

        assertEquals(null, coffee.uiState.value.otherSideId)
        assertEquals(null, local.uiState.value.otherSideId)
        assertEquals(null, alone.uiState.value.otherSideId)
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun suggestionsAppearOnceTypingPauses() = runTest {
        accounts.accounts.value = listOf(account(id = "wallet", name = "Wallet"))
        repository.transactions.value = listOf(
            transaction("g", description = "Groceries"),
            transaction("c", description = "Coffee")
        )
        val viewModel = editor()
        advanceUntilIdle()
        viewModel.onFormChange(viewModel.uiState.value.form.copy(description = "gro"))
        // Debounced: nothing until the pause has passed.
        assertTrue(viewModel.uiState.value.suggestions.isEmpty())
        advanceUntilIdle()
        assertEquals(
            listOf("Groceries"),
            viewModel.uiState.value.suggestions.map { it.description })
        viewModel.pickSuggestion(viewModel.uiState.value.suggestions.single())
        assertTrue(viewModel.uiState.value.suggestions.isEmpty())
        assertEquals("Groceries", viewModel.uiState.value.form.description)
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun attachmentsFollowPreferences() = runTest {
        accounts.accounts.value = listOf(account(id = "wallet", name = "Wallet"))
        val viewModel = editor()
        advanceUntilIdle()
        assertTrue(viewModel.uiState.value.attachmentsEnabled)
        settings.setAttachmentsEnabled(false)
        advanceUntilIdle()
        assertFalse(viewModel.uiState.value.attachmentsEnabled)
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun anExactSplitMustAddUpToTheAmount() = runTest {
        accounts.accounts.value = listOf(account(id = "wallet", name = "Wallet"))
        groups.groups.value = listOf(group("casa", "Casa"))
        val viewModel = editor(account = "wallet")
        advanceUntilIdle()
        // The only group is picked when the split is turned on.
        viewModel.onFormChange(
            viewModel.uiState.value.form.copy(
                description = "Dinner",
                amount = "100",
                split = true
            )
        )
        advanceUntilIdle()
        assertEquals("casa", viewModel.uiState.value.form.splitGroupId)

        var form = viewModel.uiState.value.form.copy(
            splitMethod = SplitMethod.EXACT,
            splitMembers = setOf("me", "ana"),
            splitAmounts = mapOf("me" to "30", "ana" to "60"),
        )
        viewModel.onFormChange(form)
        viewModel.save()
        advanceUntilIdle()
        assertTrue(TransactionFormError.SPLIT_AMOUNTS in viewModel.uiState.value.errors)
        assertTrue(repository.created.isEmpty())

        form = form.copy(splitAmounts = mapOf("me" to "30", "ana" to "70"))
        viewModel.onFormChange(form)
        viewModel.save()
        advanceUntilIdle()
        val split = repository.created.single().split!!
        assertEquals(SplitMethod.EXACT, split.method)
        assertEquals(
            listOf("me" to BigDecimal("30.00"), "ana" to BigDecimal("70.00")),
            split.shares.map { it.memberId to it.amount })
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun aFeesCategoryIsPickedOnlyWhileTheLockIsOff() = runTest {
        accounts.accounts.value = listOf(account(id = "wallet", name = "Wallet"))
        fun feeForm(form: TransactionForm) = form.copy(
            description = "Card",
            amount = "100",
            addFee = true,
            feeMode = FeeMode.FIXED,
            feeFixed = "2",
            feeCategoryId = "bank"
        )

        // Locked (the default): the fee goes to "Taxes & Fees", whatever the form holds.
        val locked = editor(account = "wallet")
        advanceUntilIdle()
        locked.onFormChange(feeForm(locked.uiState.value.form))
        locked.save()
        advanceUntilIdle()
        assertEquals(null, repository.created.last().fee?.categoryId)

        // Unlocked: the picked category is saved with the fee.
        settings.setLockFeeCategory(false)
        val unlocked = editor(account = "wallet")
        advanceUntilIdle()
        unlocked.onFormChange(feeForm(unlocked.uiState.value.form))
        unlocked.save()
        advanceUntilIdle()
        assertEquals("bank", repository.created.last().fee?.categoryId)
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun aSplitNeedsMembersAndPercentagesMakeAHundred() = runTest {
        accounts.accounts.value = listOf(account(id = "wallet", name = "Wallet"))
        groups.groups.value = listOf(group("casa", "Casa"), group("trip", "Trip"))
        val viewModel = editor(account = "wallet")
        advanceUntilIdle()
        viewModel.onFormChange(
            viewModel.uiState.value.form.copy(
                description = "Dinner",
                amount = "100",
                split = true
            )
        )
        viewModel.save()
        advanceUntilIdle()
        assertTrue(TransactionFormError.SPLIT_GROUP in viewModel.uiState.value.errors)

        viewModel.onFormChange(viewModel.uiState.value.form.copy(splitGroupId = "trip"))
        viewModel.save()
        advanceUntilIdle()
        assertTrue(TransactionFormError.SPLIT_MEMBERS in viewModel.uiState.value.errors)

        viewModel.onFormChange(
            viewModel.uiState.value.form.copy(
                splitMethod = SplitMethod.PERCENT,
                splitMembers = setOf("me", "ana"),
                splitPercents = mapOf("me" to "50", "ana" to "40")
            ),
        )
        viewModel.save()
        advanceUntilIdle()
        assertTrue(TransactionFormError.SPLIT_PERCENT in viewModel.uiState.value.errors)

        viewModel.onFormChange(
            viewModel.uiState.value.form.copy(
                splitPercents = mapOf(
                    "me" to "50",
                    "ana" to "50"
                )
            )
        )
        viewModel.save()
        advanceUntilIdle()
        assertEquals(SplitMethod.PERCENT, repository.created.single().split!!.method)
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun editingASplitShowsItsGroupAndAddsMembers() = runTest {
        accounts.accounts.value = listOf(account(id = "wallet", name = "Wallet"))
        groups.groups.value = listOf(group("casa", "Casa"))
        repository.transactions.value = listOf(
            transaction("t1", accountId = "wallet").copy(
                split = TransactionSplit(
                    SplitMethod.EQUAL,
                    listOf(SplitShare("me"), SplitShare("ana"))
                )
            ),
        )
        val viewModel = editor("t1")
        advanceUntilIdle()
        val form = viewModel.uiState.value.form
        assertTrue(form.split)
        assertEquals("casa", form.splitGroupId)
        assertEquals(setOf("me", "ana"), form.splitMembers)

        viewModel.addSplitMember("Bruno", "bruno@example.com")
        advanceUntilIdle()
        assertEquals("Bruno", groups.addedMembers.single().name)
        assertEquals("bruno@example.com", groups.addedMembers.single().email)
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun aPickedPayeeIsSavedWithItsName() = runTest {
        accounts.accounts.value = listOf(account(id = "wallet", name = "Wallet"))
        payees.payees.value = listOf(payee("p2", "Zara"), payee("p1", "Bodega", favorite = true))
        val viewModel = editor(account = "wallet")
        advanceUntilIdle()
        // Favorites first, then by name.
        assertEquals(listOf("p1", "p2"), viewModel.uiState.value.payees.map { it.id })

        viewModel.onFormChange(
            viewModel.uiState.value.form.copy(
                description = "Groceries",
                amount = "20",
                payeeId = "p1"
            )
        )
        viewModel.save()
        advanceUntilIdle()

        assertEquals("p1", repository.created.single().payeeId)
        assertEquals("Bodega", repository.created.single().payeeName)
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun withoutPayeesThereIsNoPayeeField() = runTest {
        accounts.accounts.value = listOf(account(id = "wallet", name = "Wallet"))
        val viewModel = editor()
        advanceUntilIdle()
        assertTrue(viewModel.uiState.value.payees.isEmpty())
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun anotherCurrencySendsItsTypedConversion() = runTest {
        accounts.accounts.value = listOf(account(id = "wallet", name = "Wallet"))
        auth.currencies = listOf(
            SupportedCurrency("USD", "$", "US Dollar", ""),
            SupportedCurrency("EUR", "€", "Euro", "")
        )
        val viewModel = editor(account = "wallet")
        advanceUntilIdle()
        assertEquals("USD", viewModel.uiState.value.currency)
        assertFalse(viewModel.uiState.value.showsConversion)

        val form = viewModel.uiState.value.form.copy(description = "Hotel").withAmount("100")
            .withCurrency("EUR", "USD").withFxRate("1.1")
        assertEquals("110.00", form.convertedAmount)
        viewModel.onFormChange(form)
        assertTrue(viewModel.uiState.value.showsConversion)
        viewModel.save()
        advanceUntilIdle()

        val draft = repository.created.single()
        assertEquals("EUR", draft.currency)
        assertEquals(BigDecimal("110.00"), draft.amountPrimary)
        assertEquals(BigDecimal("1.1"), draft.fxRate)
    }

    @Test
    fun theRateFollowsTheConvertedAmountAndBack() {
        val form = com.usesecuro.feature.transactions.ui.editor.TransactionForm(
            date = LocalDate(
                2026,
                9,
                12
            ), amount = "200"
        )
        assertEquals("0.5", form.withConvertedAmount("100").fxRate)
        assertEquals("", form.withFxRate("2").withCurrency("USD", "USD").convertedAmount)
        // Rates keep their decimals, and a comma is a decimal point.
        assertEquals("3.66", form.withFxRate("0,0183").convertedAmount)
        assertEquals("246.80", form.withFxRate("1.234").convertedAmount)
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun newExpenseValidatesThenSaves() = runTest {
        accounts.accounts.value = listOf(account(id = "wallet", name = "Wallet"))
        categories.categories.value = listOf(category("food"))
        val viewModel = editor()
        advanceUntilIdle()
        val initial = viewModel.uiState.value.form
        // Like Securo 0.16.5: no account until the user picks one.
        assertEquals(null, initial.accountId)

        viewModel.save()
        assertEquals(
            setOf(
                TransactionFormError.INVALID_AMOUNT,
                TransactionFormError.DESCRIPTION_REQUIRED,
                TransactionFormError.ACCOUNT_REQUIRED
            ),
            viewModel.uiState.value.errors,
        )

        // Save waits for the account.
        viewModel.onFormChange(
            initial.copy(
                amount = "12,50",
                description = "Lunch",
                categoryId = "food"
            )
        )
        assertFalse(viewModel.uiState.value.hasRequiredFields)
        viewModel.save()
        advanceUntilIdle()
        assertEquals(setOf(TransactionFormError.ACCOUNT_REQUIRED), viewModel.uiState.value.errors)
        assertTrue(repository.created.isEmpty())

        viewModel.onFormChange(viewModel.uiState.value.form.copy(accountId = "wallet"))
        assertTrue(viewModel.uiState.value.hasRequiredFields)
        viewModel.save()
        advanceUntilIdle()

        val draft = repository.created.single()
        assertEquals(BigDecimal("12.50"), draft.amount)
        assertEquals(TransactionType.DEBIT, draft.type)
        assertEquals(LocalDate(2026, 9, 12), draft.date)
        assertEquals("food", draft.categoryId)
        assertEquals("wallet", draft.accountId)
        assertTrue(viewModel.uiState.value.isDone)
        // Saving (unlike deleting) shows Save's check before the form closes.
        assertTrue(viewModel.uiState.value.isSaved)
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun aFormOpenedFromAnAccountKeepsIt() = runTest {
        accounts.accounts.value = listOf(account(id = "wallet"), account(id = "bank"))
        val viewModel = editor(account = "bank")
        advanceUntilIdle()
        assertEquals("bank", viewModel.uiState.value.form.accountId)

        // An account that isn't offered (closed or gone) leaves the choice to the user.
        val gone = editor(account = "closed")
        advanceUntilIdle()
        assertEquals(null, gone.uiState.value.form.accountId)
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun aPickedSuggestionFillsTheAccount() = runTest {
        accounts.accounts.value = listOf(account(id = "wallet"), account(id = "bank"))
        repository.transactions.value =
            listOf(transaction("g", description = "Groceries", accountId = "bank"))
        val viewModel = editor()
        advanceUntilIdle()
        assertEquals(null, viewModel.uiState.value.form.accountId)
        viewModel.onFormChange(viewModel.uiState.value.form.copy(description = "gro"))
        advanceUntilIdle()

        viewModel.pickSuggestion(viewModel.uiState.value.suggestions.single())

        assertEquals("bank", viewModel.uiState.value.form.accountId)
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun aDescriptionTypedInFullFillsAccountAndCategoryAndKeepsTheAmount() = runTest {
        accounts.accounts.value = listOf(account(id = "wallet"), account(id = "bank"))
        categories.categories.value = listOf(category("food"))
        repository.transactions.value =
            listOf(transaction("g", description = "Mercado", accountId = "bank", categoryId = "food"))
        val viewModel = editor()
        advanceUntilIdle()
        viewModel.onFormChange(viewModel.uiState.value.form.copy(amount = "30", description = "mercado"))
        advanceUntilIdle()

        val form = viewModel.uiState.value.form
        assertEquals("bank", form.accountId)
        assertEquals("food", form.categoryId)
        assertEquals("30", form.amount)
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun aLongerDescriptionReplacesWhatTheShorterOneFilledInButNotWhatWasChosenByHand() = runTest {
        accounts.accounts.value = listOf(account(id = "wallet"), account(id = "bank"))
        categories.categories.value = listOf(category("car"), category("food"))
        repository.transactions.value = listOf(
            transaction("u", description = "Uber", accountId = "bank", categoryId = "car"),
            transaction("e", description = "Uber Eats", accountId = "wallet", categoryId = "food"),
        )
        val viewModel = editor()
        advanceUntilIdle()
        viewModel.onFormChange(viewModel.uiState.value.form.copy(description = "Uber"))
        advanceUntilIdle()
        assertEquals("car", viewModel.uiState.value.form.categoryId)

        viewModel.onFormChange(viewModel.uiState.value.form.copy(description = "Uber Eats"))
        advanceUntilIdle()
        assertEquals("food", viewModel.uiState.value.form.categoryId)
        assertEquals("wallet", viewModel.uiState.value.form.accountId)

        // No past match any more: the form goes back to empty, as before typing.
        viewModel.onFormChange(viewModel.uiState.value.form.copy(description = "Uber Eats tip"))
        advanceUntilIdle()
        assertEquals(null, viewModel.uiState.value.form.categoryId)

        // A category picked by hand is never touched by typing.
        viewModel.onFormChange(viewModel.uiState.value.form.copy(categoryId = "food", description = "Uber"))
        advanceUntilIdle()
        assertEquals("food", viewModel.uiState.value.form.categoryId)
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun aDuplicateCopiesTheAmountAndWhatASuggestionCopies() = runTest {
        accounts.accounts.value = listOf(account(id = "wallet"), account(id = "bank"))
        categories.categories.value = listOf(category("food"))
        payees.payees.value = listOf(payee("p1", "Bodega"))
        groups.groups.value = listOf(group("casa", "Casa"))
        repository.transactions.value = listOf(
            transaction(
                "t1",
                description = "Dinner",
                amount = "100",
                type = TransactionType.CREDIT,
                accountId = "bank",
                status = TransactionStatus.PENDING,
                notes = "Friday"
            )
                .copy(
                    payeeId = "p1",
                    fee = FeeSpec(FeeMode.PERCENT, BigDecimal(5)),
                    recurringId = "rule",
                    split = TransactionSplit(
                        SplitMethod.EXACT,
                        listOf(
                            SplitShare("me", BigDecimal("40")),
                            SplitShare("ana", BigDecimal("60"))
                        )
                    ),
                ),
        )
        val original = editor("t1")
        advanceUntilIdle()
        assertTrue(original.uiState.value.canDuplicate)

        val viewModel = editor(duplicateOf = "t1")
        advanceUntilIdle()
        val state = viewModel.uiState.value
        val form = state.form
        assertTrue(state.isNew)
        assertFalse(state.canDuplicate)
        assertEquals(null, state.transaction)
        assertEquals(null, state.linkedRule)
        assertEquals(TransactionKind.INCOME, form.kind)
        assertEquals("100.00", form.amount)
        assertEquals("Dinner", form.description)
        assertEquals("bank", form.accountId)
        assertEquals("food", form.categoryId)
        assertEquals("p1", form.payeeId)
        assertEquals("Friday", form.notes)
        assertEquals("BRL", form.currency)
        assertTrue(form.isPending)
        assertEquals(java.time.LocalDate.now().toKotlinLocalDate(), form.date)
        assertFalse(form.addFee)
        assertFalse(form.payInInstallments)
        assertFalse(form.makeRecurring)
        assertEquals("casa", form.splitGroupId)
        assertEquals(SplitMethod.EXACT, form.splitMethod)
        assertEquals(mapOf("me" to "40", "ana" to "60"), form.splitAmounts)

        viewModel.save()
        advanceUntilIdle()
        val draft = repository.created.single()
        assertEquals(BigDecimal("100.00"), draft.amount)
        assertEquals(null, draft.fee)
        assertTrue(repository.updates.isEmpty())
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun aDuplicatedTransferStillSendsFromTheSameAccount() = runTest {
        accounts.accounts.value = listOf(account(id = "wallet"), account(id = "bank"))
        val usd = Money(BigDecimal("10.00"), CurrencyCode("USD"))
        repository.transactions.value = listOf(
            transferIn,
            transferIn.copy(id = "in-usd", description = "Savings", amount = usd)
        )
        // Opened from the side the money reached: the copy still sends from the wallet.
        val viewModel = editor(duplicateOf = "in-usd")
        advanceUntilIdle()
        val form = viewModel.uiState.value.form
        assertEquals(TransactionKind.TRANSFER, form.kind)
        assertEquals("wallet" to "bank", form.accountId to form.toAccountId)
        assertEquals("10.00", form.amount)
        // That side's amount is in another currency than the wallet's (USD): it isn't copied.
        val converted = editor(duplicateOf = "in")
        advanceUntilIdle()
        assertEquals("", converted.uiState.value.form.amount)

        viewModel.save()
        advanceUntilIdle()
        val transfer = repository.transfers.single()
        assertEquals("wallet" to "bank", transfer.fromAccountId to transfer.toAccountId)
        assertEquals(BigDecimal("10.00"), transfer.amount)
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun feesSeriesAndSharedRowsAreNotDuplicated() = runTest {
        accounts.accounts.value = listOf(account(id = "acc"))
        repository.transactions.value = listOf(
            transaction("fee").copy(feeOfId = "main"),
            transaction("main"),
            transaction("series", installment = InstallmentInfo(2, 10, "s")),
            transaction("shared").copy(isShared = true),
        )
        listOf("fee", "series", "shared").forEach { id ->
            val viewModel = editor(id)
            advanceUntilIdle()
            assertFalse(id, viewModel.uiState.value.canDuplicate)
        }
        // A view-only workspace (the screen marks it) can't either.
        val viewer = editor("main")
        advanceUntilIdle()
        assertTrue(viewer.uiState.value.canDuplicate)
        assertFalse(viewer.uiState.value.copy(workspaceReadOnly = true).canDuplicate)
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun transferNeedsAnotherAccount() = runTest {
        accounts.accounts.value = listOf(account(id = "wallet"), account(id = "bank"))
        val viewModel = editor()
        advanceUntilIdle()
        // Both sides start empty.
        assertEquals(
            null to null,
            viewModel.uiState.value.form.let { it.accountId to it.toAccountId })
        val form = viewModel.uiState.value.form.copy(
            kind = TransactionKind.TRANSFER,
            amount = "100",
            description = "Savings",
            accountId = "wallet",
            toAccountId = "wallet"
        )

        viewModel.onFormChange(form)
        viewModel.save()
        assertEquals(setOf(TransactionFormError.TO_ACCOUNT_INVALID), viewModel.uiState.value.errors)

        viewModel.onFormChange(form.copy(toAccountId = "bank"))
        viewModel.save()
        advanceUntilIdle()

        val transfer = repository.transfers.single()
        assertEquals("wallet" to "bank", transfer.fromAccountId to transfer.toAccountId)
        assertTrue(repository.created.isEmpty())
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun installmentsAreCheckedAndSent() = runTest {
        accounts.accounts.value = listOf(account(id = "wallet"))
        val viewModel = editor(account = "wallet")
        advanceUntilIdle()
        val form = viewModel.uiState.value.form.copy(
            amount = "100",
            description = "TV",
            payInInstallments = true,
            installments = "1"
        )

        viewModel.onFormChange(form)
        viewModel.save()
        assertEquals(
            setOf(TransactionFormError.INVALID_INSTALLMENTS),
            viewModel.uiState.value.errors
        )

        viewModel.onFormChange(form.copy(installments = "10"))
        viewModel.save()
        advanceUntilIdle()
        assertEquals(10, repository.created.single().installments)
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun bankSyncedTransactionKeepsTheBanksAmount() = runTest {
        accounts.accounts.value = listOf(account(id = "acc"))
        repository.transactions.value =
            listOf(transaction("s", amount = "30", source = TransactionSource.SYNC))
        val viewModel = editor("s")
        advanceUntilIdle()
        assertTrue(viewModel.uiState.value.isRestricted)

        viewModel.onFormChange(
            viewModel.uiState.value.form.copy(
                amount = "",
                description = "",
                categoryId = "fun",
                notes = "work"
            )
        )
        viewModel.save()
        advanceUntilIdle()

        val (id, draft, _) = repository.updates.single()
        assertEquals("s", id)
        assertEquals(BigDecimal("30.00"), draft.amount)
        assertEquals("fun", draft.categoryId)
        assertEquals("work", draft.notes)
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun bankSyncedDescriptionIsLockedOnServersThatDontKeepTheBankText() = runTest {
        accounts.accounts.value = listOf(account(id = "acc"))
        repository.transactions.value = listOf(transaction("s", source = TransactionSource.SYNC))
        val viewModel = editor("s")
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertFalse(state.canRename)
        assertFalse(state.canEditDescription)
        assertNull(state.originalToRestore)
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun bankSyncedTransactionIsRenamedAndOffersTheBankText() = runTest {
        accounts.accounts.value = listOf(account(id = "acc"))
        repository.transactions.value = listOf(
            transaction(
                "s",
                description = "Coffee with Ana",
                amount = "30",
                source = TransactionSource.SYNC
            )
                .copy(originalDescription = "POS 4411 CAFE", renameSupported = true),
        )
        val viewModel = editor("s")
        advanceUntilIdle()
        val opened = viewModel.uiState.value
        assertTrue(opened.canRename)
        assertTrue(opened.canEditDescription)
        assertTrue(opened.isRestricted)
        assertEquals("POS 4411 CAFE", opened.originalToRestore)

        // Restoring fills the bank's text back in, and the offer goes away.
        viewModel.onFormChange(opened.form.copy(description = "POS 4411 CAFE"))
        assertNull(viewModel.uiState.value.originalToRestore)

        viewModel.onFormChange(viewModel.uiState.value.form.copy(description = " "))
        viewModel.save()
        advanceUntilIdle()
        assertEquals(
            setOf(TransactionFormError.DESCRIPTION_REQUIRED),
            viewModel.uiState.value.errors
        )

        viewModel.onFormChange(
            viewModel.uiState.value.form.copy(
                description = "Breakfast",
                amount = "1"
            )
        )
        viewModel.save()
        advanceUntilIdle()
        val (_, draft, _) = repository.updates.single()
        assertEquals("Breakfast", draft.description)
        assertEquals(BigDecimal("30.00"), draft.amount)
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun aRowNotRenamedYetOffersItsOwnTextBack() = runTest {
        accounts.accounts.value = listOf(account(id = "acc"))
        repository.transactions.value = listOf(
            transaction(
                "s",
                description = "UBER TRIP",
                source = TransactionSource.SYNC
            ).copy(renameSupported = true)
        )
        val viewModel = editor("s")
        advanceUntilIdle()
        assertNull(viewModel.uiState.value.originalToRestore)

        viewModel.onFormChange(viewModel.uiState.value.form.copy(description = "Ride home"))
        assertEquals("UBER TRIP", viewModel.uiState.value.originalToRestore)
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun sharedBankSyncedRowsCantBeRenamed() = runTest {
        repository.transactions.value = listOf(
            transaction("sh", source = TransactionSource.SYNC).copy(
                isShared = true,
                renameSupported = true
            )
        )
        val viewModel = editor("sh")
        advanceUntilIdle()
        assertFalse(viewModel.uiState.value.canRename)
        assertFalse(viewModel.uiState.value.canEditDescription)
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun seriesEditAndDeleteCarryTheScope() = runTest {
        accounts.accounts.value = listOf(account(id = "acc"))
        repository.transactions.value =
            listOf(transaction("i", installment = InstallmentInfo(2, 10, "series")))
        val viewModel = editor("i")
        advanceUntilIdle()
        assertTrue(viewModel.uiState.value.isSeries)

        viewModel.save(SeriesScope.FUTURE)
        advanceUntilIdle()
        assertEquals(SeriesScope.FUTURE, repository.updates.single().third)

        val deleting = editor("i")
        advanceUntilIdle()
        deleting.delete(SeriesScope.ALL)
        advanceUntilIdle()
        assertEquals(listOf("i" to SeriesScope.ALL), repository.deleted)
        assertTrue(deleting.uiState.value.isDone)
        assertFalse(deleting.uiState.value.isSaved)
        // A series' dialog was the confirmation: nothing waits for Undo.
        assertTrue(repository.held.value.isEmpty())
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun deletingOneTransactionHoldsItForUndoInsteadOfDeleting() = runTest {
        repository.transactions.value = listOf(transaction("t"))
        val pending = PendingTransactionDelete(repository)
        val viewModel = editor("t", pendingDelete = pending)
        advanceUntilIdle()

        viewModel.delete()
        advanceUntilIdle()
        assertTrue(viewModel.uiState.value.isDone)
        assertEquals(setOf("t"), repository.held.value)
        assertTrue(repository.deleted.isEmpty())
        assertEquals(PendingDelete("t", isTransfer = false), pending.pending.value)
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun undoShowsTheTransactionAgainAndTheSnackbarGoingDeletesIt() = runTest {
        val pending = PendingTransactionDelete(repository)

        pending.hold("a", isTransfer = false)
        val a = pending.pending.value!!
        pending.undo(a)
        assertTrue(repository.held.value.isEmpty())
        assertTrue(repository.deleted.isEmpty())
        // A late timeout of the undone snackbar deletes nothing.
        pending.commit(a)
        assertTrue(repository.deleted.isEmpty())

        pending.hold("b", isTransfer = true)
        // A second delete before the first snackbar went: the first is deleted for real.
        pending.hold("c", isTransfer = false)
        assertEquals(listOf("b" to SeriesScope.THIS), repository.deleted)
        assertEquals(setOf("c"), repository.held.value)

        pending.commit(pending.pending.value!!)
        assertEquals(listOf("b", "c"), repository.deleted.map { it.first })
        assertNull(pending.pending.value)
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun sharedTransactionIsReadOnly() = runTest {
        repository.transactions.value = listOf(transaction("sh").copy(isShared = true))
        val viewModel = editor("sh")
        advanceUntilIdle()

        viewModel.save()
        advanceUntilIdle()

        assertTrue(viewModel.uiState.value.isReadOnly)
        assertTrue(repository.updates.isEmpty())
        assertFalse(viewModel.uiState.value.isDone)
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun makeRecurringAddsARuleStartingAfterThisTransaction() = runTest {
        accounts.accounts.value = listOf(account(id = "wallet"))
        val viewModel = editor(account = "wallet")
        advanceUntilIdle()

        viewModel.onFormChange(
            viewModel.uiState.value.form.copy(
                amount = "39,90",
                description = "Streaming",
                currency = "EUR",
                makeRecurring = true,
                recurringFrequency = com.usesecuro.feature.recurring.repositoryapi.RecurringFrequency.MONTHLY,
            ),
        )
        viewModel.save()
        advanceUntilIdle()

        assertEquals(1, repository.created.size)
        val rule = recurring.created.single()
        assertEquals("Streaming", rule.description)
        assertEquals(BigDecimal("39.90"), rule.amount)
        // The transaction's currency, not the (dollar) account's.
        assertEquals(CurrencyCode("EUR"), rule.currency)
        assertEquals(LocalDate(2026, 9, 12), rule.startDate)
        assertTrue(rule.skipFirst)
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun linkedRuleIsShownOnTheTransaction() = runTest {
        recurring.rules.value = listOf(FakeRecurringRepository.rule("r1"))
        repository.transactions.value = listOf(transaction("t").copy(recurringId = "r1"))

        val viewModel = editor("t")
        advanceUntilIdle()

        assertEquals("r1", viewModel.uiState.value.linkedRule?.id)
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun unlinkingTheRuleHidesTheNoticeAtOnce() = runTest {
        recurring.rules.value = listOf(FakeRecurringRepository.rule("r1"))
        repository.transactions.value =
            listOf(transaction("t", source = TransactionSource.SYNC).copy(recurringId = "r1"))
        val viewModel = editor("t")
        advanceUntilIdle()
        // Bank-synced rows can be unlinked too, as on the web.
        assertTrue(viewModel.uiState.value.canUnlinkRecurring)

        viewModel.unlinkRecurring()

        assertNull(viewModel.uiState.value.linkedRule)
        assertNull(viewModel.uiState.value.transaction?.recurringId)
        assertFalse(viewModel.uiState.value.canUnlinkRecurring)
        advanceUntilIdle()
        assertEquals(listOf("t"), repository.unlinked)
        // Once unlinked, nothing is left to unlink.
        viewModel.unlinkRecurring()
        advanceUntilIdle()
        assertEquals(listOf("t"), repository.unlinked)
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun sharedRowsAndViewersCantUnlink() = runTest {
        recurring.rules.value = listOf(FakeRecurringRepository.rule("r1"))
        repository.transactions.value =
            listOf(transaction("t").copy(recurringId = "r1", isShared = true))
        val viewModel = editor("t")
        advanceUntilIdle()

        assertFalse(viewModel.uiState.value.canUnlinkRecurring)
        viewModel.unlinkRecurring()
        advanceUntilIdle()
        assertTrue(repository.unlinked.isEmpty())
        assertEquals("r1", viewModel.uiState.value.linkedRule?.id)

        repository.transactions.value = listOf(transaction("v").copy(recurringId = "r1"))
        val viewer = editor("v")
        advanceUntilIdle()
        assertTrue(viewer.uiState.value.canUnlinkRecurring)
        assertFalse(viewer.uiState.value.copy(workspaceReadOnly = true).canUnlinkRecurring)
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun drillDownOpensTheMonthWithTheCategoryFilter() = runTest {
        accounts.primaryCurrency.value = brl
        repository.transactions.value = listOf(
            transaction("food", categoryId = "food", date = LocalDate(2026, 6, 3)),
            transaction("rent", categoryId = "rent", date = LocalDate(2026, 6, 5)),
        )
        val viewModel = TransactionsViewModel(
            repository,
            accounts,
            categories,
            FakeGroupsRepository(),
            FakeDocumentFiles(),
            UnconfinedTestDispatcher(),
            settings = FakeSettingsRepository(),
        ) { september }
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.uiState.collect {} }

        viewModel.applyInitial(LocalDate(2026, 6, 1), TransactionFilters(categoryId = "food"))
        // A second call (e.g. after rotation) changes nothing.
        viewModel.applyInitial(LocalDate(2026, 1, 1), TransactionFilters())
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertEquals(LocalDate(2026, 6, 1), state.month)
        assertEquals(
            listOf("food"),
            state.presentation!!.days.flatMap { day -> day.transactions.map { it.id } })
        assertEquals(LocalDate(2026, 6, 1), repository.refreshedMonths.last())
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun reviewingOfflineSaysWhyTheRowSprangBack() = runTest {
        accounts.primaryCurrency.value = brl
        val fresh = transaction("new", date = LocalDate(2026, 9, 3)).copy(isRead = false)
        repository.transactions.value = listOf(fresh)
        repository.markReviewedFailure = TransactionsError.OFFLINE
        val viewModel = TransactionsViewModel(
            repository,
            accounts,
            categories,
            FakeGroupsRepository(),
            FakeDocumentFiles(),
            UnconfinedTestDispatcher(),
            settings = FakeSettingsRepository(),
        ) { september }
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.uiState.collect {} }
        advanceUntilIdle()

        viewModel.markReviewed(fresh)
        advanceUntilIdle()

        assertEquals(TransactionsError.OFFLINE, viewModel.uiState.value.error)
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun swipingARowHoldsItForUndoAndReviewsOnlyNewRows() = runTest {
        val pending = PendingTransactionDelete(repository)
        val viewModel = TransactionsViewModel(
            repository,
            accounts,
            categories,
            FakeGroupsRepository(),
            FakeDocumentFiles(),
            UnconfinedTestDispatcher(testScheduler),
            pending,
            FakeSettingsRepository(),
        ) { september }
        val fresh = transaction("new", isRead = false)
        val seen = transaction("seen")
        val series = transaction("series", installment = InstallmentInfo(number = 1, total = 3, seriesId = "s"))

        viewModel.markReviewed(fresh)
        viewModel.markReviewed(seen)
        viewModel.swipeDelete(series)
        advanceUntilIdle()
        // Only the unreviewed row is sent; a series keeps its dialog, so a swipe can't delete it.
        assertEquals(listOf("new"), repository.reviewed)
        assertTrue(repository.held.value.isEmpty())

        viewModel.swipeDelete(seen)
        // The same swipe reported twice must not commit the first hold behind its own Undo.
        viewModel.swipeDelete(seen)
        advanceUntilIdle()
        assertEquals(setOf("seen"), repository.held.value)
        assertTrue(repository.deleted.isEmpty())
        assertEquals(PendingDelete("seen", isTransfer = false), pending.pending.value)
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun theSwipeHintIsOwedUntilItRunsOrARowIsSwiped() = runTest {
        val settings = FakeSettingsRepository()
        val viewModel = TransactionsViewModel(
            repository,
            accounts,
            categories,
            FakeGroupsRepository(),
            FakeDocumentFiles(),
            UnconfinedTestDispatcher(testScheduler),
            settings = settings,
        ) { september }
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.swipeHintOwed.collect {} }
        advanceUntilIdle()
        assertTrue(viewModel.swipeHintOwed.value)

        viewModel.swipeHintShown()
        advanceUntilIdle()
        assertFalse(viewModel.swipeHintOwed.value)
        assertTrue(settings.preferences.value.swipeHintShown)

        // A swipe made before the hint ever ran counts as knowing the gesture.
        settings.preferences.value = settings.preferences.value.copy(swipeHintShown = false)
        advanceUntilIdle()
        viewModel.swipeDelete(transaction("by-hand"))
        advanceUntilIdle()
        assertFalse(viewModel.swipeHintOwed.value)
    }

    @Test
    fun theHintGoesOnTheFirstRowASwipeCanDelete() {
        val shared = transaction("shared").copy(isShared = true)
        val series = transaction("series", installment = InstallmentInfo(number = 1, total = 3, seriesId = "s"))
        val plain = transaction("plain")
        val days = listOf(listOf(shared, series), listOf(plain))

        assertEquals("plain", swipeHintRowId(days, owed = true))
        assertNull(swipeHintRowId(days, owed = false))
        assertNull(swipeHintRowId(listOf(listOf(shared)), owed = true))
    }
}
