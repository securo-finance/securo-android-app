package com.usesecuro.feature.transactions.data.remote

import com.usesecuro.core.model.CurrencyCode
import com.usesecuro.core.model.Money
import com.usesecuro.feature.transactions.repositoryapi.LoanPartDraft
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.math.BigDecimal

class LoanPaymentDtosTest {
    private val json = Json { ignoreUnknownKeys = true }

    @Test
    fun readsSecurosBreakdown() {
        val dto = json.decodeFromString(
            LoanPaymentDto.serializer(),
            """{"payment_transaction_id":"p1","payment_amount":1500.0,"currency":"USD","payment_account_name":"Checking",
               "allocations":[{"loan_account_id":"l1","loan_name":"Mortgage","principal_amount":1100.0,"interest_amount":400.0,
               "payment_amount":1500.0,"principal_percentage":73.3,"interest_percentage":26.7,"bank_managed":false,"historical":true}],
               "principal_total":1100.0,"interest_total":400.0}""",
        )

        val payment = dto.toModel()

        val usd = CurrencyCode("USD")
        assertEquals(Money(BigDecimal("1500.00"), usd), payment.payment)
        val part = payment.parts.single()
        assertEquals(Money(BigDecimal("1100.00"), usd), part.principal)
        assertEquals(Money(BigDecimal("400.00"), usd), part.interest)
        assertTrue(part.historical)
    }

    @Test
    fun sendsTwoDecimals() {
        val body = json.encodeToString(LoanPaymentWriteDto.serializer(), listOf(LoanPartDraft("l1", BigDecimal("1100"), BigDecimal("400.5"))).toWrite())

        assertEquals("""{"allocations":[{"loan_account_id":"l1","principal_amount":1100.00,"interest_amount":400.50}]}""", body)
    }
}
