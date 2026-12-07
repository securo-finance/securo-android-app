package com.usesecuro.feature.agents.data.remote

import com.usesecuro.core.model.Money
import com.usesecuro.feature.agents.repositoryapi.AnswerCard
import com.usesecuro.feature.agents.repositoryapi.ProposalKind
import com.usesecuro.feature.agents.repositoryapi.ProposalSummary
import com.usesecuro.feature.agents.repositoryapi.TransferLeg
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ProposalRequestsTest {
    private val json = Json { ignoreUnknownKeys = true }

    private fun data(text: String): JsonObject = json.parseToJsonElement(text).jsonObject

    private fun calls(kind: ProposalKind, text: String): List<ProposalCall> =
        (ProposalRequests.plan(kind, data(text)) as ProposalPlan.Calls).calls

    @Test
    fun aPayeeRuleIsTheWebsRule() {
        val call = calls(
            ProposalKind.CREATE_PAYEE_RULE,
            """{"kind":"create_payee_rule","proposed":{"match_pattern":"UBER","category_id":"c1"}}""",
        ).single()

        assertEquals(ProposalCall("POST", "api/rules", call.body), call)
        assertEquals(
            """{"name":"Rule: UBER","conditions_op":"and","conditions":[{"field":"description","op":"contains","value":"UBER"}],""" +
                """"actions":[{"op":"set_category","value":"c1"}],"priority":10,"is_active":true}""",
            call.body.toString(),
        )
    }

    @Test
    fun aTransactionSplitBetweenCategoriesHasNoSingleCategory() {
        val call = calls(
            ProposalKind.CREATE_TRANSACTION,
            """{"kind":"create_transaction","proposed":{"description":"Market","amount":"120.50","type":"expense",
              "category_id":"c1","category_lines":{"share_type":"exact","lines":[
              {"category_id":"c1","amount":"100.50"},{"category_id":"c2","amount":20}]}}}""",
        ).single()

        assertEquals(
            """{"description":"Market","type":"expense","amount":120.50,""" +
                """"category_lines":{"share_type":"exact","lines":[{"category_id":"c1","amount":100.50},{"category_id":"c2","amount":20}]}}""",
            call.body.toString(),
        )
    }

    @Test
    fun anAssetsNewValueIsItsOwnRequest() {
        val result = calls(
            ProposalKind.UPDATE_ASSET,
            """{"kind":"update_asset","target":{"id":"a1"},"regenerate_growth":true,
              "changes":{"name":"Car","group_name":"Vehicles","value_entry":{"amount":"30000","date":"2026-12-01"}}}""",
        )

        assertEquals(listOf("api/assets/a1?regenerate_growth=true", "api/assets/a1/values"), result.map { it.path })
        assertEquals("""{"name":"Car"}""", result[0].body.toString())
        assertEquals("""{"amount":30000,"date":"2026-12-01"}""", result[1].body.toString())
    }

    @Test
    fun aRecurringBillIsDeactivatedUnlessDeleted() {
        val deactivate = calls(
            ProposalKind.CANCEL_RECURRING_TRANSACTION,
            """{"kind":"cancel_recurring_transaction","target":{"id":"r1"},"mode":"deactivate"}""",
        ).single()
        val delete = calls(
            ProposalKind.CANCEL_RECURRING_TRANSACTION,
            """{"kind":"cancel_recurring_transaction","target":{"id":"r1"},"mode":"delete"}""",
        ).single()

        assertEquals(ProposalCall("PATCH", "api/recurring-transactions/r1", data("""{"is_active":false}""")), deactivate)
        assertEquals(ProposalCall("DELETE", "api/recurring-transactions/r1"), delete)
    }

    @Test
    fun aTakenNameOrAMissingIdSendsNothing() {
        assertEquals(
            ProposalPlan.NameTaken("Food"),
            ProposalRequests.plan(
                ProposalKind.CREATE_CATEGORY,
                data("""{"kind":"create_category","proposed":{"name":"Food"},"name_collision":{"name":"Food"}}"""),
            ),
        )
        assertEquals(ProposalPlan.Invalid, ProposalRequests.plan(ProposalKind.DELETE_RULE, data("""{"kind":"delete_rule"}""")))
    }

    @Test
    fun theKeyIgnoresTheOrderOfTheFields() {
        // The database keeps the result with its keys in an order of its own.
        val streamed = data("""{"kind":"create_goal","proposed":{"name":"Trip","target_amount":5000}}""")
        val stored = data("""{"proposed":{"target_amount":5000,"name":"Trip"},"kind":"create_goal"}""")

        assertEquals(AnswerCards.keyOf(streamed), AnswerCards.keyOf(stored))
        assertNotEquals(AnswerCards.keyOf(streamed), AnswerCards.keyOf(data("""{"kind":"create_goal","proposed":{"name":"Car"}}""")))
    }

    @Test
    fun aRefusedProposalIsAnErrorCardAndOtherToolsShowNone() {
        assertEquals(
            AnswerCard.ProposalError("Unknown category"),
            AnswerCards.of("propose_categorize", data("""{"error":"Unknown category"}"""), json),
        )
        assertNull(AnswerCards.of("list_transactions", data("""{"items":[]}"""), json))
        assertNull(AnswerCards.of("list_transactions", data("""{"error":"timeout"}"""), json))
    }

    @Test
    fun aTransferReadsFromTheDebitSide() {
        val summary = AnswerCards.summaryOf(
            ProposalKind.LINK_TRANSFER,
            data(
                """{"kind":"link_transfer","transaction_ids":["t1","t2"],"legs":[
                  {"type":"credit","account_name":"Savings","amount":"500","currency":"BRL","date":"2026-12-05"},
                  {"type":"debit","account_name":"Checking","amount":"500","currency":"brl","date":"2026-12-05"}]}""",
            ),
        )

        assertEquals(
            ProposalSummary.Transfer(
                from = TransferLeg("Checking", Money.of("500.00", "BRL"), "2026-12-05"),
                to = TransferLeg("Savings", Money.of("500.00", "BRL"), "2026-12-05"),
            ),
            summary,
        )
    }
}
