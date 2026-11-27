package com.usesecuro.securoapp.navigation

import com.usesecuro.core.navigation.EntryProviderInstaller
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

/** Every screen's installer, from all features and the app; `MainActivity` builds its stacks from them. */
@EntryPoint
@InstallIn(SingletonComponent::class)
internal interface NavigationEntryPoint {
    fun entryInstallers(): Set<@JvmSuppressWildcards EntryProviderInstaller>

    /** What section roots ask of the floating bar (hidden while selecting). */
    fun sectionBar(): SectionBarState
}
