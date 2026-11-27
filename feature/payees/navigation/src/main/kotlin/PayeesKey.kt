package com.usesecuro.feature.payees.navigation

import androidx.navigation3.runtime.NavKey
import kotlinx.serialization.Serializable

/** Opens the payees list. Other features navigate here with this key. */
@Serializable
data object PayeesKey : NavKey

/** Opens one payee: its totals, contact details and recent transactions. */
@Serializable
data class PayeeDetailKey(val payeeId: String) : NavKey

/** Opens the payee form: a new payee when [payeeId] is `null`. */
@Serializable
data class PayeeEditorKey(val payeeId: String? = null) : NavKey

/** Opens the full-screen search over the payees saved on the device. */
@Serializable
data object PayeeSearchKey : NavKey
