package com.usesecuro.feature.rules.repository

import com.usesecuro.core.model.Money
import com.usesecuro.core.network.TRANSACTION_TYPE_CREDIT
import com.usesecuro.core.network.ISO_DATE_LENGTH
import com.usesecuro.core.syncapi.SyncRequester
import com.usesecuro.feature.rules.data.remote.MatchRuleDto
import com.usesecuro.feature.rules.data.remote.MatchingRemoteDataSource
import com.usesecuro.feature.rules.repositoryapi.MatchEvent
import com.usesecuro.feature.rules.repositoryapi.MatchRule
import com.usesecuro.feature.rules.repositoryapi.MatchRuleDraft
import com.usesecuro.feature.rules.repositoryapi.MatchSuggestion
import com.usesecuro.feature.rules.repositoryapi.MatchingRepository
import com.usesecuro.feature.rules.repositoryapi.MatchingSet
import com.usesecuro.feature.rules.repositoryapi.RulesError
import com.usesecuro.feature.rules.repositoryapi.RulesResult
import com.usesecuro.feature.rules.repositoryapi.SuggestionCover
import com.usesecuro.feature.rules.repositoryapi.SuggestionTransaction
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.datetime.LocalDate
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.math.RoundingMode
import java.time.LocalDateTime
import java.time.OffsetDateTime
import java.time.ZoneOffset
import java.time.format.DateTimeParseException
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Matching straight from the server: its rules, queue and history change as Securo syncs, so
 * they're read fresh and kept only in memory. Accepting a match links transactions, so a sync
 * follows.
 */
