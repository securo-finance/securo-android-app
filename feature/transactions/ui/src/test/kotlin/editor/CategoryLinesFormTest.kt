package com.usesecuro.feature.transactions.ui.editor

import kotlinx.datetime.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.math.BigDecimal

class CategoryLinesFormTest {
    private val form = TransactionForm(date = LocalDate(2026, 11, 18), splitCategories = true)

    @Test
    fun amountsMustAddUpAndEachCategoryCountsOnce() {
        val lines = listOf(CategoryLineForm("food", "20"), CategoryLineForm("health", "10"))
        assertNull(form.copy(categoryLines = lines).categoryLinesProblem(BigDecimal("30")))
        assertEquals(
            CategoryLinesProblem.AMOUNTS,
            form.copy(categoryLines = lines).categoryLinesProblem(BigDecimal("31"))
        )
        assertEquals(
            CategoryLinesProblem.CATEGORIES,
            form.copy(
                categoryLines = listOf(
                    CategoryLineForm("food", "20"),
                    CategoryLineForm("food", "10")
                )
            ).categoryLinesProblem(BigDecimal("30")),
        )
    }

    @Test
    fun percentagesBecomeAmountsThatAddUpToTheTotal() {
        val split = form.copy(
            categoryLinesByPercent = true,
            categoryLines = listOf(
                CategoryLineForm("a", "33.33"),
                CategoryLineForm("b", "33.33"),
                CategoryLineForm("c", "33.34")
            ),
        )
        val draft = split.categoryLinesDraft(BigDecimal("10.00"))!!
        // The last part takes what's left, so the parts add up to the cent.
        assertEquals(
            listOf(BigDecimal("3.33"), BigDecimal("3.33"), BigDecimal("3.34")),
            draft.lines.map { it.amount })
        assertEquals(
            CategoryLinesProblem.PERCENT,
            split.copy(categoryLines = split.categoryLines.dropLast(1))
                .categoryLinesProblem(BigDecimal("10"))
        )
    }
}
