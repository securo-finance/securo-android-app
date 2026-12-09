package com.usesecuro.feature.goals.ui

import kotlinx.datetime.LocalDate
import com.usesecuro.core.model.SupportedCurrency
import com.usesecuro.core.testing.util.MainDispatcherRule
import com.usesecuro.feature.accounts.testing.FakeAccountsRepository
import com.usesecuro.feature.accounts.testing.FakeAccountsRepository.Companion.account
import com.usesecuro.feature.assets.testing.FakeAssetsRepository
import com.usesecuro.feature.auth.testing.FakeAuthRepository
import com.usesecuro.feature.goals.repositoryapi.GoalStatus
import com.usesecuro.feature.goals.repositoryapi.GoalTracking
import com.usesecuro.feature.goals.testing.FakeGoalsRepository
import com.usesecuro.feature.goals.testing.FakeGoalsRepository.Companion.goal
import com.usesecuro.feature.goals.ui.editor.GoalEditorUiState
import com.usesecuro.feature.goals.ui.editor.GoalEditorViewModel
import com.usesecuro.feature.goals.ui.editor.GoalForm
import com.usesecuro.feature.goals.ui.editor.GoalFormError
import com.usesecuro.feature.goals.ui.editor.TrackingChoices
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.math.BigDecimal

