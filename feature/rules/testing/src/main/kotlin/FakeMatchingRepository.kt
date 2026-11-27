package com.usesecuro.feature.rules.testing

import com.usesecuro.feature.rules.repositoryapi.MatchConditions
import com.usesecuro.feature.rules.repositoryapi.MatchEvent
import com.usesecuro.feature.rules.repositoryapi.MatchRule
import com.usesecuro.feature.rules.repositoryapi.MatchRuleDraft
import com.usesecuro.feature.rules.repositoryapi.MatchSuggestion
import com.usesecuro.feature.rules.repositoryapi.MatchingNodes
import com.usesecuro.feature.rules.repositoryapi.MatchingRepository
import com.usesecuro.feature.rules.repositoryapi.MatchingSet
import com.usesecuro.feature.rules.repositoryapi.RulesError
import com.usesecuro.feature.rules.repositoryapi.RulesResult
import com.usesecuro.feature.rules.repositoryapi.SuggestionEvidence
import kotlinx.coroutines.flow.MutableStateFlow
import java.math.BigDecimal

/** Test double for [MatchingRepository]. */
class FakeMatchingRepository : MatchingRepository {
    override val sets = MutableStateFlow<List<MatchingSet>?>(null)
    var nextFailure: RulesResult.Failure? = null
    var suggestionList: List<MatchSuggestion> = emptyList()
    var events: List<MatchEvent> = emptyList()
    val created = mutableListOf<Pair<String, MatchRuleDraft>>()
    val updated = mutableListOf<Triple<String, String, MatchRuleDraft>>()
    val orders = mutableListOf<Pair<String, List<String>>>()
    val accepted = mutableListOf<String>()
    val declined = mutableListOf<String>()

    private fun <T> result(value: T): RulesResult<T> = nextFailure ?: RulesResult.Success(value)

    override suspend fun refreshSets(): RulesError? = nextFailure?.error

    override suspend fun createRule(node: String, draft: MatchRuleDraft): RulesResult<Unit> {
        created += node to draft
        return result(Unit)
    }

    override suspend fun updateRule(node: String, id: String, draft: MatchRuleDraft): RulesResult<Unit> {
        updated += Triple(node, id, draft)
        return result(Unit)
    }

    override suspend fun setEnabled(node: String, id: String, enabled: Boolean): RulesResult<Unit> = result(Unit)

    override suspend fun reorder(node: String, ids: List<String>): RulesResult<Unit> {
        orders += node to ids
        return result(Unit)
    }

    override suspend fun deleteRule(node: String, id: String): RulesResult<Unit> = result(Unit)

    override suspend fun resetRule(node: String, id: String): RulesResult<Unit> = result(Unit)

    override suspend fun export(node: String): RulesResult<ByteArray> = result("{}".toByteArray())

    override fun inspectImport(file: ByteArray): RulesResult<Int> = result(3)

    override suspend fun import(node: String, file: ByteArray): RulesResult<Pair<Int, Int>> = result(3 to 0)

    override suspend fun suggestions(): RulesResult<List<MatchSuggestion>> = result(suggestionList)

    override suspend fun accept(id: String): RulesResult<Unit> {
        accepted += id
        suggestionList = suggestionList.filterNot { it.id == id }
        return result(Unit)
    }

    override suspend fun decline(id: String): RulesResult<Unit> {
        declined += id
        suggestionList = suggestionList.filterNot { it.id == id }
        return result(Unit)
    }

    override suspend fun history(limit: Int): RulesResult<List<MatchEvent>> = result(events)

    companion object {
        fun matchRule(
            id: String,
            node: String = MatchingNodes.TRANSFER,
            enabled: Boolean = true,
            outcome: String = "link",
            origin: String = "default",
            customised: Boolean = false,
            conditions: MatchConditions = MatchConditions(differentAccount = true),
        ) = MatchRule(id, node, if (origin == "custom") id else null, origin, customised, enabled, outcome, "both", conditions, 0)

        fun suggestion(id: String, kind: String = "transaction", evidence: SuggestionEvidence = SuggestionEvidence(true, null, null, null, 1, "USD")) =
            MatchSuggestion(id, MatchingNodes.TRANSFER, "close_amount_wider_window", kind, "Savings", BigDecimal("10.00"), evidence, null, emptyList())
    }
}
