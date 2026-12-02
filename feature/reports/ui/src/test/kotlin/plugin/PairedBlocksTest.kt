package com.usesecuro.feature.reports.ui.plugin

import com.usesecuro.feature.reports.repositoryapi.ReportBlock
import com.usesecuro.feature.reports.repositoryapi.ValueFormat
import org.junit.Assert.assertEquals
import org.junit.Test

class PairedBlocksTest {
    private fun kpi(title: String) = ReportBlock.Kpi(
        title = title,
        label = title,
        value = 1.0,
        format = ValueFormat.NUMBER,
        delta = null,
        deltaFormat = ValueFormat.NUMBER,
        riseIsGood = true,
        hint = null,
    )
    private fun text(title: String) = ReportBlock.Text(title = title, text = "")

    @Test
    fun figuresGoTwoToALineInTheReportsOrder() {
        val blocks = listOf(kpi("a"), kpi("b"), kpi("c"), kpi("d"), text("table"), kpi("e"))

        assertEquals(
            listOf(listOf("a", "b"), listOf("c", "d"), listOf("table"), listOf("e")),
            pairedBlocks(blocks).map { line -> line.map { it.title } },
        )
    }

    @Test
    fun aLoneFigureBeforeAnotherBlockKeepsItsPlace() {
        val blocks = listOf(kpi("a"), text("chart"), kpi("b"), kpi("c"))

        assertEquals(
            listOf(listOf("a"), listOf("chart"), listOf("b", "c")),
            pairedBlocks(blocks).map { line -> line.map { it.title } },
        )
    }
}
