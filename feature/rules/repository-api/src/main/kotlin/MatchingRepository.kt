package com.usesecuro.feature.rules.repositoryapi

import kotlinx.coroutines.flow.StateFlow
import kotlinx.datetime.LocalDate
import java.math.BigDecimal

/** Securo's matching sets (`/api/reconciliation`): what money is matched against. */
object MatchingNodes {
    const val TRANSFER = "reconciliation.match_transfer"
    const val RECURRING = "reconciliation.match_recurring"
    const val INVOICE = "reconciliation.match_invoice"
}

/** How close an amount must be (`when.amount`). */
data class AmountCondition(
    /** `exact`, `tolerance`, `ratio`, `partial` or `set`. */
    val match: String = "exact",
    /** Tolerance (`tolerance`) or fee (`set`), in percent. */
    val percent: String? = null,
    val minRatio: String? = null,
    val maxRatio: String? = null,
    /** How many invoices one payment may settle (`set`); Securo's default is [DEFAULT_MAX_INVOICES]. */
    val maxInvoices: Int? = null,
    val epsilon: String? = null,
    /** An amount band on the payment itself. */
    val min: String? = null,
    val max: String? = null,
) {
    companion object {
        const val DEFAULT_MAX_INVOICES = 6
    }
}

/**
 * A matching rule's conditions (`when`). Every field is optional; flags that are `false` are left
 * out on the wire, like the web does.
 */
data class MatchConditions(
    /** `any` or `same_payee`. */
    val counterparty: String? = null,
    val amount: AmountCondition? = null,
    val beforeDays: Int? = null,
    val afterDays: Int? = null,
    /** 0–1, as text; `null` ignores the description. */
    val similarity: String? = null,
    /** Present when Securo sent a currency condition (it always rejects conversion). */
    val hasCurrency: Boolean = false,
    val currencies: List<String> = emptyList(),
    val foreignOnly: Boolean = false,
    val accounts: List<String> = emptyList(),
    val payees: List<String> = emptyList(),
    /** `any`, `credit` or `debit`. */
    val direction: String? = null,
    val textContains: List<String> = emptyList(),
    val textExcludes: List<String> = emptyList(),
    /** `checking`, `savings`, `credit_card`, `investment`, `wallet`. */
    val accountTypes: List<String> = emptyList(),
    val closestDate: Boolean = false,
    val sameAccount: Boolean = false,
    val differentAccount: Boolean = false,
    val uniqueCandidate: Boolean = false,
    val accountNameInDescription: Boolean = false,
)

data class MatchRule(
    /** A shipped id (`exact_amount_nearby`) or `custom_…`. */
    val id: String,
    val node: String,
    /** Only the workspace's own rules have one; shipped ones are named by the app. */
    val name: String?,
    /** `default` (shipped) or `custom`. */
    val origin: String,
    /** A shipped rule this workspace changed, or one of its own. */
    val customised: Boolean,
    val enabled: Boolean,
    /** `link` or `suggest`. */
    val outcome: String,
    /** `money_arrives`, `invoice_issued` or `both`. */
    val trigger: String,
    val conditions: MatchConditions,
    val position: Int,
) {
    val isShipped: Boolean get() = origin != "custom"
}

/** One set of rules, in the order they are tried (the first that matches wins). */
data class MatchingSet(
    val node: String,
    val active: Boolean,
    val rules: List<MatchRule>,
    /** Shipped rules this workspace deleted; restoring brings them back. */
    val discarded: List<String>,
)

data class MatchRuleDraft(
    val name: String,
    val outcome: String,
    val trigger: String,
    val conditions: MatchConditions,
    val enabled: Boolean = true,
)

data class SuggestionTransaction(
    val id: String,
    val description: String?,
    /** Positive; [isIncome] gives the direction. */
    val amount: BigDecimal,
    val currency: String?,
    val date: LocalDate,
    val isIncome: Boolean,
    val accountId: String?,
)

/** One promise a suggestion names. */
data class SuggestionCover(val kind: String, val id: String, val label: String?, val amount: BigDecimal)

/** The evidence behind a suggestion, signal by signal. */
data class SuggestionEvidence(
    val amountExact: Boolean?,
    val amountExpected: String?,
    val amountMoved: String?,
    val sameCounterparty: Boolean?,
    val daysApart: Int?,
    val currency: String?,
)

/** A match matching wasn't sure enough to make: waiting for the user. */
data class MatchSuggestion(
    val id: String,
    val node: String,
    val strategyId: String,
    /** `transaction` (a transfer's other leg), `invoice` or `recurring`. */
    val kind: String,
    val label: String?,
    val amount: BigDecimal,
    val evidence: SuggestionEvidence,
    val transaction: SuggestionTransaction?,
    val covers: List<SuggestionCover>,
)

/** One thing matching did (`linked`, `suggested`, `accepted`, `declined`, `expired`, `unlinked`). */
data class MatchEvent(
    val id: String,
    /** Epoch milliseconds. */
    val at: Long,
    val action: String,
    val kind: String,
    val label: String?,
    val amount: BigDecimal,
    val currency: String?,
    /** `false` when the rules did it on their own. */
    val byUser: Boolean,
    val transactionDescription: String?,
)

/**
 * Bridge to Securo's matching: its rules, the queue of suggestions and the history. It is live
 * server state, so nothing is cached on the device; the last answers are kept in memory.
 */
interface MatchingRepository {
    /** `null` until first loaded. */
    val sets: StateFlow<List<MatchingSet>?>

    suspend fun refreshSets(): RulesError?

    suspend fun createRule(node: String, draft: MatchRuleDraft): RulesResult<Unit>

    /** A shipped rule keeps its name; only what it does changes. */
    suspend fun updateRule(node: String, id: String, draft: MatchRuleDraft): RulesResult<Unit>

    suspend fun setEnabled(node: String, id: String, enabled: Boolean): RulesResult<Unit>

    /** The whole order of the set, first to last. */
    suspend fun reorder(node: String, ids: List<String>): RulesResult<Unit>

    suspend fun deleteRule(node: String, id: String): RulesResult<Unit>

    /** Puts a shipped rule back as Securo ships it today (also a deleted one). */
    suspend fun resetRule(node: String, id: String): RulesResult<Unit>

    suspend fun export(node: String): RulesResult<ByteArray>

    /** The number of rules in a matching-rules file, or [RulesError.INVALID_FILE]. */
    fun inspectImport(file: ByteArray): RulesResult<Int>

    /** Replaces the set's rules and their order; `imported` to `skipped`. */
    suspend fun import(node: String, file: ByteArray): RulesResult<Pair<Int, Int>>

    suspend fun suggestions(): RulesResult<List<MatchSuggestion>>

    suspend fun accept(id: String): RulesResult<Unit>

    suspend fun decline(id: String): RulesResult<Unit>

    suspend fun history(limit: Int = 100): RulesResult<List<MatchEvent>>
}
