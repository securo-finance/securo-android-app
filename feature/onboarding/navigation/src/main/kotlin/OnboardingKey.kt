package com.usesecuro.feature.onboarding.navigation

import androidx.navigation3.runtime.NavKey
import kotlinx.serialization.Serializable

/** Opens the onboarding feature's start screen. Other features navigate here with this key. */
@Serializable
data object OnboardingKey : NavKey
