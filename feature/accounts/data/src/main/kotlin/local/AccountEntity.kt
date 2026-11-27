package com.usesecuro.feature.accounts.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey
import com.usesecuro.core.model.SyncState
import java.math.BigDecimal

/**
 * An account as cached on the device. Amounts are exact decimals (stored as text by
 * `SecuroTypeConverters`). Rows created offline use a [LOCAL_ID_PREFIX] id until the server
 * assigns one.
 */
@Entity(tableName = "accounts")
data class AccountEntity(
    @PrimaryKey val id: String,
    val name: String,
    val displayName: String?,
    val type: String,
    val currency: String,
    /** Opening balance (`balance` in Securo). */
    val balance: BigDecimal,
    val currentBalance: BigDecimal,
    val balancePrimary: BigDecimal?,
    val creditLimit: BigDecimal?,
    val availableCredit: BigDecimal?,
    val statementCloseDay: Int?,
    val paymentDueDay: Int?,
    /** ISO dates (`YYYY-MM-DD`). */
    val nextCloseDate: String?,
    val nextDueDate: String?,
    val minimumPayment: BigDecimal?,
    val cardBrand: String?,
    val maskedNumber: String?,
    val institutionName: String?,
    val institutionLogoUrl: String?,
    val connectionId: String?,
    val isClosed: Boolean,
    val syncState: SyncState,
    val syncError: String? = null,
    /** Securo 0.20's reserved balances (`[{name, currency, amount}]`), never part of the balance; `null` for none. */
    val reservedJson: String? = null,
    /** Securo 0.16.6: a card's own open bill on a shared credit line, in the account's currency. */
    val openBillTotal: BigDecimal? = null,
    /** A loan's contract terms (Securo 0.17) as `LoanTermsJson`; `null` for other types or none set. */
    val loanJson: String? = null,
) {
    val isLocalOnly: Boolean get() = id.startsWith(LOCAL_ID_PREFIX)

    companion object {
        const val LOCAL_ID_PREFIX = "local-"
    }
}

/** Per-user values that come with the accounts, e.g. the currency Securo converts balances to. */
@Entity(tableName = "accounts_meta")
data class AccountsMetaEntity(
    @PrimaryKey val id: Int = SINGLE_ROW,
    val primaryCurrency: String?,
) {
    companion object {
        const val SINGLE_ROW = 0
    }
}
