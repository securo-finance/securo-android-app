package com.usesecuro.feature.agents.ui.chat

import com.usesecuro.feature.agents.repositoryapi.StepOutcome
import com.usesecuro.feature.agents.repositoryapi.ToolStep
import org.junit.Assert.assertEquals
import org.junit.Test

class ToolActivityTest {
    @Test
    fun aToolReadsAsWhatItIsAbout() {
        assertEquals(ToolActivity.BUDGETS, ToolActivity.of("securo__list_budgets"))
        assertEquals(ToolActivity.TRANSACTIONS, ToolActivity.of("list_transactions"))
        assertEquals(ToolActivity.REPORTS, ToolActivity.of("securo__get_cash_flow"))
        assertEquals(ToolActivity.KNOWLEDGE, ToolActivity.of("securo__search_knowledge_base"))
    }

    @Test
    fun theMoreSpecificWordWins() {
        assertEquals(ToolActivity.ASSETS, ToolActivity.of("securo__list_asset_transactions"))
        assertEquals(ToolActivity.RECURRING, ToolActivity.of("securo__list_recurring_transactions"))
    }

    @Test
    fun aProposalIsAProposalWhateverItIsAbout() {
        assertEquals(ToolActivity.PROPOSAL, ToolActivity.of("securo__propose_create_budget"))
    }

    @Test
    fun anotherServersToolIsNeverTrustedByName() {
        assertEquals(ToolActivity.OTHER, ToolActivity.of("github__list_accounts"))
        assertEquals(ToolActivity.OTHER, ToolActivity.of("securo__ping"))
    }

    @Test
    fun savingToMemoryIsItsOwnReceiptNotAStep() {
        val steps = listOf(ToolStep("securo__remember", StepOutcome.DONE), ToolStep("remember"), ToolStep("securo__list_goals"))

        assertEquals(listOf(ToolStep("securo__list_goals")), steps.visibleSteps())
    }
}
