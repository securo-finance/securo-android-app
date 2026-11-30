package com.usesecuro.feature.assets.ui.performance

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.tooling.preview.PreviewLightDark
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.usesecuro.core.designsystem.component.ShimmerLines
import com.usesecuro.core.designsystem.theme.SecuroTheme
import com.usesecuro.core.designsystem.theme.contentWidth
import com.usesecuro.core.designsystem.theme.dims
import com.usesecuro.core.ui.form.SecuroFilledTextField
import com.usesecuro.core.ui.R as CoreUiR
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import com.usesecuro.core.ui.form.rememberAutoFocus
import com.usesecuro.core.ui.topbar.SecuroTopAppBar
import com.usesecuro.feature.assets.repositoryapi.Benchmark
import com.usesecuro.feature.assets.ui.R
import com.usesecuro.feature.assets.ui.messageRes

@Composable
internal fun BenchmarkSearchRoute(onDone: () -> Unit, modifier: Modifier = Modifier, viewModel: BenchmarkSearchViewModel = hiltViewModel()) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    BenchmarkSearchScreen(
        uiState = uiState,
        onQueryChange = viewModel::onQueryChange,
        onPick = {
            viewModel.pick(it)
            onDone()
        },
        onBack = onDone,
        modifier = modifier,
    )
}

/** Compare: find an index, ETF, stock or crypto by name or symbol; a tap adds it to the Performance tab. */
@Composable
internal fun BenchmarkSearchScreen(
    uiState: BenchmarkSearchUiState,
    onQueryChange: (String) -> Unit,
    onPick: (Benchmark) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val dims = MaterialTheme.dims
    // Open on arrival, to type at once; the search icon opens it again once closed.
    var searchOpen by rememberSaveable { mutableStateOf(true) }
    Scaffold(
        modifier = modifier,
        topBar = {
            if (searchOpen) {
                SecuroTopAppBar(
                    title = {
                        SecuroFilledTextField(
                            value = uiState.query,
                            onValueChange = onQueryChange,
                            placeholder = { Text(stringResource(R.string.feature_assets_ui_performance_search), maxLines = 1) },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                            colors = TextFieldDefaults.colors(
                                focusedContainerColor = Color.Transparent,
                                unfocusedContainerColor = Color.Transparent,
                                focusedIndicatorColor = Color.Transparent,
                                unfocusedIndicatorColor = Color.Transparent,
                            ),
                            modifier = Modifier.fillMaxWidth().focusRequester(rememberAutoFocus()),
                        )
                    },
                    onBack = onBack,
                    actions = {
                        IconButton(onClick = {
                            onQueryChange("")
                            searchOpen = false
                        }) {
                            Icon(Icons.Rounded.Close, contentDescription = stringResource(CoreUiR.string.core_ui_clear))
                        }
                    },
                )
            } else {
                SecuroTopAppBar(
                    title = stringResource(R.string.feature_assets_ui_performance_compare),
                    onBack = onBack,
                    actions = {
                        IconButton(onClick = { searchOpen = true }) {
                            Icon(Icons.Rounded.Search, contentDescription = stringResource(CoreUiR.string.core_ui_search))
                        }
                    },
                )
            }
        },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).imePadding()) {
            Column(
                Modifier.contentWidth().padding(dims.spacing.l),
                verticalArrangement = Arrangement.spacedBy(dims.spacing.s),
            ) {
                val note = when {
                    !uiState.isActive -> stringResource(R.string.feature_assets_ui_performance_search_hint)
                    uiState.error != null -> stringResource(uiState.error.messageRes)
                    !uiState.isSearching && uiState.matches.isEmpty() -> stringResource(R.string.feature_assets_ui_performance_no_results)
                    else -> null
                }
                note?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                if (uiState.isSearching) ShimmerLines(Modifier.fillMaxWidth())
            }
            LazyColumn(Modifier.fillMaxSize()) {
                items(count = uiState.matches.size, key = { uiState.matches[it].key }) { index ->
                    val match = uiState.matches[index]
                    val chosen = match.key.lowercase() in uiState.chosen
                    Column(
                        Modifier.contentWidth().fillMaxWidth()
                            .clickable(enabled = !chosen) { onPick(match) }
                            .padding(horizontal = dims.spacing.l, vertical = dims.spacing.m),
                    ) {
                        Text(match.name, style = MaterialTheme.typography.bodyLarge)
                        Text(
                            listOfNotNull(match.symbol, match.exchange).joinToString(" · "),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}

@PreviewLightDark
@Composable
private fun BenchmarkSearchScreenPreview() {
    SecuroTheme {
        Surface {
            BenchmarkSearchScreen(
                BenchmarkSearchUiState(query = "s&p", matches = listOf(Benchmark("yahoo", "SPY", "SPDR S&P 500 ETF", "PCX"), Benchmark("yahoo", "^GSPC", "S&P 500", "SNP"))),
                onQueryChange = {},
                onPick = {},
                onBack = {},
            )
        }
    }
}
