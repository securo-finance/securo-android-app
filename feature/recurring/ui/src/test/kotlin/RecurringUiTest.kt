@file:OptIn(ExperimentalCoroutinesApi::class)

package com.usesecuro.feature.recurring.ui

import com.usesecuro.core.common.time.MonthClock
import com.usesecuro.core.model.CurrencyCode
import com.usesecuro.core.model.Money
import com.usesecuro.core.model.SyncState
import com.usesecuro.core.testing.util.MainDispatcherRule
import com.usesecuro.feature.accounts.testing.FakeAccountsRepository
import com.usesecuro.feature.accounts.testing.FakeAccountsRepository.Companion.account
import com.usesecuro.feature.auth.testing.FakeAuthRepository
import com.usesecuro.feature.categories.testing.FakeCategoriesRepository
import com.usesecuro.feature.recurring.repositoryapi.PriceChange
import com.usesecuro.feature.recurring.repositoryapi.RecentPriceChange
import com.usesecuro.feature.recurring.repositoryapi.RecurringError
import com.usesecuro.feature.recurring.repositoryapi.RecurringFrequency
import com.usesecuro.feature.recurring.repositoryapi.RecurringMonthSummary
import com.usesecuro.feature.recurring.repositoryapi.RecurringResult
import com.usesecuro.feature.recurring.repositoryapi.RecurringType
import com.usesecuro.feature.recurring.testing.FakeRecurringRepository
import com.usesecuro.feature.recurring.testing.FakeRecurringRepository.Companion.rule
import com.usesecuro.feature.recurring.ui.editor.RecurringEditorUiState
import com.usesecuro.feature.recurring.ui.editor.RecurringEditorViewModel
import com.usesecuro.feature.recurring.ui.editor.RecurringForm
import com.usesecuro.feature.recurring.ui.editor.RecurringFormError
import java.math.BigDecimal
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class RecurringUiTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val repository = FakeRecurringRepository()
    private val accounts = FakeAccountsRepository()
    private val categories = FakeCategoriesRepository()
    private val brl = CurrencyCode("BRL")
    private val usd = CurrencyCode("USD")

    // --- Presentation ---

    @Test
    fun saveNeedsTheRequiredFieldsFilled() {
        val start = LocalDate(2026, 9, 1)
        fun ready(form: RecurringForm) =
            RecurringEditorUiState(isLoading = false, form = form).hasRequiredFields

        assertEquals(false, ready(RecurringForm(startDate = start)))
        assertEquals(
            false,
            ready(RecurringForm(startDate = start, amount = "50", description = "Gym"))
        )
        assertEquals(
            false,
            ready(RecurringForm(startDate = start, amount = "50", accountId = "a1"))
        )
        assertEquals(
            true,
            ready(
                RecurringForm(
                    startDate = start,
                    amount = "50",
                    description = "Gym",
                    accountId = "a1"
                )
            )
        )
        // Nothing can be saved before the form has loaded.
        assertEquals(
            false,
            RecurringEditorUiState(
                form = RecurringForm(
                    startDate = start,
                    amount = "50",
                    description = "Gym",
                    accountId = "a1"
                )
            ).hasRequiredFields
        )
    }

    @Test
    fun monthlyTotalsAverageEachFrequency() {
        val p = listOf(
            rule("rent", amount = "1000"),
            rule("gym", amount = "12", frequency = RecurringFrequency.WEEKLY),
            rule("insurance", amount = "1200", frequency = RecurringFrequency.YEARLY),
            rule("salary", amount = "5000", type = RecurringType.INCOME),
            rule("paused", amount = "999", isActive = false),
            rule("usd", amount = "10", currency = "USD", primary = "55"),
            rule("usd-no-rate", amount = "10", currency = "USD"),
        ).toPresentation(brl)

        // 1000 + 12×52/12 + 1200/12 + 55 = 1000 + 52 + 100 + 55.
        assertEquals(BigDecimal("1207.00"), p.monthlyExpenses.amount)
        assertEquals(BigDecimal("5000.00"), p.monthlyIncome.amount)
        assertEquals(listOf("paused"), p.inactive.map { it.id })
        assertEquals(TotalsBasis.AVERAGE, p.totalsBasis)
        // The USD rule without a rate is left out, and said so.
        assertEquals(1, p.unconvertedCount)
    }

    @Test
    fun cardShowsSecurosMonthSummaryOverTheEstimate() {
        // Rules in another currency without a converted amount: the estimate would be zero.
        val rules = listOf(
            rule("salary", amount = "8000", type = RecurringType.INCOME, currency = "BRL"),
            rule("rent", amount = "2500", currency = "BRL"),
        )
        val p = rules.toPresentation(usd, monthSummary())

        assertEquals(TotalsBasis.THIS_MONTH, p.totalsBasis)
        assertEquals(BigDecimal("1470.72"), p.monthlyIncome.amount)
        assertEquals(BigDecimal("531.65"), p.monthlyExpenses.amount)
        assertEquals(1, p.unconvertedCount)
    }

    @Test
    fun cardFallsBackToTheEstimateWhileLocalChangesAreNotSynced() {
        val rules = listOf(
            rule("rent", amount = "2500", currency = "USD")
                .copy(syncState = SyncState.PENDING_UPDATE),
        )
        val p = rules.toPresentation(usd, monthSummary())

        // The server's summary doesn't have the edit yet.
        assertEquals(TotalsBasis.AVERAGE, p.totalsBasis)
        assertEquals(BigDecimal("2500.00"), p.monthlyExpenses.amount)
    }

    @Test
    fun cardFallsBackToTheEstimateWhenTheSummaryIsInAnotherCurrency() {
        // The primary currency changed to BRL; the cached summary is still in USD until the next refresh.
        val rules = listOf(rule("rent", amount = "2500", currency = "BRL"))
        val p = rules.toPresentation(CurrencyCode("BRL"), monthSummary())

        assertEquals(TotalsBasis.AVERAGE, p.totalsBasis)
        assertEquals(CurrencyCode("BRL"), p.monthlyExpenses.currency)
        assertEquals(BigDecimal("2500.00"), p.monthlyExpenses.amount)
    }

    @Test
    fun listShowsTheCachedSummaryOfThisMonth() = runTest {
        repository.rules.value = listOf(rule("rent", amount = "2500", currency = "BRL"))
        accounts.primaryCurrency.value = usd
        repository.monthSummaries.value = mapOf(
            LocalDate(2026, 9, 1) to monthSummary(LocalDate(2026, 9, 1), income = "1.00"),
            LocalDate(2026, 10, 1) to monthSummary(),
        )
        val viewModel = RecurringViewModel(repository, accounts, october)
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.uiState.collect {} }
        advanceUntilIdle()

        val p = viewModel.uiState.value.presentation!!
        assertEquals(TotalsBasis.THIS_MONTH, p.totalsBasis)
        assertEquals(BigDecimal("1470.72"), p.monthlyIncome.amount)
    }

    private fun monthSummary(
        month: LocalDate = LocalDate(2026, 10, 1),
        income: String = "1470.72",
    ) = RecurringMonthSummary(
        month = month,
        income = Money(BigDecimal(income), usd),
        expenses = Money(BigDecimal("531.65"), usd),
        net = Money(BigDecimal(income) - BigDecimal("531.65"), usd),
        transferCount = 0,
        unconvertedCount = 1,
    )

    @Test
    fun activeRulesAreSoonestFirst() {
        val p = listOf(
            rule("late", next = LocalDate(2026, 12, 1)),
            rule("soon", next = LocalDate(2026, 9, 30)),
            rule("unknown", next = null),
        ).toPresentation(brl)

        assertEquals(listOf("soon", "late", "unknown"), p.active.map { it.id })
    }

    // --- List ---

    @Test
    fun recentPriceChangesNameTheirChargeAndSkipUnknownOnes() = runTest {
        repository.rules.value = listOf(rule("gym", next = LocalDate(2026, 10, 12)))
        repository.recentPriceChangesResult = RecurringResult.Success(
            listOf(recentChange("gym", "99.90", "119.90", "0.2002"), recentChange("deleted", "10.00", "12.00", "0.2")),
        )
        val viewModel = RecurringViewModel(repository, accounts, october)
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.uiState.collect {} }
        advanceUntilIdle()

        val item = viewModel.uiState.value.presentation!!.priceChanges.single()
        assertEquals("gym", item.rule.id)
        assertEquals(BigDecimal("119.90"), item.change.current.amount)
    }

    @Test
    fun aFailedPriceChangesDownloadKeepsTheLastOnes() = runTest {
        repository.rules.value = listOf(rule("gym", next = LocalDate(2026, 10, 12)))
        repository.recentPriceChangesResult = RecurringResult.Success(listOf(recentChange("gym", "99.90", "119.90", "0.2002")))
        val viewModel = RecurringViewModel(repository, accounts, october)
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.uiState.collect {} }
        advanceUntilIdle()

        repository.recentPriceChangesResult = RecurringResult.Failure(RecurringError.OFFLINE)
        viewModel.refresh(showProgress = true)
        advanceUntilIdle()

        assertEquals(1, viewModel.uiState.value.presentation!!.priceChanges.size)
    }

    private fun recentChange(id: String, from: String, to: String, fraction: String) = RecentPriceChange(
        recurringId = id,
        change = PriceChange(
            previousDate = LocalDate(2026, 9, 12),
            currentDate = LocalDate(2026, 10, 1),
            previous = Money(BigDecimal(from), brl),
            current = Money(BigDecimal(to), brl),
            fraction = BigDecimal(fraction),
        ),
    )

    @Test
    fun generateNowReportsHowManyWereCreated() = runTest {
        repository.nextGenerateResult = RecurringResult.Success(4)
        val viewModel = RecurringViewModel(repository, accounts, october)
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.uiState.collect {} }
        advanceUntilIdle()
        assertEquals(1, repository.refreshCount)

        viewModel.generateNow()
        advanceUntilIdle()
        assertEquals(4, viewModel.uiState.value.generated)

        viewModel.dismissMessage()
        advanceUntilIdle()
        assertNull(viewModel.uiState.value.generated)
    }

    // --- Calendar ---

    private val october = MonthClock { LocalDate(2026, 10, 1) }

    @Test
    fun calendarFollowsTheMonthAndTheTappedDay() = runTest {
        repository.rules.value = listOf(
            rule("rent", next = LocalDate(2026, 10, 5)),
            rule("gym", next = LocalDate(2026, 10, 12))
        )
        val viewModel = RecurringViewModel(repository, accounts, october)
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.uiState.collect {} }
        advanceUntilIdle()

        viewModel.selectView(RecurringView.CALENDAR)
        assertEquals(RecurringView.CALENDAR, viewModel.uiState.value.view)
        assertEquals(LocalDate(2026, 10, 1), viewModel.uiState.value.month)
        assertEquals(
            listOf("rent", "gym"),
            viewModel.uiState.value.upcoming?.items?.map { it.rule.id })

        // A day narrows the list; tapping it again shows the month.
        viewModel.selectDay(LocalDate(2026, 10, 12))
        assertEquals(listOf("gym"), viewModel.uiState.value.upcoming?.items?.map { it.rule.id })
        viewModel.selectDay(LocalDate(2026, 10, 12))
        assertNull(viewModel.uiState.value.selectedDay)
        assertEquals(2, viewModel.uiState.value.upcoming?.items?.size)

        // Another month lets the day go; months stop a year ahead.
        viewModel.selectDay(LocalDate(2026, 10, 5))
        viewModel.selectMonth(LocalDate(2026, 12, 15))
        assertEquals(LocalDate(2026, 12, 1), viewModel.uiState.value.month)
        assertNull(viewModel.uiState.value.selectedDay)
        assertEquals(
            listOf(LocalDate(2026, 12, 5), LocalDate(2026, 12, 5)),
            viewModel.uiState.value.upcoming?.items?.map { it.date })
        viewModel.selectMonth(LocalDate(2030, 1, 1))
        assertEquals(LocalDate(2027, 10, 1), viewModel.uiState.value.lastMonth)
        assertEquals(LocalDate(2027, 10, 1), viewModel.uiState.value.month)
    }

    @Test
    fun rulesOnClosedAccountsAreLeftOutOfTheCalendar() = runTest {
        accounts.accounts.value =
            listOf(account(id = "open"), account(id = "old").copy(isClosed = true))
        repository.rules.value =
            listOf(rule("rent", accountId = "open"), rule("gym", accountId = "old"))
        val viewModel = RecurringViewModel(repository, accounts, october)
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.uiState.collect {} }
        advanceUntilIdle()

        assertEquals(listOf("rent"), viewModel.uiState.value.upcoming?.items?.map { it.rule.id })
    }

    @Test
    fun theTypeFilterShowsOneKindAndTappingItAgainShowsBoth() = runTest {
        val viewModel = RecurringViewModel(repository, accounts, october)
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.uiState.collect {} }

        viewModel.selectTypeFilter(RecurringType.INCOME)
        assertEquals(RecurringType.INCOME, viewModel.uiState.value.typeFilter)
        viewModel.selectTypeFilter(RecurringType.EXPENSE)
        assertEquals(RecurringType.EXPENSE, viewModel.uiState.value.typeFilter)
        viewModel.selectTypeFilter(RecurringType.EXPENSE)
        assertEquals(null, viewModel.uiState.value.typeFilter)
    }

    // --- Editor ---

    private val auth = FakeAuthRepository()

    private fun editor(id: String? = null) =
        RecurringEditorViewModel(id, repository, accounts, categories, auth)

    @Test
    fun currencyFollowsTheAccountUntilAnotherIsPicked() = runTest {
        val euros = account(id = "eur", name = "Euro account").copy(currency = CurrencyCode("EUR"))
        accounts.accounts.value = listOf(account(id = "usd", name = "Dollar account"), euros)
        val viewModel = editor()
        advanceUntilIdle()
        // Several accounts: none is picked for you, so the main currency shows until one is.
        assertEquals(accounts.primaryCurrency.value?.value, viewModel.uiState.value.currency)
        assertEquals(auth.currencies, viewModel.uiState.value.currencies)

        // Untouched, it moves with the account.
        viewModel.onFormChange(viewModel.uiState.value.form.copy(accountId = "eur"))
        assertEquals("EUR", viewModel.uiState.value.currency)

        // Picked, it stays.
        viewModel.onFormChange(viewModel.uiState.value.form.copy(currency = "BRL"))
        viewModel.onFormChange(
            viewModel.uiState.value.form.copy(
                accountId = "usd",
                amount = "9.99",
                description = "Music"
            )
        )
        assertEquals("BRL", viewModel.uiState.value.currency)
        viewModel.save()
        advanceUntilIdle()

        assertEquals(brl, repository.created.single().currency)
    }

    @Test
    fun untouchedCurrencyIsLeftToTheAccount() = runTest {
        accounts.accounts.value = listOf(account(id = "a"))
        val viewModel = editor()
        advanceUntilIdle()

        viewModel.onFormChange(
            viewModel.uiState.value.form.copy(
                amount = "10",
                description = "Gym"
            )
        )
        viewModel.save()
        advanceUntilIdle()

        assertNull(repository.created.single().currency)
    }

    @Test
    fun editKeepsAForeignCurrencyAndLetsTheAccountsOwnFollowIt() = runTest {
        accounts.accounts.value =
            listOf(account(id = "acc"), account(id = "other").copy(currency = CurrencyCode("EUR")))
        repository.rules.value = listOf(
            rule("foreign", description = "Cloud", currency = "BRL"),
            rule("own", description = "Rent", currency = "USD"),
        )

        val foreign = editor("foreign")
        advanceUntilIdle()
        assertEquals("BRL", foreign.uiState.value.form.currency)
        foreign.save()
        advanceUntilIdle()
        assertEquals(brl, repository.updated.single().second.currency)

        val own = editor("own")
        advanceUntilIdle()
        assertNull(own.uiState.value.form.currency)
        own.onFormChange(own.uiState.value.form.copy(accountId = "other"))
        assertEquals("EUR", own.uiState.value.currency)
    }

    @Test
    fun newRuleValidatesAndDropsDayForWeeklySchedules() = runTest {
        accounts.accounts.value =
            listOf(account(id = "b", name = "Bank"), account(id = "a", name = "Awesome"))
        val viewModel = editor()
        advanceUntilIdle()
        // Several accounts: none is picked for you (saving without one says so).
        assertNull(viewModel.uiState.value.form.accountId)
        viewModel.save()
        assertTrue(RecurringFormError.ACCOUNT_REQUIRED in viewModel.uiState.value.errors)
        val form = viewModel.uiState.value.form.copy(accountId = "a")

        viewModel.onFormChange(form.copy(amount = "10", description = "Gym", dayOfMonth = "40"))
        viewModel.save()
        assertEquals(setOf(RecurringFormError.INVALID_DAY), viewModel.uiState.value.errors)

        viewModel.onFormChange(
            form.copy(
                amount = "10",
                description = "Gym",
                dayOfMonth = "40",
                frequency = RecurringFrequency.WEEKLY
            )
        )
        viewModel.save()
        advanceUntilIdle()

        val draft = repository.created.single()
        assertNull(draft.dayOfMonth)
        assertEquals(RecurringFrequency.WEEKLY, draft.frequency)
        assertTrue(viewModel.uiState.value.isDone)
        assertTrue(viewModel.uiState.value.isSaved)
    }

    @Test
    fun endDateMustFollowTheStart() = runTest {
        accounts.accounts.value = listOf(account(id = "a"))
        val viewModel = editor()
        advanceUntilIdle()
        val form = viewModel.uiState.value.form

        viewModel.onFormChange(
            form.copy(
                amount = "10",
                description = "Gym",
                endDate = LocalDate(2000, 1, 1)
            )
        )
        viewModel.save()

        assertEquals(setOf(RecurringFormError.END_BEFORE_START), viewModel.uiState.value.errors)
    }

    @Test
    fun duplicateStaysOnTheForm() = runTest {
        accounts.accounts.value = listOf(account(id = "a"))
        repository.nextCreateError = RecurringError.DUPLICATE
        val viewModel = editor()
        advanceUntilIdle()

        viewModel.onFormChange(
            viewModel.uiState.value.form.copy(
                amount = "10",
                description = "Gym"
            )
        )
        viewModel.save()
        advanceUntilIdle()

        assertEquals(setOf(RecurringFormError.DUPLICATE), viewModel.uiState.value.errors)
        assertEquals(false, viewModel.uiState.value.isDone)
    }

    @Test
    fun editKeepsFieldsAndCanPause() = runTest {
        accounts.accounts.value = listOf(account(id = "acc"))
        repository.rules.value = listOf(rule("r1", description = "Rent", amount = "1000"))
        val viewModel = editor("r1")
        advanceUntilIdle()
        val form = viewModel.uiState.value.form
        assertEquals("1000.00", form.amount)

        viewModel.onFormChange(form.copy(isActive = false))
        viewModel.save()
        advanceUntilIdle()

        val (id, draft) = repository.updated.single()
        assertEquals("r1", id)
        assertEquals(false, draft.isActive)
        assertEquals("Rent", draft.description)

        val deleting = editor("r1")
        advanceUntilIdle()
        deleting.delete()
        advanceUntilIdle()
        assertEquals(listOf("r1"), repository.deleted)
    }
}
