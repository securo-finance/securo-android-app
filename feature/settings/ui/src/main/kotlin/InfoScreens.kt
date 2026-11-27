package com.usesecuro.feature.settings.ui

import com.usesecuro.core.designsystem.theme.dims
import com.usesecuro.core.ui.topbar.SecuroTopAppBar
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import com.usesecuro.core.designsystem.theme.SecuroTheme

/** Spec section 8, PRIVACY-3: in-app statement matching the "no data collected" Play listing. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun PrivacyInfoScreen(onBack: () -> Unit, modifier: Modifier = Modifier) {
    val dims = MaterialTheme.dims
    Scaffold(
        modifier = modifier,
        topBar = {
            SecuroTopAppBar(title = stringResource(R.string.feature_settings_ui_privacy_info), onBack = onBack)
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(dims.spacing.l),
            verticalArrangement = Arrangement.spacedBy(dims.spacing.l),
        ) {
            listOf(
                R.string.feature_settings_ui_privacy_point_server,
                R.string.feature_settings_ui_privacy_point_tracking,
                R.string.feature_settings_ui_privacy_point_device,
                R.string.feature_settings_ui_privacy_point_signout,
                R.string.feature_settings_ui_privacy_point_banks,
            ).forEach { point ->
                Text(stringResource(point), style = MaterialTheme.typography.bodyLarge)
            }
        }
    }
}

/** Hosts the licenses list the app generates at build time (AboutLibraries), passed in as [content]. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LicensesScreen(
    onBack: () -> Unit,
    content: @Composable (Modifier) -> Unit,
    modifier: Modifier = Modifier,
) {
    Scaffold(
        modifier = modifier,
        topBar = {
            SecuroTopAppBar(title = stringResource(R.string.feature_settings_ui_licenses), onBack = onBack)
        },
    ) { padding -> content(Modifier.padding(padding).fillMaxSize()) }
}

@Preview(showBackground = true)
@Composable
private fun PrivacyInfoScreenPreview() {
    SecuroTheme { PrivacyInfoScreen(onBack = {}) }
}
