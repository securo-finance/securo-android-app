package com.usesecuro.feature.auth.navigation

import androidx.navigation3.runtime.NavKey
import kotlinx.serialization.Serializable

/** Opens the auth feature's start screen. Other features navigate here with this key. */
@Serializable
data object AuthKey : NavKey
