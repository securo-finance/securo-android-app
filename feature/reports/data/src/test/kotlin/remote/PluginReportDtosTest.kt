package com.usesecuro.feature.reports.data.remote

import com.usesecuro.feature.reports.repositoryapi.Flow
import com.usesecuro.feature.reports.repositoryapi.ReportBlock
import com.usesecuro.feature.reports.repositoryapi.ValueFormat
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PluginReportDtosTest {

    private val json = Json { ignoreUnknownKeys = true }

    @Test
    fun installedPluginsListTheirReportsInTheUsersLanguage() {
        val plugins = json.decodeFromString(
            ListSerializer(InstalledPluginDto.serializer()),
            """
            [{"plugin_id": "acme/costs", "name": {"en": "Costs", "es": "Gastos"}, "enabled": true,
              "reports": [{"key": "fixed", "name": {"en": "Fixed costs"}, "description": {"es": "Mensuales"}}]},
             {"plugin_id": "acme/none", "name": {"en": "No reports"}}]
            """,
        )

        val reports = plugins.reports("es-ES")

        assertEquals(1, reports.size)
        assertEquals("Gastos", reports[0].pluginName)
        assertEquals("Fixed costs", reports[0].name)
        assertEquals("Mensuales", reports[0].description)
        assertEquals("acme/costs", reports[0].pluginId)
    }

    @Test
    fun aCodeReportReadsItsBlocksAndSkipsWhatItCannot() {
        val report = json.decodeFromString(
            PluginReportDto.serializer(),
            """
            {"key": "fixed", "code": true, "currency": "USD",
             "view": {"currency": "EUR", "blocks": [
               {"type": "kpi", "label": "Total", "value": 10.5, "delta": -2, "delta_format": "percent", "delta_good": "down"},
               {"type": "chart", "chart": "donut", "x": ["A", "B"], "series": [{"name": "S", "values": [1, null]}]},
               {"type": "table", "columns": [{"key": "n", "label": "Name"}, {"key": "v", "label": "Value", "format": "currency", "total": true}],
                "rows": [{"n": "x", "v": 3}, {"n": null, "v": 4}]},
               {"type": "sankey", "nodes": ["Income", "Rent"], "links": [{"source": 0, "target": 1, "value": 5}, {"source": 0, "target": 9, "value": 1}]},
               {"type": "progress", "items": [{"label": "No target", "value": 1}], "over_is": "good"},
               {"type": "heatmap", "title": "Days"},
               {"title": "No type"},
               {"type": "kpi"}
             ]}}
            """,
        ).toModel()

        assertEquals("EUR", report.currency)
        assertEquals(6, report.blocks.size)
        val kpi = report.blocks[0] as ReportBlock.Kpi
        assertEquals(ValueFormat.PERCENT, kpi.deltaFormat)
        assertFalse(kpi.riseIsGood)
        val chart = report.blocks[1] as ReportBlock.Chart
        assertTrue(chart.isPie)
        assertNull(chart.series[0].values[1])
        val table = report.blocks[2] as ReportBlock.Table
        assertTrue(table.columns[1].total)
        assertNull(table.rows[1]["n"])
        assertEquals(listOf(Flow("Income", "Rent", 5.0)), (report.blocks[3] as ReportBlock.Flows).flows)
        val progress = report.blocks[4] as ReportBlock.Progress
        assertTrue(progress.items.isEmpty())
        assertFalse(progress.overIsBad)
        assertEquals("heatmap", (report.blocks[5] as ReportBlock.Unsupported).type)
    }

    @Test
    fun aQueryReportKeepsItsRowsAndTotal() {
        val report = json.decodeFromString(
            PluginReportDto.serializer(),
            """{"key": "top", "chart": "bar", "currency": "USD", "rows": [{"key": "none", "value": 4}], "total": 4}""",
        ).toModel()

        assertEquals("USD", report.currency)
        assertNull(report.rows.single().label)
        assertEquals(4.0, report.total, 0.0)
        assertTrue(report.blocks.isEmpty())
    }
}
