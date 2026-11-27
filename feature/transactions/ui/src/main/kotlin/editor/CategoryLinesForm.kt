package com.usesecuro.feature.transactions.ui.editor

import androidx.compose.runtime.Immutable
import com.usesecuro.core.common.money.parseAmount
import com.usesecuro.core.common.money.parseDecimal
import com.usesecuro.core.common.unit.PERCENT_WHOLE
import com.usesecuro.feature.transactions.repositoryapi.CategoryLine
import com.usesecuro.feature.transactions.repositoryapi.CategoryLineDraft
import com.usesecuro.feature.transactions.repositoryapi.CategoryLinesDraft
import java.math.BigDecimal
import java.math.RoundingMode

/** One part of a split across categories as typed: the category and an amount, or a percentage. */
@Immutable
internal data class CategoryLineForm(val categoryId: String? = null, val value: String = "")

/** Why the parts can't be saved yet. */
internal enum class CategoryLinesProblem {
    /** Fewer than two parts, a part without a category, or a category twice. */
    CATEGORIES,

    /** Amounts not adding up to the transaction's. */
    AMOUNTS,

    /** Percentages not adding up to 100. */
    PERCENT,
}

/** A transaction's parts as the form starts with them: amounts, or percentages when Securo has them. */
internal fun List<CategoryLine>.toLineForms(byPercent: Boolean): List<CategoryLineForm> =
    map { line ->
        val value = if (byPercent) line.percent else line.amount.amount
        CategoryLineForm(line.categoryId, value?.stripTrailingZeros()?.toPlainString().orEmpty())
    }

/** The parts are split by percentage when Securo sent a percentage for every one. */
internal fun List<CategoryLine>.areByPercent(): Boolean = isNotEmpty() && all { it.percent != null }

/** Two new empty parts, for a split being turned on. */
internal fun startingLines(categoryId: String?): List<CategoryLineForm> =
    listOf(CategoryLineForm(categoryId), CategoryLineForm())

/** What stops the parts from being saved for [amount]; `null` when they can be. */
internal fun TransactionForm.categoryLinesProblem(amount: BigDecimal?): CategoryLinesProblem? {
    val ids = categoryLines.map { it.categoryId }
    if (categoryLines.size < 2 || ids.any { it == null } || ids.toSet().size != ids.size) return CategoryLinesProblem.CATEGORIES
    return if (categoryLinesByPercent) {
        val percents = categoryLines.map { parseDecimal(it.value) }
        val total = percents.fold(BigDecimal.ZERO) { sum, it -> sum + (it ?: BigDecimal.ZERO) }
        CategoryLinesProblem.PERCENT.takeIf {
            percents.any { it == null || it.signum() <= 0 } || total.compareTo(
                BigDecimal(PERCENT_WHOLE)
            ) != 0
        }
    } else {
        val amounts = categoryLines.map { parseAmount(it.value) }
        val total = amounts.fold(BigDecimal.ZERO) { sum, it -> sum + (it ?: BigDecimal.ZERO) }
        CategoryLinesProblem.AMOUNTS.takeIf {
            amount == null || amounts.any { it == null || it.signum() <= 0 } || total.compareTo(
                amount
            ) != 0
        }
    }
}

/**
 * The parts to send for [amount]: amounts as typed, or percentages with each part's amount worked
 * out (rounded to cents, the last part taking what's left, so they add up).
 */
internal fun TransactionForm.categoryLinesDraft(amount: BigDecimal): CategoryLinesDraft? {
    if (categoryLinesProblem(amount) != null) return null
    if (!categoryLinesByPercent) {
        return CategoryLinesDraft(
            byPercent = false,
            lines = categoryLines.map {
                CategoryLineDraft(
                    it.categoryId!!,
                    parseAmount(it.value)!!,
                    null
                )
            })
    }
    var left = amount
    val lines = categoryLines.mapIndexed { index, line ->
        val percent = parseDecimal(line.value)!!
        val part = if (index == categoryLines.lastIndex) left else amount.multiply(percent)
            .divide(BigDecimal(PERCENT_WHOLE), 2, RoundingMode.HALF_EVEN)
        left -= part
        CategoryLineDraft(line.categoryId!!, part, percent)
    }
    return CategoryLinesDraft(byPercent = true, lines = lines)
}

/** The same parts as the transaction has: categories, amounts and percentages. */
internal fun CategoryLinesDraft?.sameAs(lines: List<CategoryLine>): Boolean {
    val mine = this?.lines.orEmpty().map {
        Triple(
            it.categoryId,
            it.amount.stripTrailingZeros(),
            it.percent?.stripTrailingZeros()
        )
    }
    val theirs = lines.map {
        Triple(
            it.categoryId,
            it.amount.amount.stripTrailingZeros(),
            it.percent?.stripTrailingZeros()
        )
    }
    return mine == theirs
}
