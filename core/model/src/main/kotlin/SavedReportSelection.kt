package com.usesecuro.core.model

/**
 * The Reports screen's range and interval per tab, kept across restarts like the web (Securo
 * 0.16.5). Keys and values are the reports feature's own names (tab, preset and interval enums);
 * dates are `YYYY-MM-DD`. Unknown names are ignored when read back. The user's: cleared on sign-out.
 *
 * The account filter is one for every tab: [collection] when a Securo collection was picked,
 * else [accountIds] (empty for every account).
 */
data class SavedReportSelection(
    val presets: Map<String, String> = emptyMap(),
    val intervals: Map<String, String> = emptyMap(),
    val customFrom: String? = null,
    val customTo: String? = null,
    val includeEstimate: Boolean = false,
    val accountIds: List<String> = emptyList(),
    val collection: SavedReportCollection? = null,
)

/**
 * A Securo collection as it was when picked (its members included), so its reports' saved copies
 * still open offline. Refreshed, or dropped, once the server's list is read again.
 */
data class SavedReportCollection(
    val id: String,
    val name: String,
    /** `#RRGGBB`. */
    val color: String,
    val accountIds: List<String> = emptyList(),
    val walletIds: List<String> = emptyList(),
)
