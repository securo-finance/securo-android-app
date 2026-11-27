package com.usesecuro.feature.recurring.navigation

import androidx.navigation3.runtime.NavKey
import kotlinx.serialization.Serializable

/** Opens the list of recurring transactions. Other features navigate here with this key. */
@Serializable
data object RecurringKey : NavKey

/** Opens the recurring form: a new rule when [recurringId] is `null`. */
@Serializable
data class RecurringEditorKey(val recurringId: String? = null) : NavKey
