package com.usesecuro.feature.accounts.repositoryapi

import com.usesecuro.core.model.CurrencyCode
import com.usesecuro.core.model.DateRange
import kotlinx.coroutines.flow.Flow

/**
 * Bridge to the accounts feature. This feature's UI and other features only see this interface;
 * the implementation lives in `:feature:accounts:repository`.
 *
 * Offline-first (spec section 6): reads come from the encrypted local database; [create],
 * [update] and [delete] apply locally at once and reach the server on the next sync. Closing and
 * reopening, summaries and bills need the server.
 */
interface AccountsRepository {
    /** Open and closed accounts, without ones waiting to be deleted. */
    fun observeAccounts(): Flow<List<Account>>

    fun observeAccount(id: String): Flow<Account?>

    /** The user's primary currency, in which Securo converts foreign balances. */
    val primaryCurrency: Flow<CurrencyCode?>

    /** Pushes local changes, then pulls the server's accounts. */
    suspend fun refresh(): AccountsResult<Unit>

    /** Returns the new account's id (a local one until the server assigns its own). */
    suspend fun create(draft: AccountDraft): String

    suspend fun update(id: String, draft: AccountDraft)

    suspend fun delete(id: String)

    /** Drops a refused local change and takes the server's version again. */
    suspend fun discardLocalChanges(id: String)

    suspend fun close(id: String): AccountsResult<Unit>

    suspend fun reopen(id: String): AccountsResult<Unit>

    suspend fun summary(id: String, range: DateRange): AccountsResult<AccountSummary>

    /** Credit card bills, newest due date first. */
    suspend fun bills(id: String): AccountsResult<List<CreditCardBill>>

    /** A loan's schedule (Securo 0.17), read online. */
    suspend fun loanSchedule(id: String): AccountsResult<LoanSchedule>

    /**
     * Securo 0.20: records what the lender says is owed on a loan. Online; the server turns the gap
     * into one transaction on the loan, and the account and transactions are fetched again.
     */
    suspend fun adjustLoanBalance(
        id: String,
        input: LoanBalanceInput
    ): AccountsResult<LoanBalanceAdjustment>
}
