package com.usesecuro.feature.reports.ui

import com.usesecuro.core.model.SavedReportSelection
import com.usesecuro.feature.reports.repositoryapi.ReportInterval
import kotlinx.datetime.LocalDate

/**
 * What is kept across restarts: each tab's preset and interval, the custom range, the estimate
 * switch and the account filter.
 */
internal fun ReportSelection.toSaved(): SavedReportSelection {
    val (accountIds, collection) = filter.toSaved()
    return SavedReportSelection(
        presets = presets.entries.associate { (tab, preset) -> tab.name to preset.name },
        intervals = intervals.entries.associate { (tab, interval) -> tab.name to interval.name },
        customFrom = customFrom?.toString(),
        customTo = customTo?.toString(),
        includeEstimate = includeEstimate,
        accountIds = accountIds,
        collection = collection,
    )
}

/**
 * This selection with [saved]'s choices. A name this version doesn't know, a preset or interval a
 * tab doesn't offer, or a custom range that can't be read keeps the tab's default. Picked accounts
 * not among [knownAccountIds] are dropped (see [filterFrom]).
 */
internal fun ReportSelection.restoredFrom(saved: SavedReportSelection, knownAccountIds: Set<String>? = null): ReportSelection {
    val from = saved.customFrom?.toDateOrNull()
    val to = saved.customTo?.toDateOrNull()
    val hasCustom = from != null && to != null && from <= to
    return copy(
        presets = presets.mapValues { (tab, default) ->
            RangePreset.entries.firstOrNull { it.name == saved.presets[tab.name] }
                ?.takeIf { it in RangePreset.forTab(tab) && (it != RangePreset.CUSTOM || hasCustom) }
                ?: default
        },
        intervals = intervals.mapValues { (tab, default) ->
            ReportInterval.entries.firstOrNull { it.name == saved.intervals[tab.name] }?.takeIf { it in intervalsFor(tab.type) } ?: default
        },
        customFrom = if (hasCustom) from else customFrom,
        customTo = if (hasCustom) to else customTo,
        includeEstimate = saved.includeEstimate,
        filter = filterFrom(saved, knownAccountIds),
    )
}

private fun String.toDateOrNull(): LocalDate? = try {
    LocalDate.parse(this)
} catch (_: IllegalArgumentException) {
    null
}
