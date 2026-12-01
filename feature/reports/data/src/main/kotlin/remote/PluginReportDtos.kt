package com.usesecuro.feature.reports.data.remote

import com.usesecuro.feature.reports.repositoryapi.ChartSeries
import com.usesecuro.feature.reports.repositoryapi.Flow
import com.usesecuro.feature.reports.repositoryapi.Part
import com.usesecuro.feature.reports.repositoryapi.PluginReport
import com.usesecuro.feature.reports.repositoryapi.PluginReportInfo
import com.usesecuro.feature.reports.repositoryapi.PluginReportRow
import com.usesecuro.feature.reports.repositoryapi.ProgressItem
import com.usesecuro.feature.reports.repositoryapi.ReportBlock
import com.usesecuro.feature.reports.repositoryapi.Step
import com.usesecuro.feature.reports.repositoryapi.TableColumn
import com.usesecuro.feature.reports.repositoryapi.ValueFormat
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull

@Serializable
internal data class InstalledPluginDto(
    @SerialName("plugin_id") val pluginId: String,
    val name: Map<String, String> = emptyMap(),
    val reports: List<PluginReportDefinitionDto> = emptyList(),
)

@Serializable
internal data class PluginReportDefinitionDto(
    val key: String,
    val name: Map<String, String> = emptyMap(),
    val description: Map<String, String>? = null,
)

@Serializable
internal data class PluginReportDto(
    val key: String,
    val code: Boolean = false,
    val chart: String? = null,
    val currency: String,
    val rows: List<PluginReportRowDto> = emptyList(),
    val total: Double = 0.0,
    val view: JsonObject? = null,
)

@Serializable
internal data class PluginReportRowDto(val key: String, val label: String? = null, val value: Double, val color: String? = null)

/** A plugin's names come per language: the user's, else English, else whichever it has. */
internal fun Map<String, String>.inLanguage(language: String): String? =
    get(language) ?: get(language.substringBefore('-')) ?: get(ENGLISH) ?: values.firstOrNull()

internal fun List<InstalledPluginDto>.reports(language: String): List<PluginReportInfo> = flatMap { plugin ->
    val pluginName = plugin.name.inLanguage(language) ?: plugin.pluginId
    plugin.reports.map { report ->
        PluginReportInfo(
            pluginId = plugin.pluginId,
            pluginName = pluginName,
            key = report.key,
            name = report.name.inLanguage(language) ?: report.key,
            description = report.description?.inLanguage(language),
        )
    }
}

internal fun PluginReportDto.toModel(): PluginReport {
    val view = view
    return PluginReport(
        currency = (view?.get("currency") as? JsonPrimitive)?.contentOrNull ?: currency,
        chart = chart,
        rows = rows.map { PluginReportRow(it.key, it.label, it.value, it.color) },
        total = total,
        blocks = (view?.get("blocks") as? JsonArray).orEmpty().mapNotNull { (it as? JsonObject)?.toBlock() },
    )
}

/**
 * A view block as the app draws it. Securo checked the view already; what can't be read here is
 * left out rather than shown wrong, and a kind the app doesn't draw says so.
 */
