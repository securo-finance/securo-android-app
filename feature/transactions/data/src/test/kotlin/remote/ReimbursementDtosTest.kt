package com.usesecuro.feature.transactions.data.remote

import com.usesecuro.core.model.CurrencyCode
import com.usesecuro.core.model.Money
import com.usesecuro.feature.transactions.repositoryapi.ReimbursementDraft
import com.usesecuro.feature.transactions.repositoryapi.TransactionType
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.math.BigDecimal

class ReimbursementDtosTest {
    private val json = Json { ignoreUnknownKeys = true }

    private fun row(extra: String) = json.decodeFromString(
        TransactionDto.serializer(),
        """{"id":"t1","account_id":"a1","amount":300.0,"currency":"USD","date":"2026-11-20","type":"debit"$extra}""",
    ).toEntity()

    @Test
    fun aSecuro024RowCarriesItsLink() {
        val anchor = row(""","reimbursement_role":"anchor","reimbursement_net":200.0,"reimbursement_unallocated":null""")

        assertEquals("anchor", anchor.reimbursementRole)
        assertEquals(BigDecimal("200.00"), anchor.reimbursementNet)
        assertTrue(anchor.serverLinksReimbursements)
    }

    @Test
    fun anUnlinkedRowOfSecuro024StillSaysItCanBeLinked() {
        val plain = row(""","reimbursement_role":null,"reimbursement_net":null""")

        assertNull(plain.reimbursementRole)
        assertTrue(plain.serverLinksReimbursements)
    }

    @Test
    fun anOlderServerSendsNoRole() {
        val old = row("")

        assertNull(old.reimbursementRole)
        assertFalse(old.serverLinksReimbursements)
    }

    @Test
    fun readsALinksSides() {
        val links = json.decodeFromString(
            TransactionReimbursementsDto.serializer(),
            """{"transaction_id":"t1","counterparts":[{"id":"x","anchor_id":"t1","counterpart_id":"c1","amount":100.0,
               "created_at":"2026-11-21T10:00:00Z","transaction":{"id":"c1","account_id":"a1","description":"Pix from Ana",
               "date":"2026-11-21","amount":100.0,"currency":"USD","type":"credit","unallocated":0.0}}],
               "anchors":[],"unallocated":0.0,"over_allocated":false,"net_amount":200.0}""",
        ).toModel()

        val counterpart = links.counterparts.single()
        assertEquals(BigDecimal("100.00"), counterpart.amount)
        assertEquals(Money(BigDecimal("100.00"), CurrencyCode("USD")), counterpart.transaction.amount)
        assertEquals(TransactionType.CREDIT, counterpart.transaction.type)
        assertEquals(BigDecimal("200.00"), links.net)
    }

    @Test
    fun sendsEveryAllocationInCents() {
        val body = json.encodeToString(
            ReimbursementAllocationsDto.serializer(),
            listOf(ReimbursementDraft("c1", BigDecimal("100")), ReimbursementDraft("c2", BigDecimal("50.5"))).toWrite(),
        )

        assertEquals("""{"allocations":[{"counterpart_id":"c1","amount":100.00},{"counterpart_id":"c2","amount":50.50}]}""", body)
    }
}
