package com.usesecuro.feature.goals.navigation

import androidx.navigation3.runtime.NavKey
import kotlinx.serialization.Serializable

/** Opens the list of savings goals. Other features navigate here with this key. */
@Serializable
data object GoalsKey : NavKey

/** Opens the goal form: a new goal when [goalId] is `null`. */
@Serializable
data class GoalEditorKey(val goalId: String? = null) : NavKey
