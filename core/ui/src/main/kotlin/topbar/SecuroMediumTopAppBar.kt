package com.usesecuro.core.ui.topbar

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MediumFlexibleTopAppBar
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.TopAppBarScrollBehavior
import androidx.compose.material3.rememberTopAppBarState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.PreviewLightDark
import com.usesecuro.core.designsystem.theme.SecuroTheme
import com.usesecuro.core.ui.R

/**
 * Material 3's medium flexible top app bar, used instead of it: a back arrow over a [title] in
 * headline type and its [subtitle], on the surface color (also once scrolled). Scrolling the content (pass [scrollBehavior]'s nested scroll connection to the
 * screen) collapses it to the back arrow and [collapsedTitle] (the screen's name); the headline
 * doesn't move up into the collapsed row, as Material's would.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun SecuroMediumTopAppBar(
    title: @Composable () -> Unit,
    onBack: () -> Unit,
    scrollBehavior: TopAppBarScrollBehavior,
    modifier: Modifier = Modifier,
    subtitle: (@Composable () -> Unit)? = null,
    collapsedTitle: (@Composable () -> Unit)? = null,
) {
    // Material draws the title and subtitle twice: in headline type in the bottom row (fading out as the bar
    // collapses) and small in the top row (fading in). Each row sets its own text style, so the
    // small copies are left out by that style's size (titleLarge and labelMedium there).
    val smallTitleSize = MaterialTheme.typography.titleLarge.fontSize
    val smallSubtitleSize = MaterialTheme.typography.labelMedium.fontSize
    val surface = MaterialTheme.colorScheme.surface
    MediumFlexibleTopAppBar(
        // The collapsed row shows [collapsedTitle] (the screen's name), not a small copy of the
        // headline, so the bar still says where you are once scrolled.
        title = {
            if (LocalTextStyle.current.fontSize != smallTitleSize) title() else collapsedTitle?.invoke()
        },
        modifier = modifier,
        subtitle = subtitle?.let { content -> { if (LocalTextStyle.current.fontSize != smallSubtitleSize) content() } },
        navigationIcon = {
            IconButton(onClick = onBack) {
                Icon(
                    Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = stringResource(R.string.core_ui_back)
                )
            }
        },
        colors = TopAppBarDefaults.topAppBarColors(
            containerColor = surface,
            scrolledContainerColor = surface
        ),
        scrollBehavior = scrollBehavior,
    )
}

/** Collapses the bar as the content scrolls up and expands it again only back at the top. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun rememberCollapsingTopAppBarBehavior(): TopAppBarScrollBehavior =
    TopAppBarDefaults.exitUntilCollapsedScrollBehavior(rememberTopAppBarState())

@OptIn(ExperimentalMaterial3Api::class)
@PreviewLightDark
@Composable
private fun SecuroMediumTopAppBarPreview() {
    SecuroTheme {
        SecuroMediumTopAppBar(
            title = { Text("alex.silva@example.com") },
            subtitle = { Text("On securo.example.com") },
            onBack = {},
            scrollBehavior = rememberCollapsingTopAppBarBehavior(),
        )
    }
}
