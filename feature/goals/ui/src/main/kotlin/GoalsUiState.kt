package com.usesecuro.feature.goals.ui

import com.usesecuro.feature.goals.repositoryapi.Goal
import com.usesecuro.feature.goals.repositoryapi.GoalStatus
import com.usesecuro.feature.goals.repositoryapi.GoalsError

/** The web's status tabs; [ALL] includes archived goals. */
internal enum class GoalFilter(val status: GoalStatus?) {
    ACTIVE(GoalStatus.ACTIVE),
    COMPLETED(GoalStatus.COMPLETED),
    PAUSED(GoalStatus.PAUSED),
    ARCHIVED(GoalStatus.ARCHIVED),
    ALL(null),
}

internal data class GoalsUiState(
    val filter: GoalFilter = GoalFilter.ACTIVE,
    /** `null` until the cache is read. */
    val goals: List<Goal>? = null,
    val isRefreshing: Boolean = false,
    val error: GoalsError? = null,
)

internal fun List<Goal>.filteredBy(filter: GoalFilter): List<Goal> = if (filter.status == null) this else filter { it.status == filter.status }

/** What a goal's actions offer, like the web's row buttons. */
internal enum class GoalAction { PAUSE, RESUME, COMPLETE, ARCHIVE, UNARCHIVE, EDIT, DELETE }

internal fun Goal.actions(): List<GoalAction> = buildList {
    when (status) {
        GoalStatus.ACTIVE -> {
            add(GoalAction.PAUSE)
            add(GoalAction.COMPLETE)
            add(GoalAction.ARCHIVE)
        }
        GoalStatus.PAUSED -> {
            add(GoalAction.RESUME)
            add(GoalAction.COMPLETE)
            add(GoalAction.ARCHIVE)
        }
        GoalStatus.COMPLETED -> {
            add(GoalAction.UNARCHIVE)
            add(GoalAction.ARCHIVE)
        }
        GoalStatus.ARCHIVED -> add(GoalAction.UNARCHIVE)
    }
    add(GoalAction.EDIT)
    add(GoalAction.DELETE)
}

/** The status an action moves to; `null` for edit and delete. */
internal val GoalAction.status: GoalStatus?
    get() = when (this) {
        GoalAction.PAUSE -> GoalStatus.PAUSED
        GoalAction.RESUME, GoalAction.UNARCHIVE -> GoalStatus.ACTIVE
        GoalAction.COMPLETE -> GoalStatus.COMPLETED
        GoalAction.ARCHIVE -> GoalStatus.ARCHIVED
        GoalAction.EDIT, GoalAction.DELETE -> null
    }
