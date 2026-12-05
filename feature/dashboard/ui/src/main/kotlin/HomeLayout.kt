package com.usesecuro.feature.dashboard.ui

/**
 * Home's cards in the order this person arranged the web dashboard ([layout], its widget ids;
 * `null` is Securo's default). One arrangement for both: whoever moved "Period transactions" to
 * the top, or hid the trend, on the web finds the same Home on the phone.
 *
 * Widgets the phone has no card for (goals, the plugins' widgets, …) are skipped. The phone's own
 * cards follow the web card they belong with: the shortcuts right under the summary (at the top
 * when the summary is hidden: they act now), the budgets under spending by category (at the end
 * without it). What needs attention takes the place of the first of `uncategorized` and `flagged`,
 * the two things it gathers, and is hidden with both.
 */
internal fun homeCardOrder(layout: List<String>?): List<DashBoardItemsKeys> {
    if (layout == null) return DEFAULT_HOME_ORDER
    val placed = layout.mapNotNull(WEB_WIDGETS::get).distinct()
    return buildList {
        placed.forEach { card ->
            add(card)
            PHONE_COMPANIONS[card]?.let(::add)
        }
        if (DashBoardItemsKeys.SHORTCUTS !in this) add(0, DashBoardItemsKeys.SHORTCUTS)
        if (DashBoardItemsKeys.BUDGETS !in this) add(DashBoardItemsKeys.BUDGETS)
    }
}

/**
 * The web's widget ids (`frontend/src/lib/library.ts`, `DASHBOARD_WIDGETS`) the phone draws, and
 * the card that draws each.
 */
private val WEB_WIDGETS = mapOf(
    "overview" to DashBoardItemsKeys.SUMMARY,
    "uncategorized" to DashBoardItemsKeys.ATTENTION,
    "flagged" to DashBoardItemsKeys.ATTENTION,
    "spending-by-category" to DashBoardItemsKeys.CATEGORIES,
    "balance-flow" to DashBoardItemsKeys.TREND,
    "transactions" to DashBoardItemsKeys.RECENT,
    "upcoming" to DashBoardItemsKeys.UPCOMING,
)

/** Cards only the phone has, placed right after the web card they go with. */
private val PHONE_COMPANIONS = mapOf(
    DashBoardItemsKeys.SUMMARY to DashBoardItemsKeys.SHORTCUTS,
    DashBoardItemsKeys.CATEGORIES to DashBoardItemsKeys.BUDGETS,
)

/**
 * Without a saved arrangement: the web's default order (summary, uncategorized, spending, balance
 * flow, transactions), with the phone's shortcuts and budgets, and what's coming up at the end.
 */
private val DEFAULT_HOME_ORDER = listOf(
    DashBoardItemsKeys.SUMMARY,
    DashBoardItemsKeys.SHORTCUTS,
    DashBoardItemsKeys.ATTENTION,
    DashBoardItemsKeys.CATEGORIES,
    DashBoardItemsKeys.BUDGETS,
    DashBoardItemsKeys.TREND,
    DashBoardItemsKeys.RECENT,
    DashBoardItemsKeys.UPCOMING,
)
