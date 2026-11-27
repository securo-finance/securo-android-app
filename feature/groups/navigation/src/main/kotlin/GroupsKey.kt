package com.usesecuro.feature.groups.navigation

import androidx.navigation3.runtime.NavKey
import kotlinx.serialization.Serializable

/** Opens the split groups list. Other features navigate here with this key. */
@Serializable
data object GroupsKey : NavKey

/** Opens the full-screen search over the groups saved on the device (names and members). */
@Serializable
data object GroupSearchKey : NavKey

/** Opens one group: balances, members, spending, transactions and settlements. */
@Serializable
data class GroupDetailKey(val groupId: String) : NavKey

/** Opens the group form: a new group when [groupId] is `null`. */
@Serializable
data class GroupEditorKey(val groupId: String? = null) : NavKey

/**
 * Opens "Settle up" for [groupId]: who paid whom, how much and when. A balance row opens it with
 * its two members, [amount] (a plain decimal) and [currency]; the button with only you as the payer.
 */
@Serializable
data class SettleUpKey(
    val groupId: String,
    val fromMemberId: String? = null,
    val toMemberId: String? = null,
    val amount: String? = null,
    val currency: String? = null,
) : NavKey
