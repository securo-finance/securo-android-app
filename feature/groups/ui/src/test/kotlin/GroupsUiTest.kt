package com.usesecuro.feature.groups.ui

import com.usesecuro.core.model.CurrencyCode
import com.usesecuro.core.model.Money
import com.usesecuro.feature.groups.repositoryapi.BalanceLine
import com.usesecuro.feature.groups.repositoryapi.GroupBalances
import com.usesecuro.feature.groups.repositoryapi.GroupTransaction
import com.usesecuro.feature.groups.testing.FakeGroupsRepository.Companion.group
import com.usesecuro.feature.groups.testing.FakeGroupsRepository.Companion.member
import kotlinx.datetime.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.math.BigDecimal

class GroupsUiTest {

    private val brl = CurrencyCode("BRL")
    private fun money(value: String) = Money(BigDecimal(value).setScale(Money.SCALE), brl)
    private fun line(member: String, amount: String) = BalanceLine(member, money(amount), money(amount))

    private val trip = group("trip", members = listOf(member("me", "Me", isSelf = true), member("ana", "Ana"), member("bo", "Bo")))

    @Test
    fun ownersSeeWhoOwesThemAndWhomTheyOwe() {
        val rows = balanceRows(trip, GroupBalances("me", listOf(line("ana", "50"), line("bo", "-20"))))

        assertEquals(listOf("ana", "bo"), rows.map { it.counterpart?.id })
        assertTrue(rows[0].owesYou)
        assertFalse(rows[1].owesYou)
        assertEquals(BigDecimal("20.00"), rows[1].amount.amount)
        val (owed, owe) = totals(rows, brl)
        assertEquals(BigDecimal("50.00"), owed.amount)
        assertEquals(BigDecimal("20.00"), owe.amount)
    }

    @Test
    fun aSharedGroupShowsOnlyYourLineWithTheOwner() {
        val shared = trip.copy(isOwner = false)
        val rows = balanceRows(shared, GroupBalances("ana", listOf(line("ana", "30"), line("bo", "10"))))

        val mine = rows.single()
        assertNull(mine.counterpart)
        // Positive: you (Ana) owe the owner.
        assertFalse(mine.owesYou)
    }

    @Test
    fun settlingStartsWithWhoeverOwesAsThePayer() {
        val rows = balanceRows(trip, GroupBalances("me", listOf(line("ana", "50"), line("bo", "-20"))))

        assertEquals("ana" to "me", settleMembers(trip, rows[0]))
        assertEquals("me" to "bo", settleMembers(trip, rows[1]))
    }

    @Test
    fun spendingCountsExpensesInTheGroupCurrencyPerMonthAndCategory() {
        fun tx(date: LocalDate, amount: String, category: String?, income: Boolean = false, currency: CurrencyCode = brl) =
            GroupTransaction("t$date$amount", date, "x", Money(BigDecimal(amount).setScale(Money.SCALE), currency), income, category, 2)
        val summary = spendingSummary(
            listOf(
                tx(LocalDate(2026, 9, 3), "100", "food"),
                tx(LocalDate(2026, 9, 10), "50", "fuel"),
                tx(LocalDate(2026, 7, 1), "30", "food"),
                tx(LocalDate(2026, 9, 11), "999", "food", income = true),
                tx(LocalDate(2026, 9, 12), "999", "food", currency = CurrencyCode("USD")),
            ),
            brl,
            today = LocalDate(2026, 9, 29),
        )!!

        assertEquals(6, summary.months.size)
        assertEquals(LocalDate(2026, 4, 1), summary.months.first().first)
        assertEquals(BigDecimal("150.00"), summary.months.last().second)
        assertEquals(BigDecimal("30.00"), summary.months[3].second)
        assertEquals(listOf("food" to BigDecimal("130.00"), "fuel" to BigDecimal("50.00")), summary.categories)
        assertEquals(BigDecimal("180.00"), summary.total)
    }

    @Test
    fun filtersSplitActiveAndArchived() {
        val groups = listOf(trip, group("old", isArchived = true))
        assertEquals(listOf("trip"), groups.filteredBy(GroupFilter.ACTIVE).map { it.id })
        assertEquals(listOf("old"), groups.filteredBy(GroupFilter.ARCHIVED).map { it.id })
        assertEquals(2, groups.filteredBy(GroupFilter.ALL).size)
    }
}
