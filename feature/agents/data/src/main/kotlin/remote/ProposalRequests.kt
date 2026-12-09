package com.usesecuro.feature.agents.data.remote

import com.usesecuro.feature.agents.repositoryapi.ProposalKind
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import java.math.BigDecimal

/** One request applying a proposal makes: [path] is under the server's base URL. */
internal data class ProposalCall(val method: String, val path: String, val body: JsonObject? = null)

/** What applying a proposal will send, or why it can't. */
internal sealed interface ProposalPlan {
    data class Calls(val calls: List<ProposalCall>) : ProposalPlan

    /** The name is already used: creating it would make a duplicate (the web refuses too). */
    data class NameTaken(val name: String) : ProposalPlan

    /** The proposal lacks what its endpoint needs (an id): nothing is sent. */
    data object Invalid : ProposalPlan
}

/**
 * The requests that apply a proposal, the same the web's proposal card makes
 * (`components/agents/proposal-card.tsx`, `applyProposal`): each kind is one of Securo's own
 * endpoints, so the server checks it as if the person had made the change by hand.
 */
internal object ProposalRequests {
    @Suppress("CyclomaticComplexMethod", "LongMethod")
    fun plan(kind: ProposalKind, data: JsonObject): ProposalPlan {
        val p = data.obj("proposed")
        val changes = data.obj("changes")
        val targetId = data.obj("target").text("id")
        data.obj("name_collision").text("name")?.let { taken ->
            if (kind == ProposalKind.CREATE_CATEGORY || kind == ProposalKind.CREATE_CATEGORY_GROUP) {
                return ProposalPlan.NameTaken(taken)
            }
        }
        val calls: List<ProposalCall> = when (kind) {
            ProposalKind.CATEGORIZE -> {
                val ids = data.array("affected").mapNotNull { (it as? JsonObject)?.text("id") }
                val category = data.obj("target_category").text("id") ?: return ProposalPlan.Invalid
                listOf(
                    ProposalCall(
                        PATCH,
                        "api/transactions/bulk-categorize",
                        body("transaction_ids" to JsonArray(ids.map(::JsonPrimitive)), "category_id" to JsonPrimitive(category)),
                    ),
                )
            }
            ProposalKind.CREATE_CATEGORY -> listOf(
                ProposalCall(POST, "api/categories", p.pick("name", "group_id", "icon", "color")),
            )
            ProposalKind.CREATE_CATEGORY_GROUP -> listOf(
                ProposalCall(POST, "api/category-groups", p.pick("name", "icon", "color")),
            )
            ProposalKind.CREATE_BUDGET -> listOf(
                ProposalCall(
                    POST,
                    "api/budgets",
                    body(
                        "category_id" to p["category_id"],
                        "amount" to number(p["amount"]),
                        "month" to p["month"],
                        "is_recurring" to JsonPrimitive(p.bool("is_recurring") == true),
                    ),
                ),
            )
            ProposalKind.UPDATE_BUDGET -> listOf(
                ProposalCall(PATCH, "api/budgets/${targetId ?: return ProposalPlan.Invalid}", body("amount" to number(changes["amount"]))),
            )
            ProposalKind.DELETE_BUDGET -> listOf(ProposalCall(DELETE, "api/budgets/${targetId ?: return ProposalPlan.Invalid}"))
            ProposalKind.CREATE_MANUAL_ACCOUNT -> listOf(
                ProposalCall(
                    POST,
                    "api/accounts",
                    body(
                        "name" to p["name"],
                        "type" to p["type"],
                        "currency" to p["currency"],
                        "balance" to number(p["opening_balance"]),
                        "balance_date" to p.nonBlank("opening_balance_date"),
                    ),
                ),
            )
            ProposalKind.UPDATE_MANUAL_ACCOUNT -> {
                val id = targetId ?: return ProposalPlan.Invalid
                val fields = buildMap {
                    if ("opening_balance" in changes) put("balance", number(changes["opening_balance"]))
                    if ("opening_balance_date" in changes) put("balance_date", changes["opening_balance_date"] ?: JsonNull)
                    changes.text("name")?.let { put("name", JsonPrimitive(it)) }
                    changes.text("type")?.let { put("type", JsonPrimitive(it)) }
                }
                listOf(ProposalCall(PATCH, "api/accounts/$id", JsonObject(fields)))
            }
            ProposalKind.CREATE_PAYEE_RULE -> {
                val pattern = p.text("match_pattern") ?: return ProposalPlan.Invalid
                val rule = body(
                    "name" to JsonPrimitive("Rule: ${pattern.take(RULE_NAME_PATTERN_LENGTH)}"),
                    "conditions_op" to JsonPrimitive("and"),
                    "conditions" to JsonArray(
                        listOf(body("field" to JsonPrimitive("description"), "op" to JsonPrimitive("contains"), "value" to JsonPrimitive(pattern))),
                    ),
                    "actions" to JsonArray(listOf(body("op" to JsonPrimitive("set_category"), "value" to p["category_id"]))),
                    "priority" to JsonPrimitive(PAYEE_RULE_PRIORITY),
                    "is_active" to JsonPrimitive(true),
                )
                listOf(ProposalCall(POST, "api/rules", rule))
            }
            ProposalKind.CREATE_RULE -> listOf(ProposalCall(POST, "api/rules", p))
            ProposalKind.UPDATE_RULE -> listOf(ProposalCall(PATCH, "api/rules/${targetId ?: return ProposalPlan.Invalid}", changes))
            ProposalKind.DELETE_RULE -> listOf(ProposalCall(DELETE, "api/rules/${targetId ?: return ProposalPlan.Invalid}"))
            ProposalKind.CREATE_TRANSACTION -> {
                val lines = categoryLines(p)
                val fields = p.pick("description", "currency", "type", "date", "account_id", "category_id", "notes").toMutableMap()
                fields["amount"] = number(p["amount"])
                splits(p)?.let { fields["splits"] = it }
                if (lines != null) {
                    fields["category_lines"] = lines
                    fields.remove("category_id")
                }
                listOf(ProposalCall(POST, "api/transactions", JsonObject(fields)))
            }
            ProposalKind.UPDATE_TRANSACTION_NOTES -> {
                val notes = changes.text("notes")?.let(::JsonPrimitive) ?: JsonNull
                listOf(ProposalCall(PATCH, "api/transactions/${targetId ?: return ProposalPlan.Invalid}", body("notes" to notes)))
            }
            ProposalKind.CREATE_RECURRING_TRANSACTION -> {
                val lines = categoryLines(p)
                val fields = p.pick(
                    "description", "currency", "type", "frequency", "start_date", "end_date", "account_id", "category_id",
                ).toMutableMap()
                fields["amount"] = number(p["amount"])
                p.int("day_of_month")?.let { fields["day_of_month"] = JsonPrimitive(it) }
                if (lines != null) {
                    fields["category_lines"] = lines
                    fields.remove("category_id")
                }
                listOf(ProposalCall(POST, "api/recurring-transactions", JsonObject(fields)))
            }
            ProposalKind.UPDATE_RECURRING_TRANSACTION ->
                listOf(ProposalCall(PATCH, "api/recurring-transactions/${targetId ?: return ProposalPlan.Invalid}", changes))
            ProposalKind.CANCEL_RECURRING_TRANSACTION -> {
                val path = "api/recurring-transactions/${targetId ?: return ProposalPlan.Invalid}"
                if (data.text("mode") == "delete") {
                    listOf(ProposalCall(DELETE, path))
                } else {
                    listOf(ProposalCall(PATCH, path, body("is_active" to JsonPrimitive(false))))
                }
            }
            ProposalKind.CREATE_GOAL -> {
                val fields = p.pick("name", "currency", "deadline", "icon", "color").toMutableMap()
                fields["target_amount"] = number(p["target_amount"])
                if (p["initial_amount"].isPresent()) fields["initial_amount"] = number(p["initial_amount"])
                listOf(ProposalCall(POST, "api/goals", JsonObject(fields)))
            }
            ProposalKind.UPDATE_GOAL -> listOf(ProposalCall(PATCH, "api/goals/${targetId ?: return ProposalPlan.Invalid}", changes))
            ProposalKind.LINK_TRANSFER -> listOf(
                ProposalCall(POST, "api/transactions/link-transfer", body("transaction_ids" to data.array("transaction_ids"))),
            )
            ProposalKind.UNLINK_TRANSFER -> listOf(
                ProposalCall(DELETE, "api/connections/transfers/${data.text("transfer_pair_id") ?: return ProposalPlan.Invalid}"),
            )
            ProposalKind.CREATE_ASSET -> listOf(ProposalCall(POST, "api/assets", JsonObject(p - "group_name")))
            ProposalKind.UPDATE_ASSET -> {
                val id = targetId ?: return ProposalPlan.Invalid
                val regenerate = data.bool("regenerate_growth") == true
                val fields = JsonObject(changes - "value_entry" - "group_name")
                val valueEntry = changes["value_entry"] as? JsonObject
                buildList {
                    if (fields.isNotEmpty() || regenerate) {
                        add(ProposalCall(PATCH, "api/assets/$id" + if (regenerate) "?regenerate_growth=true" else "", fields))
                    }
                    if (valueEntry != null) {
                        add(
                            ProposalCall(
                                POST,
                                "api/assets/$id/values",
                                body("amount" to number(valueEntry["amount"]), "date" to valueEntry["date"]),
                            ),
                        )
                    }
                }
            }
            ProposalKind.ARCHIVE_ASSETS -> {
                val ids = data.array("asset_ids").takeIf { it.isNotEmpty() }
                    ?: JsonArray(data.array("affected").mapNotNull { (it as? JsonObject)?.get("id") })
                listOf(
                    ProposalCall(
                        POST,
                        "api/assets/archive",
                        body("asset_ids" to ids, "is_archived" to JsonPrimitive(data.bool("is_archived") ?: true)),
                    ),
                )
            }
            ProposalKind.ASSET_PURCHASE_BACKFILL -> {
                val id = targetId ?: return ProposalPlan.Invalid
                val entries = (data["value_entries"] as? JsonArray ?: data.array("values")).mapNotNull { it as? JsonObject }
                val fields = buildMap {
                    changes["purchase_date"]?.let { put("purchase_date", it) }
                    if ("purchase_price" in changes) put("purchase_price", number(changes["purchase_price"]))
                    put("values", JsonArray(entries.map { body("date" to it["date"], "amount" to number(it["amount"])) }))
                }
                listOf(ProposalCall(POST, "api/assets/$id/backfill", JsonObject(fields)))
            }
            ProposalKind.CREATE_ROUTINE -> {
                if (p.text("agent_id").isNullOrBlank()) return ProposalPlan.Invalid
                val routine = p.pick("agent_id", "name", "instructions", "schedule").toMutableMap()
                routine["notify"] = p["notify"].takeIf { it.isPresent() } ?: JsonPrimitive("new")
                listOf(ProposalCall(POST, "api/agents/routines", JsonObject(routine)))
            }
            ProposalKind.UPDATE_ROUTINE ->
                listOf(ProposalCall(PATCH, "api/agents/routines/${targetId ?: return ProposalPlan.Invalid}", changes))
            ProposalKind.DELETE_ROUTINE ->
                listOf(ProposalCall(DELETE, "api/agents/routines/${targetId ?: return ProposalPlan.Invalid}"))
            ProposalKind.RUN_ROUTINE ->
                listOf(ProposalCall(POST, "api/agents/routines/${targetId ?: return ProposalPlan.Invalid}/run", JsonObject(emptyMap())))
        }
        return if (calls.isEmpty()) ProposalPlan.Invalid else ProposalPlan.Calls(calls)
    }

