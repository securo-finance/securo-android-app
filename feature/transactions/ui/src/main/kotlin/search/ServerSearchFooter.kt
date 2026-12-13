package com.usesecuro.feature.transactions.ui.search

import com.usesecuro.core.designsystem.theme.contentWidth
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.TravelExplore
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import com.usesecuro.core.designsystem.theme.dims
import com.usesecuro.feature.transactions.repositoryapi.TransactionsError
import com.usesecuro.feature.transactions.ui.R
import com.usesecuro.feature.transactions.ui.messageRes

/**
 * Under the device's matches: "Search Securo too" (months not on the device), a spinner while it
 * runs, then what Securo found, or why it couldn't (offline: it needs a connection) with a retry.
 */
@Composable
internal fun ServerSearchFooter(
    server: ServerSearch,
    query: String,
    onSearch: () -> Unit,
    modifier: Modifier = Modifier
) {
    val dims = MaterialTheme.dims
    Column(
        modifier
            .contentWidth()
            .fillMaxWidth()
            .padding(horizontal = dims.spacing.l, vertical = dims.spacing.m),
        verticalArrangement = Arrangement.spacedBy(dims.spacing.s),
    ) {
        when (server) {
            ServerSearch.Idle -> {
                Note(stringResource(R.string.feature_transactions_ui_search_server_hint))
                SearchButton(R.string.feature_transactions_ui_search_server, onSearch, Modifier.align(Alignment.CenterHorizontally))
            }

            is ServerSearch.Searching -> Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(dims.spacing.s)
            ) {
                CircularProgressIndicator(
                    Modifier.size(dims.progress.small),
                    strokeWidth = dims.progress.stroke
                )
                Note(stringResource(R.string.feature_transactions_ui_search_server_running))
            }

            is ServerSearch.Found -> Note(
                when {
                    server.total == 0 -> stringResource(
                        R.string.feature_transactions_ui_search_server_none,
                        query
                    )

                    server.total > server.ids.size -> pluralStringResource(
                        R.plurals.feature_transactions_ui_search_server_found_newest,
                        server.total,
                        server.total,
                        server.ids.size,
                    )

                    else -> pluralStringResource(
                        R.plurals.feature_transactions_ui_search_server_found,
                        server.total,
                        server.total
                    )
                },
            )

            is ServerSearch.Failed -> {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(dims.spacing.s)
                ) {
                    if (server.error == TransactionsError.OFFLINE) {
                        Icon(
                            Icons.Rounded.CloudOff,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Note(
                        when {
                            server.error == TransactionsError.OFFLINE -> stringResource(R.string.feature_transactions_ui_search_server_offline)
                            // Securo's own reason when it refused (already sanitized).
                            server.error == TransactionsError.REJECTED && server.detail != null -> server.detail
                            else -> stringResource(server.error.messageRes)
                        },
                    )
                }
                SearchButton(R.string.feature_transactions_ui_search_server_retry, onSearch, Modifier.align(Alignment.CenterHorizontally))
            }
        }
    }
}

@Composable
private fun Note(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
}

@Composable
private fun SearchButton(label: Int, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val dims = MaterialTheme.dims
    OutlinedButton(onClick = onClick, modifier = modifier) {
        Icon(
            Icons.Rounded.TravelExplore,
            contentDescription = null,
            modifier = Modifier.size(dims.icon.medium)
        )
        Text(stringResource(label), modifier = Modifier.padding(start = dims.spacing.s))
    }
}
