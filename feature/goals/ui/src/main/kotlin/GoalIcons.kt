package com.usesecuro.feature.goals.ui

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BeachAccess
import androidx.compose.material.icons.rounded.CardGiftcard
import androidx.compose.material.icons.rounded.ChildCare
import androidx.compose.material.icons.rounded.DirectionsCar
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FitnessCenter
import androidx.compose.material.icons.rounded.Flight
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Laptop
import androidx.compose.material.icons.rounded.Pets
import androidx.compose.material.icons.rounded.Savings
import androidx.compose.material.icons.rounded.School
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Smartphone
import androidx.compose.material.icons.rounded.TrackChanges
import androidx.compose.material.icons.rounded.Work
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector

/**
 * The goal icons the app offers, by the lucide name Securo stores (the web draws lucide icons).
 * Unknown names show the target, like the web.
 */
internal val GoalIcons: List<Pair<String, ImageVector>> = listOf(
    "target" to Icons.Rounded.TrackChanges,
    "piggy-bank" to Icons.Rounded.Savings,
    "plane" to Icons.Rounded.Flight,
    "house" to Icons.Rounded.Home,
    "car" to Icons.Rounded.DirectionsCar,
    "graduation-cap" to Icons.Rounded.School,
    "heart" to Icons.Rounded.Favorite,
    "gift" to Icons.Rounded.CardGiftcard,
    "briefcase" to Icons.Rounded.Work,
    "shield" to Icons.Rounded.Shield,
    "umbrella" to Icons.Rounded.BeachAccess,
    "baby" to Icons.Rounded.ChildCare,
    "laptop" to Icons.Rounded.Laptop,
    "smartphone" to Icons.Rounded.Smartphone,
    "dumbbell" to Icons.Rounded.FitnessCenter,
    "paw-print" to Icons.Rounded.Pets,
)

private val IconByName = GoalIcons.toMap() + ("home" to Icons.Rounded.Home)

internal fun goalIcon(name: String?): ImageVector =
    name?.let(IconByName::get) ?: Icons.Rounded.TrackChanges

/** What a screen reader says for each icon ("Piggy bank"), in the app's language. */
internal fun goalIconLabel(name: String): Int = when (name) {
    "target" -> R.string.feature_goals_ui_icon_target
    "piggy-bank" -> R.string.feature_goals_ui_icon_piggy_bank
    "plane" -> R.string.feature_goals_ui_icon_plane
    "house" -> R.string.feature_goals_ui_icon_house
    "car" -> R.string.feature_goals_ui_icon_car
    "graduation-cap" -> R.string.feature_goals_ui_icon_graduation_cap
    "heart" -> R.string.feature_goals_ui_icon_heart
    "gift" -> R.string.feature_goals_ui_icon_gift
    "briefcase" -> R.string.feature_goals_ui_icon_briefcase
    "shield" -> R.string.feature_goals_ui_icon_shield
    "umbrella" -> R.string.feature_goals_ui_icon_umbrella
    "baby" -> R.string.feature_goals_ui_icon_baby
    "laptop" -> R.string.feature_goals_ui_icon_laptop
    "smartphone" -> R.string.feature_goals_ui_icon_smartphone
    "dumbbell" -> R.string.feature_goals_ui_icon_dumbbell
    "paw-print" -> R.string.feature_goals_ui_icon_paw_print
    else -> R.string.feature_goals_ui_icon_target
}

internal const val DEFAULT_GOAL_ICON = "target"
internal const val DEFAULT_GOAL_COLOR = "#3B82F6"

/** The web's color presets. */
internal val GoalColors =
    listOf("#3B82F6", "#10B981", "#F59E0B", "#EF4444", "#8B5CF6", "#EC4899", "#06B6D4", "#F97316")

/** The web's blue for goals past 60% and for "completed" and "on track". */
internal val GoalBlue = Color(0xFF3B82F6)
