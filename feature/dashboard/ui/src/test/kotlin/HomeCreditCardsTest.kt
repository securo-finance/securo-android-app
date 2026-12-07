@file:OptIn(ExperimentalCoroutinesApi::class)

package com.usesecuro.feature.dashboard.ui

import com.usesecuro.core.model.CurrencyCode
import com.usesecuro.core.model.Money
import com.usesecuro.core.testing.util.MainDispatcherRule
import com.usesecuro.feature.accounts.repositoryapi.Account
import com.usesecuro.feature.accounts.repositoryapi.AccountType
import com.usesecuro.feature.accounts.repositoryapi.CreditCardDetails
import com.usesecuro.feature.accounts.testing.FakeAccountsRepository
import com.usesecuro.feature.accounts.testing.FakeAccountsRepository.Companion.account
import com.usesecuro.feature.accounts.testing.FakeAccountsRepository.Companion.usd
import com.usesecuro.feature.budgets.testing.FakeBudgetsRepository
import com.usesecuro.feature.connections.testing.FakeConnectionsRepository
import com.usesecuro.feature.dashboard.testing.FakeDashboardRepository
import com.usesecuro.feature.settings.testing.FakeSettingsRepository
import com.usesecuro.feature.transactions.testing.FakeTransactionsRepository
import java.math.BigDecimal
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

class HomeCreditCardsTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val usdCode = CurrencyCode("USD")
    private val today = LocalDate(2026, 9, 15)

    private fun card(id: String, balance: String, due: LocalDate? = null, openBill: Money? = null): Account =
        account(id = id, name = "Card $id", type = AccountType.CREDIT_CARD, balance = balance).copy(
            creditCard = CreditCardDetails(null, null, null, null, null, due, null, null),
            openBill = openBill,
        )

    @Test
    fun cardsAddUpWhatTheyOweAndWhatIsLeftInCheckingAndSavings() {
        val cards = homeCards(
            listOf(
                card("a", "-300.00", due = LocalDate(2026, 9, 17)),
                card("b", "-1200.00", due = LocalDate(2026, 9, 30)),
                account(id = "c", type = AccountType.CHECKING, balance = "2000.00"),
                account(id = "s", type = AccountType.SAVINGS, balance = "500.00"),
                account(id = "i", type = AccountType.INVESTMENT, balance = "9000.00"),
            ),
            usdCode,
            today,
        )!!
        assertEquals(BigDecimal("1500.00"), cards.owed.amount)
        assertEquals(BigDecimal("1000.00"), cards.afterPaying!!.amount)
        // Largest debt first; the one due in two days is marked.
        assertEquals(listOf("b", "a"), cards.rows.map { it.accountId })
        assertTrue(cards.rows.single { it.accountId == "a" }.dueSoon)
        assertFalse(cards.rows.single { it.accountId == "b" }.dueSoon)
        assertEquals(2, cards.rows.single { it.accountId == "a" }.dueInDays)
    }

    @Test
    fun aPastDueBillCountsAsDueSoon() {
        val row = homeCards(listOf(card("a", "-50.00", due = LocalDate(2026, 9, 10))), usdCode, today)!!.rows.single()
        assertTrue(row.dueInDays!! < 0)
        assertTrue(row.dueSoon)
    }

    @Test
    fun nothingShowsWhenNoOpenCardOwes() {
        assertNull(homeCards(listOf(account(type = AccountType.CHECKING)), usdCode, today))
        assertNull(homeCards(listOf(card("a", "25.00")), usdCode, today))
        assertNull(homeCards(listOf(card("a", "-80.00").copy(isClosed = true)), usdCode, today))
    }

    @Test
    fun aCardOnASharedLineCountsItsOwnBillSoTheRowsAddUp() {
        // Both cards report the line's whole balance; each one's own bill is its part.
        val cards = homeCards(
            listOf(
                card("a", "-1000.00", openBill = usd("700.00")),
                card("b", "-1000.00", openBill = usd("300.00")),
            ),
            usdCode,
            today,
        )!!
        assertEquals(BigDecimal("1000.00"), cards.owed.amount)
        assertNull(cards.afterPaying)
    }

    @Test
    fun atMostFourCardsAreListedButAllAreCounted() {
        val cards = homeCards((1..6).map { card("$it", "-$it.00") }, usdCode, today)!!
        assertEquals(MAX_CARD_ROWS, cards.rows.size)
        assertEquals(BigDecimal("21.00"), cards.owed.amount)
    }

    @Test
    fun homeShowsTheCardsOnTheCurrentMonthOnly() = runTest {
        val accounts = FakeAccountsRepository()
        accounts.accounts.value = listOf(card("a", "-300.00"))
        val viewModel = DashboardViewModel(
            FakeDashboardRepository(),
            FakeBudgetsRepository(),
            FakeTransactionsRepository(),
            FakeConnectionsRepository(),
            accounts,
            FakeSettingsRepository(),
            UnconfinedTestDispatcher(),
            { today },
        ) { LocalDate(2026, 9, 1) }
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.uiState.collect {} }
        advanceUntilIdle()
        assertEquals(BigDecimal("300.00"), viewModel.uiState.value.cards!!.owed.amount)

        viewModel.previousMonth()
        advanceUntilIdle()
        assertNull(viewModel.uiState.value.cards)
    }
}