@OptIn(ExperimentalCoroutinesApi::class)
class GoalsUiTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val repository = FakeGoalsRepository()
    private val accounts = FakeAccountsRepository()
    private val auth = FakeAuthRepository()
    private val assets = FakeAssetsRepository()

    @Test
    fun saveNeedsTheRequiredFieldsFilled() {
        fun ready(form: GoalForm) = GoalEditorUiState(isLoading = false, form = form).hasRequiredFields

        assertEquals(false, ready(GoalForm()))
        assertEquals(false, ready(GoalForm(name = "Trip")))
        assertEquals(true, ready(GoalForm(name = "Trip", target = "5000")))
        // A goal that follows an account, asset or wallet needs it picked.
        assertEquals(false, ready(GoalForm(name = "Trip", target = "5000", tracking = GoalTracking.ACCOUNT)))
        assertEquals(true, ready(GoalForm(name = "Trip", target = "5000", tracking = GoalTracking.ACCOUNT, accountId = "a1")))
        assertEquals(false, ready(GoalForm(name = "Car", target = "9000", tracking = GoalTracking.ASSET)))
        assertEquals(false, ready(GoalForm(name = "Stocks", target = "9000", tracking = GoalTracking.ASSET_GROUP)))
    }

    @Test
    fun opensOnActiveGoalsAndFiltersByStatus() = runTest {
        repository.goals.value = listOf(goal("g1"), goal("g2", status = GoalStatus.PAUSED), goal("g3", status = GoalStatus.ARCHIVED))
        val viewModel = GoalsViewModel(repository)
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.uiState.collect {} }
        advanceUntilIdle()

        assertEquals(listOf("g1"), viewModel.uiState.value.goals!!.map { it.id })
        viewModel.selectFilter(GoalFilter.ALL)
        assertEquals(listOf("g1", "g2", "g3"), viewModel.uiState.value.goals!!.map { it.id })
        assertEquals(1, repository.refreshCount)
    }

    @Test
    fun actionsFollowTheStatusLikeTheWeb() {
        assertEquals(
            listOf(GoalAction.PAUSE, GoalAction.COMPLETE, GoalAction.ARCHIVE, GoalAction.EDIT, GoalAction.DELETE),
            goal().actions(),
        )
        assertEquals(GoalAction.RESUME, goal(status = GoalStatus.PAUSED).actions().first())
        assertEquals(listOf(GoalAction.UNARCHIVE, GoalAction.EDIT, GoalAction.DELETE), goal(status = GoalStatus.ARCHIVED).actions())
        assertEquals(GoalStatus.ACTIVE, GoalAction.UNARCHIVE.status)
    }

    @Test
    fun aMovedGoalNamesTheTabItWentToAndCanGoBack() {
        // Every status has its tab, so the message can always say where the goal went.
        GoalStatus.entries.forEach { assertEquals(it, it.filter.status) }
        val move = GoalMove("g1", from = GoalStatus.ACTIVE, action = GoalAction.COMPLETE, serial = 1)
        assertEquals(GoalStatus.COMPLETED, move.to)
        assertEquals(GoalFilter.COMPLETED, move.to.filter)
        assertEquals(GoalStatus.ACTIVE, move.from)
    }

    @Test
    fun undoingAMovePutsTheGoalBack() = runTest {
        repository.goals.value = listOf(goal("g1"))
        val viewModel = GoalsViewModel(repository)
        val move = GoalMove("g1", from = GoalStatus.ACTIVE, action = GoalAction.ARCHIVE, serial = 1)
        viewModel.setStatus(move.goalId, move.to)
        viewModel.setStatus(move.goalId, move.from)
        advanceUntilIdle()

        assertEquals(listOf("g1" to GoalStatus.ARCHIVED, "g1" to GoalStatus.ACTIVE), repository.statusChanges)
    }

    @Test
    fun pausingGoesToTheRepository() = runTest {
        repository.goals.value = listOf(goal("g1"))
        val viewModel = GoalsViewModel(repository)
        viewModel.setStatus("g1", GoalStatus.PAUSED)
        advanceUntilIdle()

        assertEquals(listOf("g1" to GoalStatus.PAUSED), repository.statusChanges)
    }

    @Test
    fun newGoalDefaultsToThePrimaryCurrencyAndIsValidated() = runTest {
        accounts.primaryCurrency.value = com.usesecuro.core.model.CurrencyCode("BRL")
        auth.currencies = listOf(SupportedCurrency("USD", "$", "US Dollar", ""), SupportedCurrency("BRL", "R$", "Real", ""))
        val viewModel = GoalEditorViewModel(null, repository, accounts, auth, assets) { LocalDate(2026, 11, 30) }
        advanceUntilIdle()
        assertEquals("BRL", viewModel.uiState.value.form.currency)

        viewModel.onFormChange(viewModel.uiState.value.form.copy(tracking = GoalTracking.ACCOUNT))
        viewModel.save()
        assertEquals(
            setOf(GoalFormError.NAME_REQUIRED, GoalFormError.INVALID_TARGET, GoalFormError.ACCOUNT_REQUIRED),
            viewModel.uiState.value.errors,
        )

        accounts.accounts.value = listOf(account(id = "wallet", name = "Wallet"))
        viewModel.onFormChange(viewModel.uiState.value.form.copy(name = " Trip ", target = "6.000,50", accountId = "wallet"))
        viewModel.save()
        advanceUntilIdle()

        val draft = repository.created.single()
        assertEquals("Trip", draft.name)
        assertEquals(BigDecimal("6000.50"), draft.target)
        assertEquals("wallet", draft.accountId)
        assertTrue(viewModel.uiState.value.isDone)
        assertTrue(viewModel.uiState.value.isSaved)
    }

    @Test
    fun aWalletGoalNeedsAWallet() = runTest {
        val viewModel = GoalEditorViewModel(null, repository, accounts, auth, assets) { LocalDate(2026, 11, 30) }
        advanceUntilIdle()
        assertTrue(GoalTracking.ASSET_GROUP in TrackingChoices)

        viewModel.onFormChange(viewModel.uiState.value.form.copy(name = "House", target = "100000", tracking = GoalTracking.ASSET_GROUP))
        viewModel.save()
        assertEquals(setOf(GoalFormError.WALLET_REQUIRED), viewModel.uiState.value.errors)

        viewModel.onFormChange(viewModel.uiState.value.form.copy(assetGroupId = "w1", assetId = "ignored"))
        viewModel.save()
        advanceUntilIdle()

        val draft = repository.created.single()
        assertEquals("w1", draft.assetGroupId)
        assertEquals(null, draft.assetId)
    }

    @Test
    fun onlyAnOpenGoalPastHalfwaySaysWhatIsLeft() {
        // Early on, the saved amount is what motivates: nothing extra.
        assertEquals(null, goal(target = "8000", current = "3999.99").amountToGo())
        // From halfway, what's left to the end.
        assertEquals(BigDecimal("4000.00"), goal(target = "8000", current = "4000").amountToGo()?.amount)
        assertEquals(
            BigDecimal("3000.00"),
            goal(target = "8000", current = "5000", status = GoalStatus.PAUSED).amountToGo()?.amount,
        )
        // Reached, completed or archived: nothing is left to save.
        assertEquals(null, goal(target = "8000", current = "8200").amountToGo())
        assertEquals(null, goal(target = "8000", current = "6000", status = GoalStatus.COMPLETED).amountToGo())
        assertEquals(null, goal(target = "8000", current = "6000", status = GoalStatus.ARCHIVED).amountToGo())
    }
}
