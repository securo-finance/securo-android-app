package com.usesecuro.feature.assets.ui.shared

import com.usesecuro.core.ui.form.SecuroTextField
import com.usesecuro.core.designsystem.theme.dims
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.foundation.text.KeyboardOptions
import com.usesecuro.feature.assets.repositoryapi.AssetsRepository
import com.usesecuro.feature.assets.repositoryapi.AssetsResult
import com.usesecuro.feature.assets.repositoryapi.MarketSymbol
import com.usesecuro.feature.assets.ui.R
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.stateIn
import kotlin.time.Duration.Companion.milliseconds

/** Ticker autocomplete, like the web's: searches 300 ms after typing stops (online only). */
@OptIn(FlowPreview::class, ExperimentalCoroutinesApi::class)
internal class SymbolSearch(scope: CoroutineScope, private val repository: AssetsRepository) {
    private val query = MutableStateFlow("")

    val results: StateFlow<List<MarketSymbol>> = query
        .debounce(DEBOUNCE_MILLIS.milliseconds)
        .distinctUntilChanged()
        .mapLatest { text -> if (text.isBlank()) emptyList() else (repository.searchSymbols(text) as? AssetsResult.Success)?.value.orEmpty() }
        .stateIn(scope, SharingStarted.Eagerly, emptyList())

    fun search(text: String) {
        query.value = text.trim()
    }

    fun clear() {
        query.value = ""
    }

    private companion object {
        const val DEBOUNCE_MILLIS = 300L
    }
}

/** The ticker field with its matches under it; picking one fills the field. */
@Composable
internal fun TickerSearchField(
    value: String,
    onValueChange: (String) -> Unit,
    results: List<MarketSymbol>,
    onPick: (MarketSymbol) -> Unit,
    modifier: Modifier = Modifier,
    fieldModifier: Modifier = Modifier,
    isError: Boolean = false,
    supportingText: (@Composable () -> Unit)? = null,
) {
    val dims = MaterialTheme.dims
    Column(modifier) {
        SecuroTextField(
            value = value,
            onValueChange = { onValueChange(it.uppercase()) },
            label = { Text(stringResource(R.string.feature_assets_ui_ticker)) },
            placeholder = { Text(stringResource(R.string.feature_assets_ui_ticker_hint)) },
            leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
            isError = isError,
            supportingText = supportingText,
            singleLine = true,
            keyboardOptions = KeyboardOptions(
                capitalization = KeyboardCapitalization.Characters,
                imeAction = ImeAction.Search
            ),
            modifier = fieldModifier.fillMaxWidth(),
        )
        // Hidden once the field holds the chosen symbol.
        val matches =
            results.filterNot { it.symbol.equals(value, ignoreCase = true) && results.size == 1 }
                .take(MAX_MATCHES)
        if (matches.isNotEmpty() && value.isNotBlank()) {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = dims.spacing.xs)
            ) {
                matches.forEach { match ->
                    ListItem(
                        modifier = Modifier.clickable { onPick(match) },
                        supportingContent = {
                            Text(
                                listOfNotNull(
                                    match.name.takeUnless { TesouroDireto.isBond(match.symbol) },
                                    match.exchange,
                                    match.quoteType
                                ).joinToString(" · "), maxLines = 1
                            )
                        },
                        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                        content = { Text(displaySymbol(match.symbol, match.name)) },
                    )
                }
            }
        }
    }
}

private const val MAX_MATCHES = 6
