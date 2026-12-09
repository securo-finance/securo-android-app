package com.usesecuro.feature.budgets.ui

import com.usesecuro.core.model.Money
import com.usesecuro.feature.budgets.repositoryapi.BudgetsError
import com.usesecuro.feature.budgets.repositoryapi.BudgetsResult
import com.usesecuro.feature.budgets.repositoryapi.BudgetSuggestion
import com.usesecuro.feature.budgets.ui.suggestions.BudgetSuggestionsViewModel
import com.usesecuro.core.model.CurrencyCode
import com.usesecuro.core.testing.util.MainDispatcherRule
import com.usesecuro.feature.budgets.repositoryapi.BudgetDraft
import com.usesecuro.feature.budgets.repositoryapi.BudgetEditScope
import com.usesecuro.feature.budgets.repositoryapi.BudgetMonth
import com.usesecuro.feature.budgets.repositoryapi.BudgetStatus
import com.usesecuro.feature.budgets.testing.FakeBudgetsRepository
import com.usesecuro.feature.budgets.testing.FakeBudgetsRepository.Companion.budget
import com.usesecuro.feature.budgets.testing.FakeBudgetsRepository.Companion.line
import com.usesecuro.feature.budgets.ui.editor.BudgetEditorViewModel
import com.usesecuro.feature.budgets.ui.editor.BudgetFormError
import com.usesecuro.feature.categories.testing.FakeCategoriesRepository
import com.usesecuro.feature.categories.testing.FakeCategoriesRepository.Companion.category
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.math.BigDecimal

class BudgetsUiTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val repository = FakeBudgetsRepository()
    private val categories = FakeCategoriesRepository()
    private val september = LocalDate(2026, 9, 1)

    private fun month(vararg lines: com.usesecuro.feature.budgets.repositoryapi.BudgetLine) =
        BudgetMonth(
            september,
            lines.toList(),
            CurrencyCode("BRL"),
            spendingFetchedAtEpochMillis = 0
        )

    // --- Presentation ---

    @Test
    fun overBudgetComesFirstThenNearTheLimit() {
        val presentation = month(
            line(
                "calm",
                budget = budget(id = "1", categoryId = "calm", amount = "100"),
                spent = "10"
            ),
            line(
                "near",
                budget = budget(id = "2", categoryId = "near", amount = "100"),
                spent = "85"
            ),
            line(
                "over",
                budget = budget(id = "3", categoryId = "over", amount = "100"),
                spent = "120"
            ),
            line("loose", budget = null, spent = "40"),
        ).toPresentation()

        assertEquals(listOf("over", "near", "calm"), presentation.budgeted.map { it.categoryId })
        assertEquals(
            listOf(BudgetStatus.OVER, BudgetStatus.WARNING, BudgetStatus.ON_TRACK),
            presentation.budgeted.map { it.status })
        assertEquals(listOf("loose"), presentation.unbudgeted.map { it.categoryId })
        assertEquals(1, presentation.overCount)
        assertEquals(1, presentation.warningCount)
    }

    @Test
    fun totalsOnlyCountBudgetedCategories() {
        val presentation = month(
            line(
                "food",
                budget = budget(id = "1", categoryId = "food", amount = "500"),
                spent = "300",
                settled = "200"
            ),
            line(
                "fun",
                budget = budget(id = "2", categoryId = "fun", amount = "100"),
                spent = "150"
            ),
            line("rent", budget = null, spent = "1500"),
        ).toPresentation()

        assertEquals(BigDecimal("600.00"), presentation.totalBudget.amount)
        assertEquals(BigDecimal("450.00"), presentation.totalSpent.amount)
        assertEquals(BigDecimal("150.00"), presentation.remaining.amount)
        assertEquals(0.75, presentation.usedFraction!!, 1e-9)
    }

    @Test
    fun theSummaryNeedsTwoBudgets() {
        // One budget: the summary would repeat its row, even beside spending without a budget.
        val single = month(
            line("food", budget = budget(id = "1", categoryId = "food", amount = "500"), spent = "300"),
            line("rent", budget = null, spent = "1500"),
        ).toPresentation()
        assertFalse(single.showsSummary)

        val two = month(
            line("food", budget = budget(id = "1", categoryId = "food", amount = "500"), spent = "300"),
            line("fun", budget = budget(id = "2", categoryId = "fun", amount = "100"), spent = "50"),
        ).toPresentation()
        assertTrue(two.showsSummary)
    }

    @Test
    fun eightyPercentWarnsAndOneHundredAlerts() {
        assertEquals(BudgetStatus.WARNING, line(spent = "400").status)
        assertEquals(BudgetStatus.OVER, line(spent = "500").status)
        assertEquals(BudgetStatus.ON_TRACK, line(spent = "399.99").status)
        assertNull(line(budget = budget(amount = "0"), spent = "10").status)
    }

    // --- List ---

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun opensOnCurrentMonthAndCanPlanAYearAhead() = runTest {
        val viewModel = BudgetsViewModel(repository, UnconfinedTestDispatcher(), { september }) { LocalDate(2026, 9, 10) }
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.uiState.collect {} }
        advanceUntilIdle()
        assertEquals(listOf(september), repository.refreshedMonths)

        viewModel.selectMonth(LocalDate(2027, 9, 1))
        advanceUntilIdle()
        assertEquals(LocalDate(2027, 9, 1), viewModel.uiState.value.month)
        assertEquals(LocalDate(2027, 9, 1), viewModel.uiState.value.lastMonth)

        // Past the planning window: ignored.
        viewModel.selectMonth(LocalDate(2027, 10, 1))
        advanceUntilIdle()
        assertEquals(LocalDate(2027, 9, 1), viewModel.uiState.value.month)
        // The pace belongs to the current month only.
        assertNull(viewModel.uiState.value.pace)
        viewModel.selectMonth(september)
        advanceUntilIdle()
        assertTrue(viewModel.uiState.value.isCurrentMonth)
        assertEquals(MonthPace(day = 10, days = 30), viewModel.uiState.value.pace)
    }

    @Test
    fun paceSplitsWhatIsLeftOverTheDaysLeftCountingToday() {
        val pace = MonthPace.of(LocalDate(2026, 9, 10))
        assertEquals(30, pace.days)
        assertEquals(21, pace.daysLeft)
        assertEquals(1f / 3f, pace.fraction, 0.0001f)
        // 100 / 21 = 4.7619…, rounded down so following it never ends over budget.
        assertEquals(Money.of("4.76", "USD"), pace.perDay(Money.of("100.00", "USD")))
        assertNull(pace.perDay(Money.of("0.00", "USD")))
        assertNull(pace.perDay(Money.of("-5.00", "USD")))
        // On the last day, everything left is today's.
        val lastDay = MonthPace.of(LocalDate(2028, 2, 29))
        assertEquals(1, lastDay.daysLeft)
        assertEquals(Money.of("12.34", "USD"), lastDay.perDay(Money.of("12.34", "USD")))
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun offlineRefreshKeepsTheCachedMonth() = runTest {
        repository.months.value = mapOf(september to month(line(spent = "100")))
        repository.nextRefreshResult = FakeBudgetsRepository.OfflineFailure
        val viewModel = BudgetsViewModel(repository, UnconfinedTestDispatcher(), { september }) { LocalDate(2026, 9, 10) }
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.uiState.collect {} }
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertEquals(1, state.presentation!!.budgeted.size)
        assertEquals(
            com.usesecuro.feature.budgets.repositoryapi.BudgetsError.OFFLINE,
            state.error
        )
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun copyFromMonthCopiesAnEarlierMonthIntoTheShownOne() = runTest {
        val viewModel = BudgetsViewModel(repository, UnconfinedTestDispatcher(), { september }) { LocalDate(2026, 9, 10) }
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.uiState.collect {} }
        advanceUntilIdle()

        val august = LocalDate(2026, 8, 1)
        viewModel.copyFromMonth(august, adjustment = "", overwrite = false)
        advanceUntilIdle()
        // Copies the picked earlier month into the shown one; "copy to next" goes the other way.
        assertEquals(august to september, repository.copies.last())

        viewModel.copyToNextMonth(adjustment = "", overwrite = false)
        advanceUntilIdle()
        assertEquals(september to LocalDate(2026, 10, 1), repository.copies.last())
    }

    // --- Editor ---

    private fun editor(
        budgetId: String? = null,
        categoryId: String? = null,
        month: LocalDate = september,
        today: LocalDate = september,
    ) =
        BudgetEditorViewModel(month, budgetId, categoryId, repository, categories) { today }

    @Test
    fun onlyTodaysMonthReadsAsSoFar() {
        assertTrue(editor().uiState.value.isCurrentMonth)
        // An earlier month's spending is final: the form must not call it "this month so far".
        assertFalse(editor(today = LocalDate(2026, 12, 1)).uiState.value.isCurrentMonth)
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun newBudgetOffersOnlyCategoriesThatCanTakeOne() = runTest {
        categories.categories.value = listOf(
            category("food"),
            category("rent"),
            category("hidden", isHidden = true),
            category("transfer", treatAsTransfer = true),
            category("ignored", isIgnored = true),
        )
        repository.months.value = mapOf(september to month(line("food", spent = "10")))

        val viewModel = editor()
        advanceUntilIdle()

        // Food already has a budget this month.
        assertEquals(listOf("rent"), viewModel.uiState.value.categories.map { it.id })
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun newBudgetValidatesThenSaves() = runTest {
        categories.categories.value = listOf(category("rent"))
        val viewModel = editor()
        advanceUntilIdle()

        viewModel.onAmountChange("0")
        viewModel.save()
        assertEquals(
            setOf(BudgetFormError.INVALID_AMOUNT, BudgetFormError.CATEGORY_REQUIRED),
            viewModel.uiState.value.errors
        )

        viewModel.onCategorySelected("rent")
        viewModel.onAmountChange("1.234,50")
        viewModel.onRecurringChange(false)
        viewModel.save()
        advanceUntilIdle()

        assertEquals(
            listOf(
                BudgetDraft(
                    "rent",
                    BigDecimal("1234.50"),
                    september,
                    isRecurring = false
                )
            ), repository.created
        )
        assertTrue(viewModel.uiState.value.isDone)
        assertTrue(viewModel.uiState.value.isSaved)
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun setBudgetPreselectsTheCategory() = runTest {
        categories.categories.value = listOf(category("rent"), category("fun"))
        repository.months.value =
            mapOf(september to month(line("rent", budget = null, spent = "1500")))

        val viewModel = editor(categoryId = "rent")
        advanceUntilIdle()

        assertEquals("rent", viewModel.uiState.value.categoryId)
        assertEquals(BigDecimal("1500.00"), viewModel.uiState.value.spent!!.amount)
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun pickingACategoryShowsWhatItAlreadySpent() = runTest {
        categories.categories.value = listOf(category("rent"), category("fun"))
        val rent = line("rent", budget = null, spent = "1500")
            .copy(previousMonthSpent = Money(BigDecimal("1400"), CurrencyCode("BRL")))
        repository.months.value = mapOf(september to month(rent))
        val viewModel = editor()
        advanceUntilIdle()
        assertNull(viewModel.uiState.value.spent)

        viewModel.onCategorySelected("rent")
        assertEquals(BigDecimal("1500.00"), viewModel.uiState.value.spent!!.amount)
        assertEquals(BigDecimal("1400"), viewModel.uiState.value.previousMonthSpent!!.amount)

        // Nothing spent in it this month: no figure left over from the category picked before.
        viewModel.onCategorySelected("fun")
        assertNull(viewModel.uiState.value.spent)
        assertNull(viewModel.uiState.value.previousMonthSpent)
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun recurringBudgetFromAnEarlierMonthOffersEveryScope() = runTest {
        val recurring =
            budget(id = "r1", amount = "500", month = LocalDate(2026, 7, 1), isRecurring = true)
        repository.budgets.value = mapOf("r1" to recurring)
        categories.categories.value = listOf(category("food"))

        val viewModel = editor(budgetId = "r1")
        advanceUntilIdle()
        val state = viewModel.uiState.value
        assertEquals(
            listOf(
                BudgetEditScope.FROM_MONTH,
                BudgetEditScope.ONLY_MONTH,
                BudgetEditScope.ALL_MONTHS
            ), state.scopes
        )
        assertEquals("500.00", state.amount)

        viewModel.onAmountChange("650")
        viewModel.onScopeChange(BudgetEditScope.ONLY_MONTH)
        viewModel.save()
        advanceUntilIdle()

        assertEquals(
            listOf(
                FakeBudgetsRepository.Update(
                    "r1",
                    BigDecimal("650.00"),
                    september,
                    BudgetEditScope.ONLY_MONTH
                )
            ), repository.updates
        )
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun unchangedAmountSavesNothingAndDeleteWorks() = runTest {
        repository.budgets.value = mapOf("b1" to budget(id = "b1", amount = "500"))

        val viewModel = editor(budgetId = "b1")
        advanceUntilIdle()
        assertTrue(viewModel.uiState.value.scopes.isEmpty())
        viewModel.onAmountChange("500")
        viewModel.save()
        advanceUntilIdle()
        assertTrue(repository.updates.isEmpty())

        val deleting = editor(budgetId = "b1")
        advanceUntilIdle()
        deleting.delete()
        advanceUntilIdle()
        assertEquals(listOf("b1"), repository.deleted)
        // A delete closes the form without the save's check.
        assertTrue(deleting.uiState.value.isDone)
        assertEquals(false, deleting.uiState.value.isSaved)
    }

    @Test
    fun suggestionsPickTheCategoriesWithoutABudgetAndAddThem() = runTest {
        val november = LocalDate(2026, 11, 1)
        fun suggestion(id: String, hasBudget: Boolean) =
            BudgetSuggestion(
                id,
                id,
                "tag",
                "#6366F1",
                Money(BigDecimal("120.00"), CurrencyCode("USD")),
                hasBudget
            )
        repository.suggestionsResult =
            BudgetsResult.Success(listOf(suggestion("food", false), suggestion("rent", true)))
        val viewModel = BudgetSuggestionsViewModel(november, repository)
        advanceUntilIdle()
        assertEquals(setOf("food"), viewModel.uiState.value.picked)

        viewModel.addPicked()
        advanceUntilIdle()
        assertTrue(viewModel.uiState.value.isDone)
        assertEquals(listOf("food"), repository.created.map { it.categoryId })
    }

    @Test
    fun anotherPeriodSwapsTheRowsInPlaceAndKeepsThePersonsPicks() = runTest {
        val november = LocalDate(2026, 11, 1)
        fun suggestion(id: String, amount: String = "120.00") =
            BudgetSuggestion(id, id, "tag", "#6366F1", Money(BigDecimal(amount), CurrencyCode("USD")), false)
        repository.suggestionsResult =
            BudgetsResult.Success(listOf(suggestion("food"), suggestion("fun")))
        val viewModel = BudgetSuggestionsViewModel(november, repository)
        advanceUntilIdle()
        viewModel.toggle("fun")
        assertEquals(setOf("food"), viewModel.uiState.value.picked)

        repository.suggestionsResult =
            BudgetsResult.Success(listOf(suggestion("food", "90.00"), suggestion("fun"), suggestion("trip")))
        val gate = CompletableDeferred<Unit>()
        repository.suggestionsGate = gate
        viewModel.selectMonths(6)
        // The 3-month rows stay on screen while 6 months load: no skeleton, no blank list.
        val loading = viewModel.uiState.value
        assertFalse(loading.isLoading)
        assertTrue(loading.isRefreshing)
        assertEquals(listOf("food", "fun"), loading.suggestions.map { it.categoryId })

        gate.complete(Unit)
        advanceUntilIdle()
        val loaded = viewModel.uiState.value
        assertFalse(loaded.isRefreshing)
        assertEquals(listOf("food", "fun", "trip"), loaded.suggestions.map { it.categoryId })
        // "fun" stays unticked as the person left it; "trip" is new and starts picked.
        assertEquals(setOf("food", "trip"), loaded.picked)
    }

    @Test
    fun addingWaitsForTheNewPeriodAndSkipsZeroAmounts() = runTest {
        val november = LocalDate(2026, 11, 1)
        fun suggestion(id: String, amount: String = "120.00") =
            BudgetSuggestion(id, id, "tag", "#6366F1", Money(BigDecimal(amount), CurrencyCode("USD")), false)
        repository.suggestionsResult = BudgetsResult.Success(listOf(suggestion("food"), suggestion("fun")))
        val viewModel = BudgetSuggestionsViewModel(november, repository)
        advanceUntilIdle()

        repository.suggestionsResult = BudgetsResult.Success(listOf(suggestion("food", "90.00"), suggestion("fun", "0.00")))
        val gate = CompletableDeferred<Unit>()
        repository.suggestionsGate = gate
        viewModel.selectMonths(12)
        // Tapped while 12 months load: the 3-month amounts on screen are not created.
        viewModel.addPicked()
        advanceUntilIdle()
        assertTrue(repository.created.isEmpty())

        gate.complete(Unit)
        advanceUntilIdle()
        // "fun" was picked, but its 12-month suggestion is zero: no empty budget.
        assertEquals(setOf("food"), viewModel.uiState.value.picked)
        viewModel.addPicked()
        advanceUntilIdle()
        assertEquals(listOf(BigDecimal("90.00")), repository.created.map { it.amount })
    }

    @Test
    fun afterAFailedLoadAddingDoesNothing() = runTest {
        val november = LocalDate(2026, 11, 1)
        repository.suggestionsResult = BudgetsResult.Success(
            listOf(BudgetSuggestion("food", "food", "tag", "#6366F1", Money(BigDecimal("120.00"), CurrencyCode("USD")), false)),
        )
        val viewModel = BudgetSuggestionsViewModel(november, repository)
        advanceUntilIdle()

        // 12 months can't load (offline): the 3-month rows still on screen aren't the chosen period's.
        repository.suggestionsResult = BudgetsResult.Failure(BudgetsError.OFFLINE)
        viewModel.selectMonths(12)
        advanceUntilIdle()
        viewModel.addPicked()
        advanceUntilIdle()

        assertTrue(repository.created.isEmpty())
    }
}
