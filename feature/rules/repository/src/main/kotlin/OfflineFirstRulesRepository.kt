package com.usesecuro.feature.rules.repository

import com.usesecuro.core.model.Money
import com.usesecuro.core.syncapi.SyncStatus
import com.usesecuro.core.network.TRANSACTION_TYPE_CREDIT
import com.usesecuro.core.network.ISO_DATE_LENGTH
import com.usesecuro.core.model.SessionState
import com.usesecuro.core.session.SessionManager
import com.usesecuro.core.syncapi.SyncRequester
import com.usesecuro.core.syncapi.Syncable
import com.usesecuro.feature.rules.data.local.RuleDao
import com.usesecuro.feature.rules.data.local.RuleEntity
import com.usesecuro.feature.rules.data.remote.RuleDto
import com.usesecuro.feature.rules.data.remote.RulesRemoteDataSource
import com.usesecuro.feature.rules.repositoryapi.ImportResult
import com.usesecuro.feature.rules.repositoryapi.PackInstallResult
import com.usesecuro.feature.rules.repositoryapi.Rule
import com.usesecuro.feature.rules.repositoryapi.RuleDraft
import com.usesecuro.feature.rules.repositoryapi.RulePack
import com.usesecuro.feature.rules.repositoryapi.RulePreview
import com.usesecuro.feature.rules.repositoryapi.RulePreviewItem
import com.usesecuro.feature.rules.repositoryapi.RulesError
import com.usesecuro.feature.rules.repositoryapi.RulesRepository
import com.usesecuro.feature.rules.repositoryapi.RulesResult
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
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
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Cached rules; every change goes to the server first (it runs the rules) and the cache follows.
 * When Securo says it changed existing transactions, a sync brings them to the device.
 */
