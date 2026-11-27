package com.usesecuro.feature.accounts.navigation

import androidx.navigation3.runtime.NavKey
import kotlinx.serialization.Serializable

/** Opens the accounts list. Other features navigate here with this key. */
@Serializable
data object AccountsKey : NavKey

/** Opens one account. */
@Serializable
data class AccountDetailKey(val accountId: String) : NavKey

/** Opens the create (`accountId == null`) or edit form. */
@Serializable
data class AccountEditorKey(val accountId: String? = null) : NavKey

/** Records what the lender says is owed on a loan (Securo 0.20). */
@Serializable
data class LoanBalanceKey(val accountId: String) : NavKey
