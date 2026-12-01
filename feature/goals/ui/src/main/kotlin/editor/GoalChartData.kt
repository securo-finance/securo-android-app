package com.usesecuro.feature.goals.ui.editor

import androidx.compose.runtime.Immutable
import com.usesecuro.feature.goals.repositoryapi.Goal
import com.usesecuro.feature.goals.repositoryapi.GoalHistoryNote
import kotlinx.datetime.LocalDate
import java.math.BigDecimal
import java.math.MathContext

/**
 * The goal chart's weeks, like the web's: what the goal had ([actual], up to [today]), and from
 * [today] a straight line to the target by its date ([projected]); `null` where a line has no point.
 */
@Immutable
internal data class GoalChartData(
    val dates: List<LocalDate>,
    val actual: List<BigDecimal?>,
    val projected: List<BigDecimal?>,
) {
    /** A line from today to the target, not just today's dot. */
    val projects: Boolean get() = projected.count { it != null } > 1
}

/** `null` when there is too little for a chart (fewer than two weeks). */
internal fun goalChart(goal: Goal, history: List<Pair<LocalDate, BigDecimal>>, today: LocalDate): GoalChartData? {
    val past = history.filter { it.first <= today }.sortedBy { it.first }
    val target = goal.targetDate?.takeIf { it > today }
    val start = past.firstOrNull()?.first ?: today
    val end = target ?: today
    val dates = buildList {
        var day = start
        while (day < end) {
            add(day)
            day = LocalDate.fromEpochDays(day.toEpochDays() + DAYS_PER_WEEK)
        }
        add(end)
        if (today !in this) add(today)
    }.distinct().sorted()
    if (dates.size < 2) return null
    val current = goal.current.amount
    // Still to save and time left: a line; else just where the goal stands today.
    val rising = target != null && current < goal.target.amount
    val span = target?.let { (it.toEpochDays() - today.toEpochDays()).toBigDecimal() }
    return GoalChartData(
        dates = dates,
        actual = dates.map { day ->
            when {
                day > today -> null
                day == today -> current
                else -> past.lastOrNull { it.first <= day }?.second
            }
        },
        projected = dates.map { day ->
            when {
                day == today -> current
                rising && day > today && span != null -> {
                    val elapsed = (day.toEpochDays() - today.toEpochDays()).toBigDecimal()
                    current + (goal.target.amount - current).multiply(elapsed.divide(span, MathContext.DECIMAL64))
                }

                else -> null
            }
        },
    )
}

private const val DAYS_PER_WEEK = 7

/** The chart while it loads, once loaded (with why there's no history, if so), or when it couldn't. */
internal sealed interface GoalChartState {
    data object Loading : GoalChartState

    data class Loaded(val data: GoalChartData?, val note: GoalHistoryNote?) : GoalChartState

    /** The history didn't load; [data] is the forecast from the current amount alone. */
    data class Failed(val data: GoalChartData?) : GoalChartState
}
