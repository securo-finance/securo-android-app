package com.usesecuro.feature.reports.navigation

import androidx.navigation3.runtime.NavKey
import kotlinx.serialization.Serializable

/** Opens the reports feature's start screen. Other features navigate here with this key. */
@Serializable
data object ReportsKey : NavKey

/** Securo 0.19's income & expense statement by category group, opened from the reports. */
@Serializable
data object CategoryStatementKey : NavKey
