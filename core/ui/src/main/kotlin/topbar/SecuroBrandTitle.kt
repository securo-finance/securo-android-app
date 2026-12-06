package com.usesecuro.core.ui.topbar

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.PreviewLightDark
import com.usesecuro.core.designsystem.R as DesignR
import com.usesecuro.core.designsystem.theme.SecuroTheme
import com.usesecuro.core.designsystem.theme.dims
import com.usesecuro.core.ui.R

/**
 * The title of the app's home screen: the Securo mark in the workspace color beside the bold
 * name, as the web app's sidebar shows it above its dashboard link.
 *
 * Home is where the app opens and returns, so it carries the brand instead of a third label for
 * the same place (the bar already says Home and the tab Dashboard). TalkBack hears [screenTitle]
 * as the screen's heading, so the screen still has its name.
 */
@Composable
fun SecuroBrandTitle(screenTitle: String, modifier: Modifier = Modifier) {
    val dims = MaterialTheme.dims
    Row(
        modifier = modifier.clearAndSetSemantics {
            contentDescription = screenTitle
            heading()
        },
        horizontalArrangement = Arrangement.spacedBy(dims.spacing.s),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            painterResource(DesignR.drawable.core_designsystem_securo_logo),
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.width(dims.icon.large).aspectRatio(SECURO_MARK_ASPECT),
        )
        Text(
            text = stringResource(R.string.core_ui_brand_name),
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** The Securo mark's width ÷ height (the logo drawable's viewport, 58 × 44). */
internal const val SECURO_MARK_ASPECT = 58f / 44f

@PreviewLightDark
@Composable
private fun HomeTopAppBarPreview() {
    SecuroTheme {
        SecuroTopAppBar(title = { SecuroBrandTitle(screenTitle = "Dashboard") }, showProfile = true)
    }
}
