package com.usesecuro.feature.rules.ui.matching.editor

import com.usesecuro.feature.rules.repositoryapi.AmountCondition
import com.usesecuro.feature.rules.repositoryapi.MatchConditions
import com.usesecuro.feature.rules.repositoryapi.MatchRule
import com.usesecuro.feature.rules.repositoryapi.MatchRuleDraft
import com.usesecuro.feature.rules.repositoryapi.MatchingNodes
import java.math.BigDecimal

/**
 * The matching-rule form, as typed: numbers stay text until saved, and what the form doesn't show
 * (a shipped rule's `same_account`, a part payment's ratios) is carried through untouched.
 */
internal data class MatchForm(
    val name: String = "",
    val outcome: String = OUTCOME_SUGGEST,
    val trigger: String = "money_arrives",
    val accounts: List<String> = emptyList(),
    val payees: List<String> = emptyList(),
    val direction: String = "any",
    val currencies: String = "",
    val foreignOnly: Boolean = false,
    val amountMin: String = "",
    val amountMax: String = "",
    val textContains: String = "",
    val textExcludes: String = "",
    val counterparty: String = "any",
    val amountMatch: String = "exact",
    val percent: String = "2",
    val maxInvoices: String = "6",
    val fee: String = "0",
    val beforeDays: String = "5",
    val afterDays: String = "30",
    val similarity: String = "",
    val accountNamed: Boolean = false,
    val closestDate: Boolean = false,
    val uniqueCandidate: Boolean = false,
    val accountTypes: List<String> = emptyList(),
    /** Kept as they came. */
    val kept: MatchConditions = MatchConditions(),
) {
    /** A link on an approximate amount needs a single candidate, or Securo refuses it. */
    val unsafeLink: Boolean get() = outcome == OUTCOME_LINK && amountMatch in setOf("tolerance", "partial") && !uniqueCandidate

    val windowValid: Boolean get() = days(beforeDays) != null && days(afterDays) != null

    val similarityValid: Boolean get() = similarity.isBlank() || similarity.toBigDecimalOrNull()?.let { it >= BigDecimal.ZERO && it <= BigDecimal.ONE } == true

    val amountValid: Boolean
        get() {
            val min = amountMin.takeIf { it.isNotBlank() }?.toBigDecimalOrNull()
            val max = amountMax.takeIf { it.isNotBlank() }?.toBigDecimalOrNull()
            if ((amountMin.isNotBlank() && min == null) || (amountMax.isNotBlank() && max == null)) return false
            if (min != null && max != null && min > max) return false
            return when (amountMatch) {
                "tolerance" -> percent.toBigDecimalOrNull()?.let { it >= BigDecimal.ZERO && it <= BigDecimal(100) } == true
                "set" -> maxInvoices.toIntOrNull() in 2..6 && fee.toBigDecimalOrNull()?.let { it >= BigDecimal.ZERO && it <= BigDecimal(20) } == true
                else -> true
            }
        }

    val currenciesValid: Boolean get() = codes(currencies).all { it.length == 3 && it.all(Char::isLetter) }

    fun isValid(creating: Boolean): Boolean =
        (!creating || name.isNotBlank()) && !unsafeLink && windowValid && similarityValid && amountValid && currenciesValid

    fun toConditions(node: String): MatchConditions {
        val isTransfer = node == MatchingNodes.TRANSFER
        return kept.copy(
            counterparty = if (isTransfer) kept.counterparty else counterparty,
            amount = AmountCondition(
                match = amountMatch,
                percent = when (amountMatch) {
                    "tolerance" -> percent.trim()
                    "set" -> fee.trim()
                    else -> null
                },
                minRatio = kept.amount?.minRatio,
                maxRatio = kept.amount?.maxRatio,
                maxInvoices = if (amountMatch == "set") maxInvoices.toIntOrNull() else null,
                epsilon = kept.amount?.epsilon,
                min = amountMin.trim().ifEmpty { null },
                max = amountMax.trim().ifEmpty { null },
            ),
            beforeDays = days(beforeDays),
            afterDays = days(afterDays),
            similarity = similarity.trim().ifEmpty { null },
            currencies = codes(currencies).map { it.uppercase() },
            foreignOnly = foreignOnly,
            accounts = accounts,
            payees = payees,
            direction = direction,
            textContains = words(textContains),
            textExcludes = words(textExcludes),
            accountTypes = if (isTransfer) accountTypes else kept.accountTypes,
            closestDate = if (isTransfer) closestDate else kept.closestDate,
            uniqueCandidate = uniqueCandidate,
            accountNameInDescription = if (isTransfer) accountNamed else kept.accountNameInDescription,
            differentAccount = if (isTransfer) true else kept.differentAccount,
        )
    }

    fun toDraft(node: String) = MatchRuleDraft(name = name, outcome = outcome, trigger = trigger, conditions = toConditions(node))

    companion object {
        /** A new rule starts like the web's: exact amount, 5 days early to 30 late; transfers pair legs two days apart. */
        fun blank(node: String): MatchForm = if (node == MatchingNodes.TRANSFER) {
            MatchForm(trigger = "both", beforeDays = "2", afterDays = "2", closestDate = true, uniqueCandidate = true, kept = MatchConditions(differentAccount = true))
        } else {
            MatchForm()
        }

        fun of(rule: MatchRule): MatchForm {
            val c = rule.conditions
            val amount = c.amount
            return MatchForm(
                name = rule.name.orEmpty(),
                outcome = rule.outcome,
                trigger = rule.trigger,
                accounts = c.accounts,
                payees = c.payees,
                direction = c.direction ?: "any",
                currencies = c.currencies.joinToString(", "),
                foreignOnly = c.foreignOnly,
                amountMin = c.amount?.min.orEmpty(),
                amountMax = c.amount?.max.orEmpty(),
                textContains = c.textContains.joinToString(", "),
                textExcludes = c.textExcludes.joinToString(", "),
                counterparty = c.counterparty ?: "any",
                amountMatch = c.amount?.match ?: "exact",
                percent = if (amount?.match == "tolerance") amount.percent ?: "2" else "2",
                maxInvoices = (c.amount?.maxInvoices ?: 6).toString(),
                fee = if (amount?.match == "set") amount.percent ?: "0" else "0",
                beforeDays = (c.beforeDays ?: 0).toString(),
                afterDays = (c.afterDays ?: 0).toString(),
                similarity = c.similarity.orEmpty(),
                accountNamed = c.accountNameInDescription,
                closestDate = c.closestDate,
                uniqueCandidate = c.uniqueCandidate,
                accountTypes = c.accountTypes,
                kept = c,
            )
        }
    }
}

private fun days(text: String): Int? = text.trim().toIntOrNull()?.takeIf { it in 0..MAX_WINDOW_DAYS }

/** Several, separated by commas, means any of them. */
internal fun words(text: String): List<String> = text.split(',').map { it.trim() }.filter { it.isNotEmpty() }

private fun codes(text: String): List<String> = words(text)

/** Date windows go up to a year, like the web's field. */
private const val MAX_WINDOW_DAYS = 365

/** A matching rule's outcome: link the pair right away, or suggest it for review. */
internal const val OUTCOME_LINK = "link"
internal const val OUTCOME_SUGGEST = "suggest"