    /** The ids an archive proposal already knew were gone, before it is sent. */
    fun knownMissing(data: JsonObject): Set<String> =
        data.array("missing_ids").mapNotNull { (it as? JsonPrimitive)?.contentOrNull }.toSet()

    /** A transaction's split between categories, sent only with two or more lines (one line is its category). */
    private fun categoryLines(p: JsonObject): JsonObject? {
        val block = p.obj("category_lines")
        val lines = block.array("lines").mapNotNull { it as? JsonObject }
        if (lines.size < 2) return null
        val percent = block.text("share_type") == "percent"
        return body(
            "share_type" to JsonPrimitive(if (percent) "percent" else "exact"),
            "lines" to JsonArray(
                lines.map { line ->
                    if (percent) {
                        body("category_id" to line["category_id"], "share_pct" to number(line["share_pct"]))
                    } else {
                        body("category_id" to line["category_id"], "amount" to number(line["amount"]))
                    }
                },
            ),
        )
    }

    /** A group split as the transactions endpoint takes it (`member_id` becomes `group_member_id`). */
    private fun splits(p: JsonObject): JsonObject? {
        val block = p.obj("splits")
        val items = block.array("items").mapNotNull { it as? JsonObject }
        if (items.isEmpty()) return null
        return body(
            "share_type" to JsonPrimitive(block.text("share_type") ?: "equal"),
            "splits" to JsonArray(
                items.map { item ->
                    JsonObject(
                        buildMap {
                            put("group_member_id", item["member_id"] ?: JsonNull)
                            if (item["share_amount"].isPresent()) put("share_amount", number(item["share_amount"]))
                            if (item["share_pct"].isPresent()) put("share_pct", number(item["share_pct"]))
                        },
                    )
                },
            ),
        )
    }

