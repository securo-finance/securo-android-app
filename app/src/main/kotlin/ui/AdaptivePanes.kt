package com.usesecuro.securoapp.ui

import com.usesecuro.core.ui.topbar.LocalSidePane
import androidx.compose.runtime.CompositionLocalProvider
import androidx.window.core.layout.WindowSizeClass
import androidx.compose.material3.adaptive.currentWindowAdaptiveInfoV2
import com.usesecuro.feature.settings.navigation.SettingsKey
import com.usesecuro.feature.settings.navigation.PrivacyInfoKey
import com.usesecuro.feature.settings.navigation.LicensesKey
import com.usesecuro.feature.dashboard.navigation.DashboardKey
import com.usesecuro.feature.dashboard.navigation.DashboardChartKey
import androidx.compose.material3.adaptive.ExperimentalMaterial3AdaptiveApi
import androidx.compose.material3.adaptive.navigation3.ListDetailSceneStrategy
import androidx.compose.ui.layout.LookaheadScope
import androidx.navigation3.runtime.NavEntry
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.scene.Scene
import androidx.navigation3.scene.SceneStrategy
import androidx.navigation3.scene.SceneStrategyScope
import com.usesecuro.feature.accounts.navigation.AccountDetailKey
import com.usesecuro.feature.assets.navigation.AssetDetailKey
import com.usesecuro.feature.assets.navigation.AssetsKey
import com.usesecuro.feature.groups.navigation.GroupDetailKey
import com.usesecuro.feature.groups.navigation.GroupsKey
import com.usesecuro.feature.payees.navigation.PayeeDetailKey
import com.usesecuro.feature.payees.navigation.PayeesKey
import com.usesecuro.securoapp.navigation.AccountsHubKey
import kotlin.reflect.KClass

/**
 * Lists whose items open beside them on expanded windows (tablets in landscape), and those items:
 * with a list right under a detail on the back stack, [ListDetailSceneStrategy] shows both side by
 * side. Narrower windows show one screen at a time, as before. The panes are set here, by key, so
 * the features don't know about them.
 */
@OptIn(ExperimentalMaterial3AdaptiveApi::class)
private val Panes: Map<KClass<out NavKey>, Map<String, Any>> = buildMap {
    val list = ListDetailSceneStrategy.listPane()
    val detail = ListDetailSceneStrategy.detailPane() + (DETAIL_PANE to true)
    listOf(
        // The Dashboard's full-screen chart opens beside it.
        DashboardKey::class,
        AccountsHubKey::class,
        PayeesKey::class,
        GroupsKey::class,
        AssetsKey::class,
        SettingsKey::class,
    ).forEach { put(it, list) }
    // Detail screens only: forms (transactions, budgets, categories, goals, recurring entries,
    // rules) open full screen, where they have room and the keyboard doesn't fight the panes.
    listOf(
        DashboardChartKey::class,
        AccountDetailKey::class,
        PayeeDetailKey::class,
        GroupDetailKey::class,
        AssetDetailKey::class,
        PrivacyInfoKey::class,
        LicensesKey::class,
    ).forEach { put(it, detail) }
}

/**
 * [listDetail] only while an item is open: a list on its own keeps the whole width instead of
 * sitting beside an empty pane, and closing the item (Back) gives the width back to the list.
 */
internal class ListBesideDetail<T : Any>(private val listDetail: SceneStrategy<T>) :
    SceneStrategy<T> {
    override fun SceneStrategyScope<T>.calculateScene(entries: List<NavEntry<T>>): Scene<T>? =
        if (entries.lastOrNull()?.metadata?.containsKey(DETAIL_PANE) == true) {
            with(listDetail) { calculateScene(entries) }
        } else {
            null
        }
}

/**
 * Whether [key] takes the place of the [top] screen instead of going over it: another item of the
 * same kind, picked in the list beside the open one, so Back goes to the list, not through every
 * item seen.
 */
internal fun replacesOpenDetail(top: NavKey?, key: NavKey): Boolean =
    top != null && top::class == key::class && isDetailPane(key)

/** Whether [key]'s screen opens beside a list on expanded windows. */
internal fun isDetailPane(key: NavKey): Boolean =
    Panes[key::class]?.containsKey(DETAIL_PANE) == true

/** Marks the entries [ListBesideDetail] opens beside their list. */
private const val DETAIL_PANE = "securo.detailPane"


/**
 * This entry with its pane, when [key]'s screen is a list or a detail (see [Panes]).
 *
 * Its content gets its own [LookaheadScope]: Navigation 3 moves a list between the one-pane scene
 * and the list-detail one, whose scaffold lays panes out with lookahead, and a pager or lazy list
 * that had lookahead passes there stopped re-measuring once back in the one-pane scene (no swipes or
 * scrolling after closing an item; tried on the tablet). With a scope of its own it always has them.
 */
internal fun NavEntry<NavKey>.withPane(key: NavKey): NavEntry<NavKey> {
    val pane = Panes[key::class] ?: return this
    val detail = isDetailPane(key)
    return NavEntry(key, contentKey, metadata + pane) {
        LookaheadScope {
            // An item shown beside its list: its top bar drops the back arrow.
            val twoPanes = currentWindowAdaptiveInfoV2().windowSizeClass
                .isWidthAtLeastBreakpoint(WindowSizeClass.WIDTH_DP_EXPANDED_LOWER_BOUND)
            CompositionLocalProvider(LocalSidePane provides (detail && twoPanes)) { Content() }
        }
    }
}
