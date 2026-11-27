package com.usesecuro.feature.rules.ui

import com.usesecuro.feature.rules.repositoryapi.AmountCondition
import com.usesecuro.feature.rules.repositoryapi.MatchConditions
import com.usesecuro.feature.rules.repositoryapi.MatchingNodes
import com.usesecuro.feature.rules.testing.FakeMatchingRepository.Companion.matchRule
import com.usesecuro.feature.rules.ui.matching.editor.MatchForm
import com.usesecuro.feature.rules.ui.matching.editor.words
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MatchingUiTest {

    @Test
    fun aNewTransferRulePairsLegsLikeTheWeb() {
        val form = MatchForm.blank(MatchingNodes.TRANSFER)
        val conditions = form.copy(name = "Mine").toConditions(MatchingNodes.TRANSFER)

        assertEquals("both", form.trigger)
        assertTrue(conditions.differentAccount)
        assertTrue(conditions.closestDate)
        assertTrue(conditions.uniqueCandidate)
        assertEquals(2, conditions.beforeDays)
        assertEquals(2, conditions.afterDays)
        assertEquals("exact", conditions.amount?.match)
    }

    @Test
    fun anEditKeepsWhatTheFormDoesntShow() {
        val shipped = matchRule(
            "same_account_exact",
            node = MatchingNodes.RECURRING,
            conditions = MatchConditions(sameAccount = true, amount = AmountCondition("partial", minRatio = "0.1", maxRatio = "0.9"), beforeDays = 3, afterDays = 5),
        )
        val conditions = MatchForm.of(shipped).copy(afterDays = "8").toConditions(MatchingNodes.RECURRING)

        assertTrue(conditions.sameAccount)
        assertEquals("0.1", conditions.amount?.minRatio)
        assertEquals(8, conditions.afterDays)
    }

    @Test
    fun anApproximateLinkNeedsASingleCandidate() {
        val form = MatchForm(name = "x", outcome = "link", amountMatch = "tolerance")

        assertTrue(form.unsafeLink)
        assertFalse(form.isValid(creating = true))
        assertTrue(form.copy(uniqueCandidate = true).isValid(creating = true))
        assertTrue(form.copy(outcome = "suggest").isValid(creating = true))
    }

    @Test
    fun rejectsWhatSecuroWouldRefuse() {
        val valid = MatchForm(name = "x")
        assertTrue(valid.isValid(creating = true))
        assertFalse(valid.copy(name = " ").isValid(creating = true))
        assertTrue(valid.copy(name = "").isValid(creating = false))
        assertFalse(valid.copy(beforeDays = "400").isValid(creating = true))
        assertFalse(valid.copy(similarity = "1.5").isValid(creating = true))
        assertFalse(valid.copy(amountMin = "50", amountMax = "10").isValid(creating = true))
        assertFalse(valid.copy(currencies = "USD, EURO").isValid(creating = true))
        assertFalse(valid.copy(amountMatch = "set", maxInvoices = "9").isValid(creating = true))
        assertEquals(listOf("UBER", "99 POP"), words(" UBER, ,99 POP "))
    }
}
