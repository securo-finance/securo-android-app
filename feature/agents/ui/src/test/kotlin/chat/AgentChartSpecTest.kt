package com.usesecuro.feature.agents.ui.chat

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AgentChartSpecTest {

    @Test
    fun readsSeveralSeriesLikeTheWeb() {
        val spec = decodeAgentChart(
            """
            {"type":"line","title":"Income vs expenses","currency":"brl",
             "data":[{"x":"Jan","income":3000,"expense":1800},{"x":"Feb","income":"3100.5"}],
             "series":[{"key":"income","name":"Income","color":"#10B981"},{"key":"expense","name":"Expense"}]}
            """.trimIndent(),
        )!!

        assertEquals(AgentChartSpec.Kind.LINE, spec.kind)
        assertEquals("Income vs expenses", spec.title)
        assertEquals("BRL", spec.currency)
        assertEquals(listOf("Jan", "Feb"), spec.labels)
        assertEquals(
            listOf(
                AgentChartSpec.Series("Income", "#10B981", listOf(3000.0, 3100.5)),
                AgentChartSpec.Series("Expense", null, listOf(1800.0, null)),
            ),
            spec.series,
        )
    }

    @Test
    fun withoutSeriesTheValuesAreY() {
        val spec = decodeAgentChart("""{"type":"bar","data":[{"x":"Food","y":500},{"x":"Rent","y":1200}]}""")!!

        assertEquals(listOf(AgentChartSpec.Series(null, null, listOf(500.0, 1200.0))), spec.series)
        assertNull(spec.currency)
    }

    @Test
    fun aPieHasOneSliceNamePerValue() {
        val spec = decodeAgentChart("""{"type":"pie","data":[{"name":"Food","value":500},{"x":"Rent","y":1200},{"value":3}]}""")!!

        assertEquals(listOf("Food", "Rent", "3"), spec.labels)
        assertEquals(listOf(500.0, 1200.0, 3.0), spec.series.single().values)
    }

    @Test
    fun aChartWithoutDataSaysSo() {
        assertTrue(decodeAgentChart("""{"type":"area","data":[]}""")!!.isEmpty)
    }

    @Test
    fun whatTheChatCantDrawShowsAsCode() {
        assertNull(decodeAgentChart("""{"type":"radar","data":[]}"""))
        assertNull(decodeAgentChart("""{"type":"bar","""))
        assertNull(decodeAgentChart("[1,2]"))
    }

    @Test
    fun anInvalidCurrencyIsDropped() {
        assertNull(decodeAgentChart("""{"type":"bar","currency":"reais","data":[{"x":"a","y":1}]}""")!!.currency)
    }
}