@Singleton
internal class OfflineFirstRulesRepository @Inject constructor(
    private val dao: RuleDao,
    private val remote: RulesRemoteDataSource,
    private val syncRequester: SyncRequester,
    private val sessionManager: SessionManager,
    private val json: Json,
    /** Counts each refresh as sync activity, so a workspace switch waits for it. */
    private val activity: SyncStatus,
) : RulesRepository, Syncable {

    override fun observeRules(): Flow<List<Rule>> = dao.observeAll().map { rows -> rows.map { it.toModel() } }

    override fun observeRule(id: String): Flow<Rule?> = dao.observe(id).map { it?.toModel() }

    override suspend fun refresh(): RulesError? = activity.track {
        when (val result = remote.list()) {
            is RulesResult.Failure -> result.error
            is RulesResult.Success -> {
                dao.replaceAll(result.value.map { it.toEntity() })
                null
            }
        }
    }

    override suspend fun sync(): Boolean {
        if (sessionManager.state.value != SessionState.SignedIn) return true
        return refresh() == null
    }

    // Changes are tracked as sync activity: a workspace switch waits, and the answer is cached in
    // the workspace the change was made in.
    override suspend fun create(draft: RuleDraft): RulesResult<Int> = activity.track { saved(remote.create(draft.toJson())) }

    override suspend fun update(id: String, draft: RuleDraft): RulesResult<Int> = activity.track { saved(remote.update(id, draft.toJson())) }

    private suspend fun saved(result: RulesResult<RuleDto>): RulesResult<Int> = result.also {
        if (it is RulesResult.Success) {
            dao.upsertAll(listOf(it.value.toEntity()))
            if (it.value.appliedCount > 0) syncRequester.requestSync()
        }
    }.map { it.appliedCount }

    override suspend fun setActive(id: String, active: Boolean): RulesResult<Unit> {
        val body = buildJsonObject {
            put("is_active", JsonPrimitive(active))
            put("apply_to_existing", JsonPrimitive(false))
        }
        return activity.track {
            remote.update(id, body).also { result ->
                if (result is RulesResult.Success) dao.upsertAll(listOf(result.value.toEntity()))
            }
        }.map { }
    }

    override suspend fun delete(id: String): RulesResult<Unit> = activity.track {
        remote.delete(id).also { result ->
            if (result is RulesResult.Success || (result as? RulesResult.Failure)?.error == RulesError.NOT_FOUND) dao.delete(id)
        }
    }

    override suspend fun preview(draft: RuleDraft, offset: Int, limit: Int): RulesResult<RulePreview> {
        val body = JsonObject(
            draft.toJson().filterKeys { it != "name" && it != "priority" } +
                mapOf("limit" to JsonPrimitive(limit), "offset" to JsonPrimitive(offset)),
        )
        return remote.preview(body).map { dto ->
            RulePreview(
                matched = dto.matched,
                willChange = dto.willChange,
                willApply = dto.willApply,
                offset = dto.offset,
                sample = dto.sample.map {
                    RulePreviewItem(
                        id = it.id,
                        date = LocalDate.parse(it.date.take(ISO_DATE_LENGTH)),
                        description = it.description,
                        amount = it.amount.abs().setScale(Money.SCALE, RoundingMode.HALF_EVEN),
                        currency = it.currency,
                        isIncome = it.type == TRANSACTION_TYPE_CREDIT,
                        currentCategoryName = it.currentCategoryName,
                        newCategoryName = it.newCategoryName,
                        willChange = it.willChange,
                    )
                },
            )
        }
    }

    override suspend fun applyAll(): RulesResult<Int> = remote.applyAll().also { result ->
        if (result is RulesResult.Success && result.value > 0) syncRequester.requestSync()
    }

    override suspend fun scanForTransfers(): RulesResult<Int> = remote.scanForTransfers().also { result ->
        // The linked transactions changed on the server.
        if (result is RulesResult.Success && result.value > 0) syncRequester.requestSync()
    }

    override suspend fun export(): RulesResult<ByteArray> = remote.export()

    override fun inspectImport(file: ByteArray): RulesResult<Int> =
        parseExport(file)?.let { RulesResult.Success((it["rules"] as JsonArray).size) } ?: RulesResult.Failure(RulesError.INVALID_FILE)

    override suspend fun import(file: ByteArray): RulesResult<ImportResult> {
        val payload = parseExport(file) ?: return RulesResult.Failure(RulesError.INVALID_FILE)
        val body = buildJsonObject {
            put("payload", payload)
            put("overwrite", JsonPrimitive(true))
        }
        return activity.track { remote.import(body).also { if (it is RulesResult.Success) refresh() } }
            .map { ImportResult(it.imported, it.skipped, it.overwritten) }
    }

    /** The web accepts only its own export format. */
    private fun parseExport(file: ByteArray): JsonObject? = try {
        json.parseToJsonElement(file.decodeToString()).jsonObject.takeIf { payload ->
            payload["format"]?.jsonPrimitive?.contentOrNull == EXPORT_FORMAT && payload["rules"] is JsonArray
        }
    } catch (_: SerializationException) {
        null
    } catch (_: IllegalArgumentException) {
        null
    }

    override suspend fun packs(): RulesResult<List<RulePack>> = remote.packs().map { packs ->
        packs.map { RulePack(it.code, it.name, it.flag, it.ruleCount, it.installed) }
    }

    override suspend fun installPack(code: String, createMissingCategories: Boolean): RulesResult<PackInstallResult> =
        activity.track { remote.installPack(code, createMissingCategories).also { if (it is RulesResult.Success) refresh() } }
            .map { PackInstallResult(it.installed, it.unresolved, it.categoriesCreated) }

    private fun RuleEntity.toModel(): Rule = Rule(
        id = id,
        name = name,
        conditionsOp = com.usesecuro.feature.rules.repositoryapi.JoinOp.fromWire(conditionsOp),
        conditions = RuleJson.nodes(json.parseToJsonElement(conditionsJson) as? JsonArray),
        actions = RuleJson.actions(json.parseToJsonElement(actionsJson) as? JsonArray),
        priority = priority,
        isActive = isActive,
    )

    private companion object {
        const val EXPORT_FORMAT = "securo-categorization-rules"
    }
}

internal inline fun <T, R> RulesResult<T>.map(transform: (T) -> R): RulesResult<R> = when (this) {
    is RulesResult.Failure -> this
    is RulesResult.Success -> RulesResult.Success(transform(value))
}

internal fun RuleDto.toEntity() = RuleEntity(
    id = id,
    name = name,
    conditionsOp = conditionsOp,
    conditionsJson = conditions.toString(),
    actionsJson = actions.toString(),
    priority = priority,
    isActive = isActive,
)

internal fun RuleDraft.toJson(): JsonObject = buildJsonObject {
    put("name", JsonPrimitive(name.trim()))
    put("conditions_op", JsonPrimitive(conditionsOp.wireName))
    put("conditions", RuleJson.fromNodes(conditions))
    put("actions", RuleJson.fromActions(actions))
    put("priority", JsonPrimitive(priority))
    put("is_active", JsonPrimitive(isActive))
    put("apply_to_existing", JsonPrimitive(applyToExisting))
    // Like the web: replacing categories only means something when applying to existing ones.
    put("overwrite_existing_categories", JsonPrimitive(applyToExisting && overwriteExistingCategories))
}