internal fun JsonObject.toBlock(): ReportBlock? {
    val title = text("title")
    return when (val type = text("type")) {
        "kpi" -> ReportBlock.Kpi(
            title = title,
            label = text("label") ?: return null,
            value = number("value"),
            format = format("format", ValueFormat.CURRENCY),
            delta = number("delta"),
            deltaFormat = format("delta_format", format("format", ValueFormat.CURRENCY)),
            riseIsGood = text("delta_good") != "down",
            hint = text("hint"),
        )

        "chart" -> {
            val x = array("x").map { it.label() }
            ReportBlock.Chart(
                title = title,
                chart = text("chart") ?: "line",
                x = x,
                xFormat = text("x_format") ?: "text",
                series = array("series").mapNotNull { series ->
                    val obj = series as? JsonObject ?: return@mapNotNull null
                    ChartSeries(obj.text("name").orEmpty(), obj.array("values").map { (it as? JsonPrimitive)?.doubleOrNull }, obj.text("color"))
                },
                format = format("format", ValueFormat.CURRENCY),
                colors = array("colors").map { (it as? JsonPrimitive)?.contentOrNull },
            )
        }

        "progress" -> ReportBlock.Progress(
            title = title,
            items = array("items").mapNotNull { item ->
                val obj = item as? JsonObject ?: return@mapNotNull null
                ProgressItem(obj.text("label").orEmpty(), obj.number("value") ?: 0.0, obj.number("target") ?: return@mapNotNull null, obj.text("color"), obj.text("hint"))
            },
            format = format("format", ValueFormat.CURRENCY),
            overIsBad = text("over_is") != "good",
        )

        "table" -> {
            val columns = array("columns").mapNotNull { column ->
                val obj = column as? JsonObject ?: return@mapNotNull null
                TableColumn(obj.text("key") ?: return@mapNotNull null, obj.text("label").orEmpty(), obj.format("format", ValueFormat.TEXT), obj.flag("total"))
            }
            ReportBlock.Table(
                title = title,
                columns = columns,
                rows = array("rows").mapNotNull { row -> (row as? JsonObject)?.mapValues { (_, value) -> (value as? JsonPrimitive)?.takeUnless { it is JsonNull }?.contentOrNull } },
            )
        }

        "waterfall" -> ReportBlock.Waterfall(
            title = title,
            steps = array("steps").mapNotNull { step ->
                val obj = step as? JsonObject ?: return@mapNotNull null
                Step(obj.text("label").orEmpty(), obj.number("value") ?: 0.0, obj.flag("total"))
            },
            format = format("format", ValueFormat.CURRENCY),
        )

        "treemap" -> ReportBlock.Parts(title, array("items").mapNotNull { (it as? JsonObject)?.toPart() }, format("format", ValueFormat.CURRENCY))

        "sankey" -> {
            val nodes = array("nodes").map { it.label() }
            ReportBlock.Flows(
                title = title,
                flows = array("links").mapNotNull { link ->
                    val obj = link as? JsonObject ?: return@mapNotNull null
                    val from = nodes.getOrNull(obj.int("source") ?: return@mapNotNull null) ?: return@mapNotNull null
                    val to = nodes.getOrNull(obj.int("target") ?: return@mapNotNull null) ?: return@mapNotNull null
                    Flow(from, to, obj.number("value") ?: return@mapNotNull null)
                },
                format = format("format", ValueFormat.CURRENCY),
            )
        }

        "text" -> ReportBlock.Text(title, text("text").orEmpty())
        null -> null
        else -> ReportBlock.Unsupported(title, type)
    }
}

private fun JsonObject.toPart(): Part =
    Part(text("name").orEmpty(), number("value"), text("color"), array("children").mapNotNull { (it as? JsonObject)?.toPart() })

private fun JsonObject.text(key: String): String? = (get(key) as? JsonPrimitive)?.takeUnless { it is JsonNull }?.contentOrNull

private fun JsonObject.number(key: String): Double? = (get(key) as? JsonPrimitive)?.doubleOrNull

private fun JsonObject.int(key: String): Int? = (get(key) as? JsonPrimitive)?.intOrNull

private fun JsonObject.flag(key: String): Boolean = (get(key) as? JsonPrimitive)?.booleanOrNull == true

private fun JsonObject.array(key: String): List<JsonElement> = (get(key) as? JsonArray).orEmpty()

private fun JsonObject.format(key: String, default: ValueFormat): ValueFormat =
    when (text(key)) {
        "currency" -> ValueFormat.CURRENCY
        "number" -> ValueFormat.NUMBER
        "percent" -> ValueFormat.PERCENT
        "text" -> ValueFormat.TEXT
        "date" -> ValueFormat.DATE
        else -> default
    }

private fun JsonElement.label(): String = (this as? JsonPrimitive)?.contentOrNull.orEmpty()

private const val ENGLISH = "en"
