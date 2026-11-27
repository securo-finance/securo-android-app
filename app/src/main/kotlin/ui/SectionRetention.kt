package com.usesecuro.securoapp.ui

import androidx.activity.compose.LocalActivity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.lifecycle.HasDefaultViewModelProviderFactory
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.viewmodel.CreationExtras
import androidx.lifecycle.viewmodel.compose.LocalViewModelStoreOwner
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation3.runtime.NavEntryDecorator
import androidx.navigation3.runtime.NavKey

/** The ViewModels of the section screens, kept for as long as the main app is open (rotation included). */
internal class SectionViewModels : ViewModel() {
    val store = ViewModelStore()

    override fun onCleared() = store.clear()
}

/**
 * Keeps section screens alive while the user switches sections.
 *
 * Switching sections swaps the back stack shown by `NavDisplay`, which treats the other section's
 * screens as closed: their ViewModels and saved state would be dropped, and coming back would
 * reload data, call the server and replay animations. For the screens in [retainedKeys] (section
 * roots and their modules), this decorator provides a ViewModel store and a saved-state holder
 * owned by the main app instead, so they come back exactly as they were. Other screens (forms,
 * details) keep the normal per-entry lifetime.
 */
@Composable
internal fun rememberSectionRetention(
    retainedKeys: Set<NavKey>,
    parent: ViewModelStoreOwner = checkNotNull(LocalViewModelStoreOwner.current) { "No ViewModelStoreOwner for the sections" },
    sections: SectionViewModels = viewModel(viewModelStoreOwner = parent, key = SECTIONS_STORE_KEY),
): NavEntryDecorator<NavKey> {
    val activity = LocalActivity.current
    DisposableEffect(sections) {
        onDispose {
            // Leaving the main app (sign out, lock): drop the screens. A rotation keeps them.
            if (activity?.isChangingConfigurations != true) sections.store.clear()
        }
    }
    val owner = remember(parent, sections) { RetainedOwner(parent, sections.store) }
    val stateHolder = rememberSaveableStateHolder()
    val contentKeys = remember(retainedKeys) { retainedKeys.map { it.toString() }.toSet() }
    return remember(owner, stateHolder, contentKeys) {
        NavEntryDecorator(
            decorate = { entry ->
                if (entry.contentKey.toString() in contentKeys) {
                    CompositionLocalProvider(LocalViewModelStoreOwner provides owner) {
                        stateHolder.SaveableStateProvider(entry.contentKey) { entry.Content() }
                    }
                } else {
                    entry.Content()
                }
            },
        )
    }
}

/** A store owned by the main app, with the activity's (Hilt) ViewModel factory. */
private class RetainedOwner(
    private val parent: ViewModelStoreOwner,
    override val viewModelStore: ViewModelStore,
) : ViewModelStoreOwner, HasDefaultViewModelProviderFactory {
    override val defaultViewModelProviderFactory: ViewModelProvider.Factory
        get() = (parent as HasDefaultViewModelProviderFactory).defaultViewModelProviderFactory

    override val defaultViewModelCreationExtras: CreationExtras
        get() = (parent as HasDefaultViewModelProviderFactory).defaultViewModelCreationExtras
}

private const val SECTIONS_STORE_KEY = "securo.sections"
