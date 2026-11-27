package com.usesecuro.feature.rules.repository

import com.usesecuro.feature.rules.repositoryapi.JoinOp
import com.usesecuro.feature.rules.repositoryapi.RuleAction
import com.usesecuro.feature.rules.repositoryapi.RuleCondition
import com.usesecuro.feature.rules.repositoryapi.RuleConditionGroup
import com.usesecuro.feature.rules.repositoryapi.RuleNode
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull

/**
 * Securo's condition and action JSON. A group has `conditions` and no `field`; values may be
 * strings or numbers on the server, and are text here.
 */
internal object RuleJson {
    fun nodes(array: JsonArray?): List<RuleNode> = array.orEmpty().mapNotNull { element ->
        val node = element as? JsonObject ?: return@mapNotNull null
        val nested = node["conditions"] as? JsonArray
        if (nested != null) {
            RuleConditionGroup(JoinOp.fromWire(node.text("op")), nested.mapNotNull { (it as? JsonObject)?.condition() })
        } else {
            node.condition()
        }
    }

    fun actions(array: JsonArray?): List<RuleAction> = array.orEmpty().mapNotNull { element ->
        val action = element as? JsonObject ?: return@mapNotNull null
        RuleAction(action.text("op") ?: return@mapNotNull null, action.text("value"))
    }

    fun fromNodes(nodes: List<RuleNode>): JsonArray = JsonArray(
        nodes.map { node ->
            when (node) {
                is RuleCondition -> node.toJson()
                is RuleConditionGroup -> buildJsonObject {
                    put("op", JsonPrimitive(node.op.wireName))
                    put("conditions", JsonArray(node.conditions.map { it.toJson() }))
                }
            }
        },
    )

    fun fromActions(actions: List<RuleAction>): JsonArray = JsonArray(
        actions.map { action ->
            buildJsonObject {
                put("op", JsonPrimitive(action.op))
                put("value", action.value?.let(::JsonPrimitive) ?: JsonNull)
            }
        },
    )

    private fun RuleCondition.toJson(): JsonElement = buildJsonObject {
        put("field", JsonPrimitive(field))
        put("op", JsonPrimitive(op))
        put("value", JsonPrimitive(value.trim()))
    }

    private fun JsonObject.condition(): RuleCondition? {
        val field = text("field") ?: return null
        return RuleCondition(field, text("op") ?: "contains", text("value").orEmpty())
    }

    private fun JsonObject.text(key: String): String? = (this[key] as? JsonPrimitive)?.takeUnless { it is JsonNull }?.contentOrNull
}
