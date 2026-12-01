package com.usesecuro.feature.reports.repositoryapi

import kotlinx.datetime.LocalDate

/** A report an installed plugin adds to the library (Securo 0.21, ADR 0028). */
data class PluginReportInfo(
    /** `owner/name`. */
    val pluginId: String,
    val pluginName: String,
    val key: String,
    val name: String,
    val description: String?,
)

/**
 * A plugin's report over a period: a query report as [rows] Securo added up (with their [total]),
 * or a code report as the [blocks] the plugin computed.
 */
data class PluginReport(
    val currency: String,
    /** How a query report is meant to be drawn (`bar`, `line`, `area`, `pie`, `table`). */
    val chart: String?,
    val rows: List<PluginReportRow>,
    val total: Double,
    val blocks: List<ReportBlock>,
)

data class PluginReportRow(
    val key: String,
    /** `null` for the rows Securo names itself: `none` (no category or payee) and `other`. */
    val label: String?,
    val value: Double,
    /** `#RRGGBB`. */
    val color: String?,
)

/** How a block's numbers read: an amount in the report's currency, a plain number, a percentage… */
enum class ValueFormat { CURRENCY, NUMBER, PERCENT, TEXT, DATE }

/** One piece of a code report's view, drawn with the app's own components. */
sealed interface ReportBlock {
    val title: String?

    /** One figure, and its change. */
    data class Kpi(
        override val title: String?,
        val label: String,
        val value: Double?,
        val format: ValueFormat,
        val delta: Double?,
        val deltaFormat: ValueFormat,
        /** A rise is good news (income) or bad (spending). */
        val riseIsGood: Boolean,
        val hint: String?,
    ) : ReportBlock

    /** Series over an axis; a pie or donut shows one series as parts of a whole. */
    data class Chart(
        override val title: String?,
        val chart: String,
        val x: List<String>,
        val xFormat: String,
        val series: List<ChartSeries>,
        val format: ValueFormat,
        val colors: List<String?>,
    ) : ReportBlock {
        val isPie: Boolean get() = chart == "pie" || chart == "donut"
    }

    data class Progress(override val title: String?, val items: List<ProgressItem>, val format: ValueFormat, val overIsBad: Boolean) : ReportBlock

    data class Table(override val title: String?, val columns: List<TableColumn>, val rows: List<Map<String, String?>>) : ReportBlock

    /** Steps from a start to an end: changes, and totals. */
    data class Waterfall(override val title: String?, val steps: List<Step>, val format: ValueFormat) : ReportBlock

    /** Parts of a whole, each possibly made of smaller parts. */
    data class Parts(override val title: String?, val items: List<Part>, val format: ValueFormat) : ReportBlock

    /** Flows between named nodes. */
    data class Flows(override val title: String?, val flows: List<Flow>, val format: ValueFormat) : ReportBlock

    data class Text(override val title: String?, val text: String) : ReportBlock

    /** A block the app doesn't draw (a heatmap): the web shows it. */
    data class Unsupported(override val title: String?, val type: String) : ReportBlock
}

data class ChartSeries(val name: String, val values: List<Double?>, val color: String?)

data class ProgressItem(val label: String, val value: Double, val target: Double, val color: String?, val hint: String?)

data class TableColumn(val key: String, val label: String, val format: ValueFormat, val total: Boolean)

data class Step(val label: String, val value: Double, val isTotal: Boolean)

data class Part(val name: String, val value: Double?, val color: String?, val children: List<Part>)

data class Flow(val from: String, val to: String, val value: Double)

/** Plugin reports need the server to allow plugins (and a plugin that adds one). */
sealed interface PluginReportResult {
    data class Success(val report: PluginReport) : PluginReportResult

    data class Failure(val error: ReportsError, val detail: String? = null) : PluginReportResult
}

/** The period a plugin report covers, as Securo takes it. */
data class PluginReportPeriod(val start: LocalDate, val end: LocalDate, val accountIds: Set<String> = emptySet())
