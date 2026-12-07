package com.usesecuro.feature.agents.ui.chat

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull

/**
 * A chart the agent drew in its answer: a fenced `securo-chart` block holding JSON, the same one
 * the web turns into a figure. Line, bar and area charts have one label per point and one or
 * more series; a pie has one label and one value per slice, in its only series.
 */
internal data class AgentChartSpec(
    val kind: Kind,
    val title: String?,
    val subtitle: String?,
    /** ISO 4217 code when the values are amounts. */
    val currency: String?,
    val labels: List<String>,
    val series: List<Series>,
) {
    enum class Kind { LINE, BAR, AREA, PIE }

    /** [color] is the agent's own hex color, if it gave one; [values] has one entry per label. */
    data class Series(val name: String?, val color: String?, val values: List<Double?>)

    val isEmpty: Boolean get() = labels.isEmpty() || series.all { s -> s.values.all { it == null } }
}

/**
 * The chart in [raw], or null when it is not one the chat can draw (then the block shows as code,
 * like the web does). Parses JSON: callers run it off the main thread.
 */
// off-main: only called inside AgentChartBlock's withContext(Dispatchers.Default).
internal fun decodeAgentChart(raw: String): AgentChartSpec? {
    val root = runCatching { Json.parseToJsonElement(raw) }.getOrNull() as? JsonObject ?: return null
    val kind = when (root.text("type")?.lowercase()) {
        "line" -> AgentChartSpec.Kind.LINE
        "bar" -> AgentChartSpec.Kind.BAR
        "area" -> AgentChartSpec.Kind.AREA
        "pie" -> AgentChartSpec.Kind.PIE
        else -> return null
    }
    val points = (root["data"] as? JsonArray).orEmpty().mapNotNull { it as? JsonObject }.take(MAX_POINTS)
    val currency = root.text("currency")?.uppercase()?.takeIf { CURRENCY.matches(it) }
    val title = root.text("title")?.takeIf(String::isNotBlank)
    val subtitle = root.text("subtitle")?.takeIf(String::isNotBlank)
    if (kind == AgentChartSpec.Kind.PIE) {
        val slices = points.mapIndexed { i, point ->
            val name = point.text("name") ?: point.text("x") ?: point.text("label") ?: "${i + 1}"
            name to (point.number("value") ?: point.number("y"))
        }
        return AgentChartSpec(
            kind = kind,
            title = title,
            subtitle = subtitle,
            currency = currency,
            labels = slices.map { it.first },
            series = listOf(AgentChartSpec.Series(name = null, color = null, values = slices.map { it.second })),
        )
    }
    val declared = (root["series"] as? JsonArray).orEmpty().mapNotNull { it as? JsonObject }
        .mapNotNull { s -> s.text("key")?.let { key -> Triple(key, s.text("name"), s.text("color")) } }
        .take(MAX_SERIES)
    val keys = declared.ifEmpty { listOf(Triple(DEFAULT_KEY, null, null)) }
    return AgentChartSpec(
        kind = kind,
        title = title,
        subtitle = subtitle,
        currency = currency,
        labels = points.map { it.text("x").orEmpty() },
        series = keys.map { (key, name, color) ->
            AgentChartSpec.Series(name = name ?: key.takeIf { declared.isNotEmpty() }, color = color, values = points.map { it.number(key) })
        },
    )
}

private fun JsonObject.text(key: String): String? = (this[key] as? JsonPrimitive)?.contentOrNull

/** A number, also when the agent wrote it as text ("1200.50"). */
private fun JsonObject.number(key: String): Double? {
    val value: JsonElement = this[key] ?: return null
    return (value as? JsonPrimitive)?.let { it.doubleOrNull ?: it.contentOrNull?.toDoubleOrNull() }?.takeIf(Double::isFinite)
}

private const val DEFAULT_KEY = "y"

/** More than this is not readable on a phone; the web's figure has the same width problem. */
private const val MAX_POINTS = 60
private const val MAX_SERIES = 6
private val CURRENCY = Regex("^[A-Z]{3}$")
