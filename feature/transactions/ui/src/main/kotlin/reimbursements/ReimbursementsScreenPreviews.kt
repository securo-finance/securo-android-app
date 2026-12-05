package com.usesecuro.feature.transactions.ui.reimbursements

import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.PreviewLightDark
import com.usesecuro.core.designsystem.theme.LargeTextPreview
import com.usesecuro.core.designsystem.theme.SecuroTheme
import com.usesecuro.core.model.CurrencyCode
import com.usesecuro.core.model.Money
import com.usesecuro.core.model.SyncState
import com.usesecuro.feature.transactions.repositoryapi.LinkedTransaction
import com.usesecuro.feature.transactions.repositoryapi.ReimbursementAllocation
import com.usesecuro.feature.transactions.repositoryapi.Transaction
import com.usesecuro.feature.transactions.repositoryapi.TransactionReimbursements
import com.usesecuro.feature.transactions.repositoryapi.TransactionSource
import com.usesecuro.feature.transactions.repositoryapi.TransactionStatus
import com.usesecuro.feature.transactions.repositoryapi.TransactionType
import kotlinx.datetime.LocalDate
import java.math.BigDecimal

private val PreviewUsd = CurrencyCode("USD")

private val PreviewDinner = Transaction(
    id = "t-dinner",
    accountId = "acc-checking",
    accountName = "Checking",
    categoryId = "cat-food",
    categoryName = "Food & Dining",
    categoryColor = "#F59E0B",
    description = "Dinner with friends",
    categoryIcon = "utensils-crossed",
    amount = Money(BigDecimal("300.00"), PreviewUsd),
    type = TransactionType.DEBIT,
    status = TransactionStatus.POSTED,
    source = TransactionSource.MANUAL,
    date = LocalDate(2026, 11, 20),
    listDate = LocalDate(2026, 11, 20),
    notes = null,
    payeeName = null,
    amountInPrimaryCurrency = null,
    isFxEstimate = false,
    transfer = null,
    installment = null,
    attachmentCount = 0,
    isRecurring = false,
    isIgnored = false,
    excludeFromReports = false,
    isShared = false,
    categoryIsNeutral = false,
    syncState = SyncState.SYNCED,
    syncError = null,
)

private fun credit(id: String, description: String, amount: String, unallocated: String = amount) = LinkedTransaction(
    id = id,
    accountId = "acc-checking",
    description = description,
    date = PreviewPaidBackOn,
    amount = Money(BigDecimal(amount), PreviewUsd),
    type = TransactionType.CREDIT,
    unallocated = BigDecimal(unallocated),
)

private val PreviewPaidBackOn = LocalDate(2026, 11, 21)

private val PreviewNames = mapOf("acc-checking" to "Checking")

@PreviewLightDark
@LargeTextPreview
@Composable
private fun ReimbursementsScreenPreview() {
    val ana = credit("c1", "Pix from Ana", "100.00", unallocated = "0.00")
    SecuroTheme {
        ReimbursementsScreen(
            ReimbursementsUiState(
                asReimbursement = false,
                transaction = PreviewDinner,
                accountNames = PreviewNames,
                isLoading = false,
                links = TransactionReimbursements(
                    counterparts = listOf(ReimbursementAllocation("t-dinner", "c1", BigDecimal("100.00"), ana)),
                    anchors = emptyList(),
                    unallocated = BigDecimal.ZERO,
                    overAllocated = false,
                    net = BigDecimal("200.00"),
                ),
                draft = listOf(LinkRow(ana, "100", BigDecimal("100.00")), LinkRow(credit("c2", "Pix from Bruno", "100.00"), "100", BigDecimal("100.00"))),
                candidates = listOf(credit("c3", "Refund from store", "45.00")),
            ),
            ReimbursementsActions(),
            onBack = {},
        )
    }
}

@PreviewLightDark
@Composable
private fun ReimbursementsLinkAsPreview() {
    val pix = PreviewDinner.copy(id = "c2", description = "Pix from Bruno", type = TransactionType.CREDIT, amount = Money(BigDecimal("100.00"), PreviewUsd))
    val dinner = LinkedTransaction("t-dinner", "acc-checking", "Dinner with friends", LocalDate(2026, 11, 20), PreviewDinner.amount, TransactionType.DEBIT, BigDecimal.ZERO)
    SecuroTheme {
        ReimbursementsScreen(
            ReimbursementsUiState(
                asReimbursement = true,
                transaction = pix,
                accountNames = PreviewNames,
                isLoading = false,
                links = TransactionReimbursements(emptyList(), emptyList(), BigDecimal("100.00"), overAllocated = false, net = null),
                picked = PickedAnchor(dinner, "100"),
                candidates = listOf(dinner),
            ),
            ReimbursementsActions(),
            onBack = {},
        )
    }
}
