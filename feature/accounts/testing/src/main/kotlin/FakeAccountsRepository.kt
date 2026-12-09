package com.usesecuro.feature.accounts.testing

import com.usesecuro.feature.accounts.repositoryapi.LoanBalanceInput
import com.usesecuro.feature.accounts.repositoryapi.LoanBalanceAdjustment
import com.usesecuro.feature.accounts.repositoryapi.AccountsError
import com.usesecuro.feature.accounts.repositoryapi.LoanSchedule
import com.usesecuro.core.model.CurrencyCode
import com.usesecuro.core.model.DateRange
import com.usesecuro.core.model.Money
import com.usesecuro.core.model.SyncState
import com.usesecuro.feature.accounts.repositoryapi.Account
import com.usesecuro.feature.accounts.repositoryapi.AccountDraft
import com.usesecuro.feature.accounts.repositoryapi.AccountSummary
import com.usesecuro.feature.accounts.repositoryapi.AccountType
import com.usesecuro.feature.accounts.repositoryapi.AccountsRepository
import com.usesecuro.feature.accounts.repositoryapi.AccountsResult
import com.usesecuro.feature.accounts.repositoryapi.CreditCardBill
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import java.math.BigDecimal

/** Test double for [AccountsRepository]: an in-memory list plus scripted server answers. */
class FakeAccountsRepository : AccountsRepository {

    val accounts = MutableStateFlow<List<Account>>(emptyList())
    override val primaryCurrency = MutableStateFlow<CurrencyCode?>(CurrencyCode("USD"))

    var nextRefreshResult: AccountsResult<Unit> = AccountsResult.Success(Unit)
    var nextServerActionResult: AccountsResult<Unit> = AccountsResult.Success(Unit)
    var nextSummaryResult: AccountsResult<AccountSummary>? = null
    var nextBillsResult: AccountsResult<List<CreditCardBill>> = AccountsResult.Success(emptyList())

    val created = mutableListOf<AccountDraft>()
    val updated = mutableListOf<Pair<String, AccountDraft>>()
    val deleted = mutableListOf<String>()
    var refreshCount = 0
        private set

    override fun observeAccounts(): Flow<List<Account>> = accounts

    override fun observeAccount(id: String): Flow<Account?> =
        accounts.map { list -> list.firstOrNull { it.id == id } }

    override suspend fun refresh(): AccountsResult<Unit> {
        refreshCount++
        return nextRefreshResult
    }

    override suspend fun create(draft: AccountDraft): String {
        created += draft
        val id = "local-${created.size}"
        accounts.value = accounts.value + account(
            id = id,
            name = draft.name,
            type = draft.type,
            syncState = SyncState.PENDING_CREATE
        )
        return id
    }

    override suspend fun update(id: String, draft: AccountDraft) {
        updated += id to draft
    }

    override suspend fun delete(id: String) {
        deleted += id
        accounts.value = accounts.value.filterNot { it.id == id }
    }

    override suspend fun discardLocalChanges(id: String) = Unit

    override suspend fun close(id: String): AccountsResult<Unit> = nextServerActionResult.also {
        if (it is AccountsResult.Success) edit(id) { copy(isClosed = true) }
    }

    override suspend fun reopen(id: String): AccountsResult<Unit> = nextServerActionResult.also {
        if (it is AccountsResult.Success) edit(id) { copy(isClosed = false) }
    }

    override suspend fun summary(id: String, range: DateRange): AccountsResult<AccountSummary> =
        nextSummaryResult ?: AccountsResult.Success(
            AccountSummary(range, usd("0"), usd("0"), usd("0"), usd("0"), usd("0"), usd("0")),
        )

    override suspend fun bills(id: String): AccountsResult<List<CreditCardBill>> = nextBillsResult

    var loanScheduleResult: AccountsResult<LoanSchedule> =
        AccountsResult.Failure(AccountsError.OFFLINE)

    override suspend fun loanSchedule(id: String): AccountsResult<LoanSchedule> = loanScheduleResult

    val loanBalances = mutableListOf<Pair<String, LoanBalanceInput>>()
    var loanBalanceResult: AccountsResult<LoanBalanceAdjustment> = AccountsResult.Success(
        LoanBalanceAdjustment(
            Money(BigDecimal("10.00"), CurrencyCode("USD")),
            Money(BigDecimal("1000.00"), CurrencyCode("USD")),
        ),
    )

    override suspend fun adjustLoanBalance(
        id: String,
        input: LoanBalanceInput,
    ): AccountsResult<LoanBalanceAdjustment> {
        loanBalances += id to input
        return loanBalanceResult
    }

    private fun edit(id: String, change: Account.() -> Account) {
        accounts.value = accounts.value.map { if (it.id == id) it.change() else it }
    }

    companion object {
        fun usd(amount: String) = Money(BigDecimal(amount).setScale(Money.SCALE), CurrencyCode("USD"))

        /** Builds an account with sensible defaults for tests. */
        fun account(
            id: String = "acc-1",
            name: String = "Checking",
            type: AccountType = AccountType.CHECKING,
            balance: String = "100.00",
            isBankConnected: Boolean = false,
            isClosed: Boolean = false,
            institutionName: String? = null,
            syncState: SyncState = SyncState.SYNCED,
            connectionId: String? = null,
        ) = Account(
            id = id,
            name = name,
            type = type,
            currency = CurrencyCode("USD"),
            currentBalance = usd(balance),
            balanceInPrimaryCurrency = null,
            openingBalance = usd("0"),
            institutionName = institutionName,
            institutionLogoUrl = null,
            maskedNumber = null,
            isBankConnected = isBankConnected,
            isClosed = isClosed,
            creditCard = null,
            syncState = syncState,
            syncError = null,
            connectionId = connectionId,
        )
    }
}
