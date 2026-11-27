package com.usesecuro.securoapp.navigation

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import javax.inject.Inject
import javax.inject.Singleton

/**
 * What a section root asks of the floating section bar: [hiddenBySelection] while it is in a
 * selection mode (selected transactions), whose own top bar then holds the actions, so the bar
 * would only cover the rows being picked. The Accounts hub sets it; the shell reads it.
 */
@Singleton
internal class SectionBarState @Inject constructor() {
    var hiddenBySelection by mutableStateOf(false)
}
