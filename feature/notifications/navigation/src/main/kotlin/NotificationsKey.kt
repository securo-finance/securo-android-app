package com.usesecuro.feature.notifications.navigation

import androidx.navigation3.runtime.NavKey
import kotlinx.serialization.Serializable

/** Opens the notifications list, from the bell in the section top bars. */
@Serializable
data object NotificationsKey : NavKey

/** Opens the notification settings: which kinds show, in the active workspace. */
@Serializable
data object NotificationSettingsKey : NavKey
