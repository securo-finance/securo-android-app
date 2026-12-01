package com.usesecuro.feature.rules.testing

import com.usesecuro.feature.rules.repositoryapi.ImportResult
import com.usesecuro.feature.rules.repositoryapi.JoinOp
import com.usesecuro.feature.rules.repositoryapi.PackInstallResult
import com.usesecuro.feature.rules.repositoryapi.Rule
import com.usesecuro.feature.rules.repositoryapi.RuleAction
import com.usesecuro.feature.rules.repositoryapi.RuleCondition
import com.usesecuro.feature.rules.repositoryapi.RuleDraft
import com.usesecuro.feature.rules.repositoryapi.RuleNode
import com.usesecuro.feature.rules.repositoryapi.RulePack
import com.usesecuro.feature.rules.repositoryapi.RulePreview
import com.usesecuro.feature.rules.repositoryapi.RulesError
import com.usesecuro.feature.rules.repositoryapi.RulesRepository
import com.usesecuro.feature.rules.repositoryapi.RulesResult
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map

/** Test double for [RulesRepository]. */
class FakeRulesRepository : RulesRepository {
    val rules = MutableStateFlow<List<Rule>>(emptyList())
    var nextFailure: RulesResult.Failure? = null
    var appliedCount = 0
    val created = mutableListOf<RuleDraft>()
    val updated = mutableListOf<Pair<String, RuleDraft>>()
    val previews = mutableListOf<Pair<RuleDraft, Int>>()
    var preview = RulePreview(0, 0, true, emptyList(), 0)

    override fun observeRules(): Flow<List<Rule>> = rules

    override fun observeRule(id: String): Flow<Rule?> = rules.map { all -> all.firstOrNull { it.id == id } }

    override suspend fun refresh(): RulesError? = nextFailure?.error

    private fun <T> result(value: T): RulesResult<T> = nextFailure ?: RulesResult.Success(value)

    override suspend fun create(draft: RuleDraft): RulesResult<Int> {
        created += draft
        return result(appliedCount)
    }

    override suspend fun update(id: String, draft: RuleDraft): RulesResult<Int> {
        updated += id to draft
        return result(appliedCount)
    }

    override suspend fun setActive(id: String, active: Boolean): RulesResult<Unit> = result(Unit).also {
        if (it is RulesResult.Success) rules.value = rules.value.map { rule -> if (rule.id == id) rule.copy(isActive = active) else rule }
    }

    override suspend fun delete(id: String): RulesResult<Unit> = result(Unit).also {
        if (it is RulesResult.Success) rules.value = rules.value.filterNot { rule -> rule.id == id }
    }

    override suspend fun preview(draft: RuleDraft, offset: Int, limit: Int): RulesResult<RulePreview> {
        previews += draft to offset
        return result(preview)
    }

    override suspend fun applyAll(): RulesResult<Int> = result(appliedCount)

    var transferPairs = 0
    var transferScans = 0
        private set

    override suspend fun scanForTransfers(): RulesResult<Int> {
        transferScans++
        return result(transferPairs)
    }

    override suspend fun export(): RulesResult<ByteArray> = result("{}".toByteArray())

    override fun inspectImport(file: ByteArray): RulesResult<Int> = result(2)

    override suspend fun import(file: ByteArray): RulesResult<ImportResult> = result(ImportResult(2, 0, 0))

    override suspend fun packs(): RulesResult<List<RulePack>> = result(listOf(RulePack("br", "Brasil", "🇧🇷", 30, false)))

    override suspend fun installPack(code: String, createMissingCategories: Boolean): RulesResult<PackInstallResult> =
        result(PackInstallResult(30, 0, 0))

    companion object {
        fun rule(
            id: String,
            name: String = id,
            priority: Int = 0,
            active: Boolean = true,
            conditions: List<RuleNode> = listOf(RuleCondition("description", "contains", name.uppercase())),
            actions: List<RuleAction> = listOf(RuleAction("set_category", "food")),
            op: JoinOp = JoinOp.AND,
        ) = Rule(id, name, op, conditions, actions, priority, active)
    }
}
