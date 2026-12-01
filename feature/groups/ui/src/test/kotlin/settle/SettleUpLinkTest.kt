package com.usesecuro.feature.groups.ui.settle

import com.usesecuro.core.model.SyncState
import com.usesecuro.feature.transactions.repositoryapi.TransactionType
import com.usesecuro.feature.transactions.repositoryapi.TransferInfo
import com.usesecuro.feature.transactions.testing.FakeTransactionsRepository.Companion.transaction
import org.junit.Assert.assertEquals
import org.junit.Test

class SettleUpLinkTest {

    private val onPhone = listOf(
        transaction(id = "in", type = TransactionType.CREDIT),
        transaction(id = "out", type = TransactionType.DEBIT),
        // Not on the server yet: nothing to point at.
        transaction(id = "new", type = TransactionType.CREDIT).copy(syncState = SyncState.PENDING_CREATE),
        // A transfer moves your own money; it isn't a payment.
        transaction(id = "move", type = TransactionType.CREDIT).copy(transfer = TransferInfo("pair", "other", "Savings")),
    ).toLinkable()

    @Test
    fun paidBackLinksYourCreditsAndPayingLinksYourDebits() {
        val currency = onPhone.first().amount.currency.value
        assertEquals(listOf("in"), onPhone.fitting(asReceiver = true, currency = currency).map { it.id })
        assertEquals(listOf("out"), onPhone.fitting(asReceiver = false, currency = currency).map { it.id })
    }

    @Test
    fun onlyInTheSettlementsCurrency() {
        assertEquals(emptyList<LinkableTransaction>(), onPhone.fitting(asReceiver = true, currency = "XYZ"))
    }
}
