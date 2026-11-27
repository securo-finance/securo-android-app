package com.usesecuro.feature.imports.navigation

import androidx.navigation3.runtime.NavKey
import kotlinx.serialization.Serializable

/**
 * Opens the statement import (CSV, OFX/QFX, QIF, CAMT). From an account's detail, [accountId]
 * preselects it as the account to import into.
 */
@Serializable
data class StatementImportKey(val accountId: String? = null) : NavKey

/** Opens the list of past statement imports, each with Undo. */
@Serializable
data object ImportHistoryKey : NavKey
