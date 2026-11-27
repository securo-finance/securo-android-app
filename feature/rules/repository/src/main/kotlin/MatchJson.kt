package com.usesecuro.feature.rules.repository

import com.usesecuro.feature.rules.repositoryapi.AmountCondition
import com.usesecuro.feature.rules.repositoryapi.MatchConditions
import com.usesecuro.feature.rules.repositoryapi.SuggestionEvidence
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull

/** A matching rule's `when` object, both ways, as `reconciliation_rule_service.validate_config` reads it. */
internal object MatchJson {
    fun conditions(json: JsonObject): MatchConditions {
        val amount = json["amount"] as? JsonObject
        val date = json["date"] as? JsonObject
        val currency = json["currency"] as? JsonObject
        val text = json["text"] as? JsonObject
        return MatchConditions(
            counterparty = json.text("counterparty"),
            amount = amount?.let {
                AmountCondition(
                    match = it.text("match") ?: "exact",
                    percent = it.text("percent"),
                    minRatio = it.text("min_ratio"),
                    maxRatio = it.text("max_ratio"),
                    maxInvoices = (it["max_invoices"] as? JsonPrimitive)?.intOrNull,
                    epsilon = it.text("epsilon"),
                    min = it.text("min"),
                    max = it.text("max"),
                )
            },
            beforeDays = (date?.get("before_days") as? JsonPrimitive)?.intOrNull,
            afterDays = (date?.get("after_days") as? JsonPrimitive)?.intOrNull,
            similarity = (json["description_similarity"] as? JsonObject)?.text("min"),
            hasCurrency = currency != null,
            currencies = currency?.list("in").orEmpty(),
            foreignOnly = currency?.flag("foreign") == true,
            accounts = (json["accounts"] as? JsonObject)?.list("in").orEmpty(),
            payees = (json["payees"] as? JsonObject)?.list("in").orEmpty(),
            direction = json.text("direction"),
            textContains = text?.list("contains").orEmpty(),
            textExcludes = text?.list("not_contains").orEmpty(),
            accountTypes = json.list("account_types"),
            closestDate = json.text("tie_break") == "closest_date",
            sameAccount = json.flag("same_account") == true,
            differentAccount = json.flag("different_account") == true,
            uniqueCandidate = json.flag("unique_candidate") == true,
            accountNameInDescription = json.flag("account_name_in_description") == true,
        )
    }

    fun toJson(conditions: MatchConditions): JsonObject = buildJsonObject {
        conditions.counterparty?.let { put("counterparty", JsonPrimitive(it)) }
        conditions.amount?.let { amount ->
            put(
                "amount",
                buildJsonObject {
                    put("match", JsonPrimitive(amount.match))
                    when (amount.match) {
                        "tolerance" -> put("percent", JsonPrimitive(amount.percent ?: "2"))
                        "partial" -> {
                            put("min_ratio", JsonPrimitive(amount.minRatio ?: "0.05"))
                            put("max_ratio", JsonPrimitive(amount.maxRatio ?: "0.95"))
                        }
                        "set" -> {
                            put("max_invoices", JsonPrimitive(amount.maxInvoices ?: AmountCondition.DEFAULT_MAX_INVOICES))
                            put("percent", JsonPrimitive(amount.percent ?: "0"))
                        }
                        "ratio" -> put("epsilon", JsonPrimitive(amount.epsilon ?: "0.02"))
                    }
                    amount.min?.takeIf { it.isNotBlank() }?.let { put("min", JsonPrimitive(it)) }
                    amount.max?.takeIf { it.isNotBlank() }?.let { put("max", JsonPrimitive(it)) }
                },
            )
        }
        if (conditions.beforeDays != null || conditions.afterDays != null) {
            put(
                "date",
                buildJsonObject {
                    put("before_days", JsonPrimitive(conditions.beforeDays ?: 0))
                    put("after_days", JsonPrimitive(conditions.afterDays ?: 0))
                },
            )
        }
        conditions.similarity?.takeIf { it.isNotBlank() }?.let { put("description_similarity", buildJsonObject { put("min", JsonPrimitive(it)) }) }
        if (conditions.hasCurrency || conditions.currencies.isNotEmpty() || conditions.foreignOnly) {
            put(
                "currency",
                buildJsonObject {
                    put("conversion", JsonPrimitive("reject"))
                    if (conditions.currencies.isNotEmpty()) put("in", JsonArray(conditions.currencies.map { JsonPrimitive(it.uppercase()) }))
                    if (conditions.foreignOnly) put("foreign", JsonPrimitive(true))
                },
            )
        }
        if (conditions.accounts.isNotEmpty()) put("accounts", buildJsonObject { put("in", JsonArray(conditions.accounts.map(::JsonPrimitive))) })
        if (conditions.payees.isNotEmpty()) put("payees", buildJsonObject { put("in", JsonArray(conditions.payees.map(::JsonPrimitive))) })
        conditions.direction?.takeIf { it != "any" }?.let { put("direction", JsonPrimitive(it)) }
        if (conditions.textContains.isNotEmpty() || conditions.textExcludes.isNotEmpty()) {
            put(
                "text",
                buildJsonObject {
                    words(conditions.textContains)?.let { put("contains", it) }
                    words(conditions.textExcludes)?.let { put("not_contains", it) }
                },
            )
        }
        if (conditions.accountTypes.isNotEmpty()) put("account_types", JsonArray(conditions.accountTypes.map(::JsonPrimitive)))
        if (conditions.closestDate) put("tie_break", JsonPrimitive("closest_date"))
        if (conditions.sameAccount) put("same_account", JsonPrimitive(true))
        if (conditions.differentAccount) put("different_account", JsonPrimitive(true))
        if (conditions.uniqueCandidate) put("unique_candidate", JsonPrimitive(true))
        if (conditions.accountNameInDescription) put("account_name_in_description", JsonPrimitive(true))
    }

    fun evidence(scores: JsonObject) = SuggestionEvidence(
        amountExact = scores.flag("amount_exact"),
        amountExpected = scores.text("amount_expected"),
        amountMoved = scores.text("amount_moved"),
        sameCounterparty = scores.flag("same_counterparty"),
        daysApart = (scores["days_apart"] as? JsonPrimitive)?.intOrNull,
        currency = scores.text("currency"),
    )

    /** One word is sent as text, several as a list (any of them), like the web. */
    private fun words(values: List<String>): JsonElement? {
        val cleaned = values.map { it.trim() }.filter { it.isNotEmpty() }
        return when (cleaned.size) {
            0 -> null
            1 -> JsonPrimitive(cleaned.single())
            else -> JsonArray(cleaned.map(::JsonPrimitive))
        }
    }

    private fun JsonObject.text(key: String): String? = (this[key] as? JsonPrimitive)?.takeUnless { it is JsonNull }?.contentOrNull

    private fun JsonObject.flag(key: String): Boolean? = (this[key] as? JsonPrimitive)?.booleanOrNull

    /** A list, or a single value where Securo allows one. */
    private fun JsonObject.list(key: String): List<String> = when (val value = this[key]) {
        is JsonArray -> value.mapNotNull { (it as? JsonPrimitive)?.contentOrNull }
        is JsonPrimitive -> listOfNotNull(value.takeUnless { it is JsonNull }?.contentOrNull)
        else -> emptyList()
    }
}
