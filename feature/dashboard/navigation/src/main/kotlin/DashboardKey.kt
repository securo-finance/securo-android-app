package com.usesecuro.feature.dashboard.navigation

import androidx.navigation3.runtime.NavKey
import kotlinx.serialization.Serializable

/** Opens the dashboard feature's start screen. Other features navigate here with this key. */
@Serializable
data object DashboardKey : NavKey

/**
 * Opens "Spending by category" full screen for [month] (ISO date of its first day): the donut, its
 * legend and the transactions of the slice picked: [slice] (an index into the month's categories)
 * when opened from a slice tapped in the Dashboard's card, else none. The other charts stay in
 * their cards.
 */
@Serializable
data class DashboardChartKey(val month: String, val slice: Int? = null) : NavKey