@Singleton
internal class ServerMatchingRepository @Inject constructor(
    private val remote: MatchingRemoteDataSource,
    private val syncRequester: SyncRequester,
    private val json: Json,
) : MatchingRepository {

    private val _sets = MutableStateFlow<List<MatchingSet>?>(null)
    override val sets: StateFlow<List<MatchingSet>?> = _sets.asStateFlow()

    override suspend fun refreshSets(): RulesError? = when (val result = remote.sets()) {
        is RulesResult.Failure -> result.error
        is RulesResult.Success -> {
            _sets.value = result.value.map { set ->
                MatchingSet(
                    node = set.node,
                    active = set.active,
                    rules = set.rules.map { it.toModel() },
                    discarded = set.discarded.map { it.id },
                )
            }
            null
        }
    }

    override suspend fun createRule(node: String, draft: MatchRuleDraft): RulesResult<Unit> {
        val body = buildJsonObject {
            put("node", JsonPrimitive(node))
            put("name", JsonPrimitive(draft.name.trim()))
            put("outcome", JsonPrimitive(draft.outcome))
            put("trigger", JsonPrimitive(draft.trigger))
            put("when", MatchJson.toJson(draft.conditions))
            put("enabled", JsonPrimitive(draft.enabled))
        }
        return remote.create(body).thenRefresh()
    }

    override suspend fun updateRule(
        node: String,
        id: String,
        draft: MatchRuleDraft
    ): RulesResult<Unit> {
        val body = buildJsonObject {
            put("outcome", JsonPrimitive(draft.outcome))
            put("trigger", JsonPrimitive(draft.trigger))
            put("when", MatchJson.toJson(draft.conditions))
        }
        return remote.update(node, id, body).thenRefresh()
    }

    override suspend fun setEnabled(node: String, id: String, enabled: Boolean): RulesResult<Unit> =
        remote.update(node, id, buildJsonObject { put("enabled", JsonPrimitive(enabled)) })
            .thenRefresh()

    override suspend fun reorder(node: String, ids: List<String>): RulesResult<Unit> =
        remote.reorder(node, buildJsonObject { put("order", JsonArray(ids.map(::JsonPrimitive))) })
            .thenRefresh()

    override suspend fun deleteRule(node: String, id: String): RulesResult<Unit> =
        remote.delete(node, id).thenRefresh()

    override suspend fun resetRule(node: String, id: String): RulesResult<Unit> =
        remote.reset(node, id).thenRefresh()

    override suspend fun export(node: String): RulesResult<ByteArray> = remote.export(node)

    override fun inspectImport(file: ByteArray): RulesResult<Int> =
        parsePolicy(file)?.let { policy -> RulesResult.Success(policy.ruleCount()) }
            ?: RulesResult.Failure(RulesError.INVALID_FILE)

    override suspend fun import(node: String, file: ByteArray): RulesResult<Pair<Int, Int>> {
        val payload = parsePolicy(file) ?: return RulesResult.Failure(RulesError.INVALID_FILE)
        val body = buildJsonObject {
            put("payload", payload)
            put("overwrite", JsonPrimitive(true))
        }
        return remote.import(node, body).also { if (it is RulesResult.Success) refreshSets() }
            .map { it.imported to it.skipped }
    }

    /** Only Securo's own format: a categorization export would otherwise "import" nothing and look fine. */
    private fun parsePolicy(file: ByteArray): JsonObject? = try {
        json.parseToJsonElement(file.decodeToString()).jsonObject.takeIf { policy ->
            policy["format"]?.jsonPrimitive?.contentOrNull == POLICY_FORMAT && policy["nodes"] is JsonArray
        }
    } catch (_: SerializationException) {
        null
    } catch (_: IllegalArgumentException) {
        null
    }

    private fun JsonObject.ruleCount(): Int =
        (this["nodes"] as? JsonArray).orEmpty().sumOf { node ->
            ((node as? JsonObject)?.get("rules") as? JsonArray)?.size ?: 0
        }

    override suspend fun suggestions(): RulesResult<List<MatchSuggestion>> =
        remote.suggestions().map { rows ->
            rows.map { dto ->
                MatchSuggestion(
                    id = dto.id,
                    node = dto.node,
                    strategyId = dto.strategyId,
                    kind = dto.kind,
                    label = dto.label,
                    amount = dto.amount.abs().setScale(Money.SCALE, RoundingMode.HALF_EVEN),
                    evidence = MatchJson.evidence(dto.scores),
                    transaction = dto.transaction?.let {
                        SuggestionTransaction(
                            id = it.id,
                            description = it.description,
                            amount = it.amount.abs().setScale(Money.SCALE, RoundingMode.HALF_EVEN),
                            currency = it.currency,
                            date = LocalDate.parse(it.date.take(ISO_DATE_LENGTH)),
                            isIncome = it.type == TRANSACTION_TYPE_CREDIT,
                            accountId = it.accountId,
                        )
                    },
                    covers = dto.covers.map {
                        SuggestionCover(
                            it.kind,
                            it.id,
                            it.label,
                            it.amount.abs().setScale(Money.SCALE, RoundingMode.HALF_EVEN)
                        )
                    },
                )
            }
        }

    override suspend fun accept(id: String): RulesResult<Unit> = remote.accept(id).also {
        if (it is RulesResult.Success) syncRequester.requestSync()
    }.map { }

    override suspend fun decline(id: String): RulesResult<Unit> = remote.decline(id).map { }

    override suspend fun history(limit: Int): RulesResult<List<MatchEvent>> =
        remote.history(limit).map { rows ->
            rows.map {
                MatchEvent(
                    id = it.id,
                    at = parseInstant(it.at),
                    action = it.action,
                    kind = it.kind,
                    label = it.label,
                    amount = it.amount.abs().setScale(Money.SCALE, RoundingMode.HALF_EVEN),
                    currency = it.currency,
                    byUser = it.userId != null,
                    transactionDescription = it.transactionDescription,
                )
            }
        }

    private suspend fun <T> RulesResult<T>.thenRefresh(): RulesResult<Unit> =
        also { if (it is RulesResult.Success) refreshSets() }.map { }

    private fun MatchRuleDto.toModel() = MatchRule(
        id = id,
        node = node,
        name = name,
        origin = origin,
        customised = customised,
        enabled = enabled,
        outcome = outcome,
        trigger = trigger,
        conditions = MatchJson.conditions(conditions),
        position = position,
    )

    private companion object {
        const val POLICY_FORMAT = "securo-reconciliation-rules"
    }
}

/** Securo writes timestamps with an offset; an older row may have none (UTC). */
internal fun parseInstant(text: String): Long = try {
    OffsetDateTime.parse(text).toInstant().toEpochMilli()
} catch (_: DateTimeParseException) {
    try {
        LocalDateTime.parse(text).toInstant(ZoneOffset.UTC).toEpochMilli()
    } catch (_: DateTimeParseException) {
        0L
    }
}