    /** An amount as a JSON number, exactly (the server may send it as a string). */
    private fun number(element: JsonElement?): JsonElement {
        val content = (element as? JsonPrimitive)?.takeUnless { it is JsonNull }?.contentOrNull ?: return JsonNull
        return try {
            JsonPrimitive(BigDecimal(content))
        } catch (_: NumberFormatException) {
            JsonNull
        }
    }

    /** Only the [keys] the proposal has a value for, as the web leaves empty ones out. */
    private fun JsonObject.pick(vararg keys: String): JsonObject =
        JsonObject(keys.mapNotNull { key -> this[key]?.takeIf { it.isPresent() }?.let { key to it } }.toMap())

    private fun JsonObject.nonBlank(key: String): JsonElement? = this[key]?.takeIf { it.isPresent() }

    private fun JsonElement?.isPresent(): Boolean =
        this != null && this !is JsonNull && !(this is JsonPrimitive && isString && content.isEmpty())

    private fun body(vararg fields: Pair<String, JsonElement?>): JsonObject =
        JsonObject(fields.mapNotNull { (key, value) -> value?.let { key to it } }.toMap())

    private fun JsonObject.text(key: String): String? = (this[key] as? JsonPrimitive)?.contentOrNull

    private fun JsonObject.int(key: String): Int? = text(key)?.toIntOrNull()

    private fun JsonObject.bool(key: String): Boolean? = (this[key] as? JsonPrimitive)?.booleanOrNull

    private fun JsonObject.obj(key: String): JsonObject = this[key] as? JsonObject ?: JsonObject(emptyMap())

    private fun JsonObject.array(key: String): JsonArray = this[key] as? JsonArray ?: JsonArray(emptyList())

    const val POST = "POST"
    const val PATCH = "PATCH"
    const val DELETE = "DELETE"

    /** The web names a payee rule after the first characters of what it matches. */
    private const val RULE_NAME_PATTERN_LENGTH = 60

    /** The web's priority for a payee rule. */
    private const val PAYEE_RULE_PRIORITY = 10
}
