package com.usesecuro.core.ui.topbar

import androidx.compose.ui.platform.LocalDensity
import com.usesecuro.core.ui.profile.ProfileAvatarState
import com.usesecuro.core.ui.profile.LocalProfileAvatar
import com.usesecuro.core.ui.money.HideAmountsButton
import com.usesecuro.core.ui.profile.NotificationBellButton
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.PreviewLightDark
import com.usesecuro.core.designsystem.theme.SecuroTheme
import com.usesecuro.core.ui.R
import com.usesecuro.core.ui.profile.ProfileAvatarButton

/**
 * The app's top bar, used by every screen instead of Material's `TopAppBar`:
 * - a section root ([showProfile]): the profile avatar, [title], [actions], then the eye that hides
 *   amounts, Search ([showSearch]: transaction search, where it applies) and the bell. The agent is
 *   in each section's FAB menu ([com.usesecuro.core.ui.fab.SectionFabMenu]);
 * - Home ([brandLogo]): the Securo mark in place of the avatar, opening the profile the same way;
 * - a pushed screen: the back arrow ([onBack]), [title] and [actions].
 *
 * The title is one line, cut with an ellipsis.
 */
@Composable
fun SecuroTopAppBar(
    title: String,
    modifier: Modifier = Modifier,
    onBack: (() -> Unit)? = null,
    showProfile: Boolean = false,
    showSearch: Boolean = false,
    actions: @Composable RowScope.() -> Unit = {},
) {
    SecuroTopAppBar(
        title = { Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        modifier = modifier,
        onBack = onBack,
        showProfile = showProfile,
        showSearch = showSearch,
        actions = actions,
    )
}

/** [SecuroTopAppBar] with a custom title: a search field, or a title over a subtitle. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SecuroTopAppBar(
    title: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    onBack: (() -> Unit)? = null,
    showProfile: Boolean = false,
    showSearch: Boolean = false,
    brandLogo: Boolean = false,
    actions: @Composable RowScope.() -> Unit = {},
) {
    // Beside a list (an expanded window's side panel) there's no back arrow: see [LocalSidePane].
    val sidePane = LocalSidePane.current
    val navigationIcon: @Composable () -> Unit = {
        if (onBack != null && !sidePane) {
            IconButton(onClick = onBack) {
                Icon(
                    Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = stringResource(R.string.core_ui_back)
                )
            }
        } else if (showProfile && brandLogo) {
            // Home starts with the Securo mark, which opens the profile like the avatar does.
            SecuroLogoButton()
        } else if (showProfile) {
            // A section's bar starts with the avatar (on wide windows it's in the rail instead).
            ProfileAvatarButton()
        }
    }
    val allActions: @Composable RowScope.() -> Unit = {
        actions()
        if (showProfile) HideAmountsButton()
        if (showProfile && showSearch) TransactionSearchButton()
        if (showProfile) NotificationBellButton()
    }
    // A section's bar says which workspace it shows, under the title (Dashboard / Personal). Only
    // then the subtitle variant: an empty subtitle still takes its line and pushes the title above
    // the back arrow and actions.
    val workspaceName =
        LocalProfileAvatar.current?.workspaceName?.takeIf { showProfile && it.isNotBlank() }
    if (workspaceName != null) {
        TopAppBar(
            title = title,
            subtitle = {
                Text(
                    text = workspaceName,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            },
            modifier = modifier,
            navigationIcon = navigationIcon,
            actions = allActions,
            // Two lines of text: the bar grows with the font size, or large text ran into the
            // status bar.
            expandedHeight = TopAppBarDefaults.TopAppBarExpandedHeight * LocalDensity.current.fontScale.coerceAtLeast(
                1f
            ),
        )
    } else {
        TopAppBar(
            title = title,
            modifier = modifier,
            navigationIcon = navigationIcon,
            actions = allActions
        )
    }
}

/** Search in a section's bar: transaction search, from the app shell ([ProfileAvatarState.onSearch]). */
@Composable
private fun TransactionSearchButton() {
    val onSearch = LocalProfileAvatar.current?.onSearch ?: return
    IconButton(onClick = onSearch) {
        Icon(Icons.Rounded.Search, contentDescription = stringResource(R.string.core_ui_search))
    }
}

/**
 * The top bar while items are selected: close (clears the selection), the count, and [actions] on
 * them. A list embedded under another screen's bar passes `WindowInsets(0)` as [windowInsets].
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SecuroSelectionTopAppBar(
    title: String,
    onClearSelection: () -> Unit,
    modifier: Modifier = Modifier,
    windowInsets: WindowInsets = TopAppBarDefaults.windowInsets,
    actions: @Composable RowScope.() -> Unit = {},
) {
    TopAppBar(
        title = { Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        modifier = modifier,
        navigationIcon = {
            IconButton(onClick = onClearSelection) {
                Icon(
                    Icons.Rounded.Close,
                    contentDescription = stringResource(R.string.core_ui_clear_selection)
                )
            }
        },
        actions = actions,
        windowInsets = windowInsets,
    )
}

@PreviewLightDark
@Composable
private fun SectionTopAppBarPreview() {
    SecuroTheme {
        SecuroTopAppBar(title = "Budgets", showProfile = true) {
            IconButton(onClick = {}) { Icon(Icons.Rounded.Search, contentDescription = null) }
        }
    }
}

@PreviewLightDark
@Composable
private fun SectionWithWorkspaceTopAppBarPreview() {
    SecuroTheme {
        CompositionLocalProvider(
            LocalProfileAvatar provides ProfileAvatarState(
                "AS",
                workspaceName = "Personal"
            ) {}) {
            SecuroTopAppBar(title = "Dashboard", showProfile = true)
        }
    }
}

@PreviewLightDark
@Composable
private fun PushedTopAppBarPreview() {
    SecuroTheme { SecuroTopAppBar(title = "Edit transaction", onBack = {}) }
}

@PreviewLightDark
@Composable
private fun SelectionTopAppBarPreview() {
    SecuroTheme { SecuroSelectionTopAppBar(title = "3 selected", onClearSelection = {}) }
}
